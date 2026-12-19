package dev.rocketify.plume.client.render;

import dev.rocketify.plume.math.PlumeMath;
import dev.rocketify.plume.style.PlumeStyle;
import dev.rocketify.plume.style.ProfileKind;
import dev.rocketify.plume.style.StyleParams;
import dev.rocketify.plume.style.StyleTable;
import org.jetbrains.annotations.Nullable;

/**
 * Builds the plume mesh as quads into a {@link PlumeVertexSink}. Pure geometry, no Minecraft imports.
 * Emission order: body shell, streak shell (styles with streaks), sheath shell (not at FAR), diamonds (not at FAR),
 * splash. There is no core shell.
 *
 * <p>Textures are two-column atlases: the body, sheath, diamonds and splash sample u in [0, 0.5) (the flow
 * texture); the streak shell samples u in [0.5, 1) (sparse fast lines). Both halves repeat along v.
 *
 * <p>{@link #buildDepthHull} emits only the outermost shell at the Lod (sheath, or body at FAR) and the splash,
 * with exactly the geometry {@link #build} gives them. It is the reference for the depth tee: given a depth sink,
 * {@link #build(PlumeShape, Lod, float, PlumeVertexSink, PlumeVertexSink)} also writes those same vertices, in the
 * same order, to it while it writes the colour mesh, so the hull costs no second mesh build.
 *
 * <p>Bend: when the shape carries a lateral bend ({@link PlumeShape#bendX}, {@link PlumeShape#bendZ},
 * {@link PlumeShape#bendAngleRad}) and is not hit, every shell ring at fraction t is moved sideways by
 * {@code bendTipOffset(length, startT, angle) * bendWeight(t, startT)}, with startT from the last diamond cell. The
 * diamonds before startT and the splash never move.
 *
 * <p>One instance owns its scratch arrays and is not thread-safe; {@link #build} does not allocate.
 */
public final class PlumeMeshBuilder {
    private static final int MAX_DIAMONDS = 32;

    private static final int DIAMOND_SEGMENTS = 8;
    private static final int MAX_RINGS = maxRings();
    private static final int MAX_SEGMENTS = maxSegments();

    private static final float SHEATH_RADIUS = 1.25f;
    private static final float SHEATH_ALPHA = 0.35f;
    /** Streak shell sits just outside the body shell so random flow lines stand out clearly. */
    private static final float STREAK_RADIUS = 1.03f;
    /** Untextured (LIGHTNING) streak shell: line columns get [LINE_MIN, 1] of the alpha, gap columns this. */
    private static final float LINE_MIN = 0.6f;
    private static final float LINE_GAP_ALPHA = 0.05f;
    /** Random streak intensity floor so streaks vary organically without disappearing. */
    private static final float STREAK_INTENSITY_MIN = 0.55f;
    /** v0.2 flow: UV scroll is this many times v0.1's, with the style's scroll speed as a relative factor. */
    private static final double SCROLL_GAIN = 32;
    /** Atlas width in texels; u is inset half a texel from each column edge so nearest sampling never bleeds. */
    private static final float ATLAS_WIDTH = 128f;
    private static final float U_INSET = 0.5f / ATLAS_WIDTH;
    private static final float U_SPAN = 0.5f - 2 * U_INSET;
    private static final float FLOW_U0 = U_INSET;
    private static final float LINES_U0 = 0.5f + U_INSET;
    private static final float DIAMOND_U = 0.25f;
    private static final float DIAMOND_V = 0.5f;
    /** Outer radius is pinched this much at each diamond centre, and not at all at each dark-cell centre. */
    private static final double PINCH_DEPTH = 0.12;
    private static final double FLARE_START = 0.85;
    private static final double FLARE_GAIN = 0.6;
    private static final float TAIL_START = 0.7f;
    /** Flutter start fraction for smaller non-Plasma/non-Ion plumes: 3/8 from nozzle (5/8 of plume length flutters). */
    private static final float RAGING_FLUTTER_START = 0.375f;
    /** Earliest flutter start for large clusters (20+ engines): 1/8 from nozzle (7/8 of plume length flutters). */
    private static final float CLUSTER_CHAOS_START = 0.125f;
    /** Overall flutter multiplier applied across all styles except Plasma and Ion. */
    private static final float OVERALL_FLUTTER_MUL = 1.5f;
    /** Turbulence start for cloud plumes without diamonds (Vent): billowy almost from the nozzle, not a smooth tube. */
    private static final float CLOUD_CHAOS_START = 0.06f;
    private static final float JITTER = 0.20f;
    /**
     * Tail flutter, whip and splash step rates (Hz, faster on raging styles). Uses crisp stepped hashes advected
     * downstream along the plume for snappy fire rather than smoothstep jelly wobble.
     */
    private static final double JITTER_RATE = 16;
    private static final double RAGING_JITTER_RATE = 28;
    /** Diamond flicker frames per second. */
    private static final double DIAMOND_FLICKER_RATE = 20;
    /** Weight of the fine (per ring, per column) hash; the coarse (2x2 cell) hash gets the rest. */
    private static final float JITTER_FINE = 0.6f;
    /** Tail alpha is multiplied by noise in [TAIL_ALPHA_MIN, 1], ramped in over the tail. */
    private static final float TAIL_ALPHA_MIN = 0.4f;
    /** Fiery collision splash flame-tongue radial turbulence and billow lift. */
    private static final float SPLASH_TONGUE_JITTER = 0.35f;
    private static final float SPLASH_BILLOW_LIFT = 0.45f;
    private static final float FRINGE_BLEND = 0.3f;
    /** Splash alpha at radii {0, r_cut, 0.6·S, S}, before the per-style scale. */
    private static final float[] SPLASH_ALPHA = {0.9f, 0.9f, 0.5f, 0f};
    /** Body alpha at which the splash keeps {@link #SPLASH_ALPHA} unscaled (classic 0.9 reference). */
    private static final float SPLASH_REFERENCE_BODY_ALPHA = 0.9f;
    /** Target shock-diamond zone floor on massive clusters before merged shear-layer turbulence takes over. */
    private static final double CLUSTER_DIAMOND_ZONE_FLOOR = 0.32;

    /** Stacked layers of the nozzle glow. */
    private static final int GLOW_LAYERS = 3;

    private static final int SHELL_BODY = 0;
    private static final int SHELL_STREAK = 1;
    private static final int SHELL_SHEATH = 2;

    private static final float[][] COS = new float[Lod.values().length][];
    private static final float[][] SIN = new float[Lod.values().length][];
    private static final float[] DIAMOND_COS = new float[DIAMOND_SEGMENTS + 1];
    private static final float[] DIAMOND_SIN = new float[DIAMOND_SEGMENTS + 1];

    static {
        for (Lod lod : Lod.values()) {
            COS[lod.ordinal()] = new float[lod.segments + 1];
            SIN[lod.ordinal()] = new float[lod.segments + 1];
            fillCircle(COS[lod.ordinal()], SIN[lod.ordinal()], lod.segments);
        }
        fillCircle(DIAMOND_COS, DIAMOND_SIN, DIAMOND_SEGMENTS);
    }

    private final double[] diamondT = new double[MAX_DIAMONDS];
    private final double[] diamondHalfT = new double[MAX_DIAMONDS];
    private final double[] diamondRadius = new double[MAX_DIAMONDS];
    private final double[] diamondAlpha = new double[MAX_DIAMONDS];
    private final float[] ringY = new float[MAX_RINGS];
    private final float[] ringT = new float[MAX_RINGS];
    private final float[] ringRadius = new float[MAX_RINGS];
    private final float[] ringHalfD = new float[MAX_RINGS];
    private final float[] ringAlpha = new float[MAX_RINGS];
    /** Lateral bend offset per ring; only read while {@link #bending}. */
    private final float[] ringOx = new float[MAX_RINGS];
    private final float[] ringOz = new float[MAX_RINGS];
    /** Texture v per ring: half the distance minus the scroll (uniform around the ring). */
    private final float[] ringV = new float[MAX_RINGS];
    /** Whether the ring lies in the chaotic tail (t past the chaos start); {@link #ringRamp} is read only there. */
    private final boolean[] ringTail = new boolean[MAX_RINGS];
    private final float[] ringRamp = new float[MAX_RINGS];
    /** Per-ring aerodynamic bend turbulence multiplier (1 when unbent or before bendStart, up to 2 at full bent tip). */
    private final float[] ringTurbMul = new float[MAX_RINGS];
    /** Lateral tip flutter per ring; 0 where the ring has none (it is added either way, as in 0.6.6). */
    private final float[] ringWhipX = new float[MAX_RINGS];
    private final float[] ringWhipZ = new float[MAX_RINGS];
    /** Shell colour per ring before alpha: the shell colour, or the axial gradient (not used by the streak shell). */
    private final int[] ringArgb = new int[MAX_RINGS];
    /** Streak shell only: the flow bucket per ring, and the tail boost multipliers (1 where there is no boost). */
    private final int[] ringFlowCell = new int[MAX_RINGS];
    private final float[] ringBoostAlpha = new float[MAX_RINGS];
    private final float[] ringBoostRadius = new float[MAX_RINGS];
    /** Texture u per grid column of the current shell. */
    private final float[] columnU = new float[MAX_SEGMENTS + 1];
    /**
     * Tail jitter radius factor and alpha noise factor per (ring, column), {@code k * segments + column}; 1 on rings
     * outside the tail. Keyed by {@link #tailFactorsKey}: the streak shell shares the body's jitter key, so it reuses
     * the body's factors instead of hashing them again.
     */
    private final float[] tailJitter = new float[MAX_RINGS * MAX_SEGMENTS];
    private final float[] tailNoise = new float[MAX_RINGS * MAX_SEGMENTS];
    /** Shell grid: final x, z and ARGB per (ring, column), {@code k * (segments + 1) + j}, seam column included. */
    private final float[] gridX = new float[MAX_RINGS * (MAX_SEGMENTS + 1)];
    private final float[] gridZ = new float[MAX_RINGS * (MAX_SEGMENTS + 1)];
    private final int[] gridArgb = new int[MAX_RINGS * (MAX_SEGMENTS + 1)];
    private final float[] splashRadii = new float[SPLASH_ALPHA.length];
    /** Splash grid: tongue-scaled radius and billow lift per (radius index, column), {@code b * (segments + 1) + j}. */
    private final float[] splashGridRadius = new float[SPLASH_ALPHA.length * (MAX_SEGMENTS + 1)];
    private final double[] splashGridLift = new double[SPLASH_ALPHA.length * (MAX_SEGMENTS + 1)];
    private final float[] glowRadii = new float[GLOW_LAYERS];
    private final float[] glowDepths = new float[GLOW_LAYERS];

    // Per-build state, set at the start of build() and cleared at the end.
    private PlumeShape shape;
    private PlumeVertexSink sink;
    /** Depth tee of this build, or null; the splash is teed to it. */
    @Nullable
    private PlumeVertexSink depthSink;
    /** Depth tee for the shell being emitted: {@link #depthSink} for the outermost shell, otherwise null. */
    @Nullable
    private PlumeVertexSink shellTee;
    private float cut;
    private int diamondCount;
    private int pinchCount;
    private double flow;
    private float scroll;
    /** Jitter frame f = floor(time x rate) and the fraction of the way to f + 1. */
    private int jitterFrame;
    private float jitterFrac;
    /** {@link PlumeMath#smoothNoise} weights for {@link #jitterFrac}, set once per build in begin(). */
    private double jitterW0;
    private double jitterS;
    private double jitterNorm;
    /** True when this build bends the tail; when false the geometry is exactly the unbent mesh. */
    private boolean bending;
    private double bendStart;
    private double bendTip;
    private double bendDirX;
    private double bendDirZ;
    /** Atmospheric bend intensity in [0, 1] (0 for Plasma/Ion, hit plumes, unbent plumes, or vacuum). */
    private double bendAeroFactor;
    /** Tangent of bend-driven cone expansion half-angle (0..5 deg) past {@link #bendStart}. */
    private double bendExpansionTan;
    private double expansionTan;
    private double diamondExpansionFade;
    // Per-shell state, set by shell().
    private int shellKind;
    private float shellJitterAmp;
    private int jitterKey;
    private int shellArgb;
    private float shellU0;
    /** The jitter key {@link #tailJitter} and {@link #tailNoise} hold factors for in this build, or -1. */
    private int tailFactorsKey;
    private int diamondVertices;

    /** Diamond vertices written by the last {@link #build}. */
    int diamondVerticesWritten() {
        return diamondVertices;
    }

    /** Upper bound on the vertices {@link #build} writes for this Lod: body, streak, sheath, diamonds, nozzle glow, splash. */
    public static int maxVertices(Lod lod, int maxDiamonds) {
        int shellQuads = (lod.rings - 1) * lod.segments;
        int diamonds = clamp(maxDiamonds, 0, MAX_DIAMONDS);
        int nozzleGlow = 6 * lod.segments * 4;
        return 3 * shellQuads * 4 + diamonds * 2 * DIAMOND_SEGMENTS * 4 + nozzleGlow
                + (SPLASH_ALPHA.length - 1) * lod.segments * 4;
    }

    /** Writes the plume mesh into {@code out} and returns the number of vertices written. */
    public int build(PlumeShape s, Lod lod, float timeSeconds, PlumeVertexSink out) {
        return build(s, lod, timeSeconds, out, null);
    }

    /**
     * Writes the plume mesh into {@code out} and returns the number of vertices written there. When {@code depthOut}
     * is non-null it also receives exactly what {@link #buildDepthHull} would write for the same shape and time (the
     * outermost shell, then the splash), teed from this build; the colour stream is unchanged either way.
     */
    public int build(PlumeShape s, Lod lod, float timeSeconds, PlumeVertexSink out, @Nullable PlumeVertexSink depthOut) {
        if (!begin(s, timeSeconds, out)) {
            return 0;
        }
        depthSink = depthOut;
        StyleParams style = s.style;
        boolean far = lod == Lod.FAR;
        // At FAR there is no sheath, so the body is the outermost shell.
        shellTee = far ? depthOut : null;
        int written = bodyShell(lod);
        shellTee = null;
        // A skipped outermost shell is still written to the depth tee, below, once anything else is known to draw.
        boolean outerSkipped = far && written == 0;
        if (style.streaks()) {
            written += shell(lod, SHELL_STREAK, STREAK_RADIUS, style.streakArgbA(), bodyAlpha() * style.streakAlpha());
        }
        if (!far) {
            shellTee = depthOut;
            int sheath = sheathShell(lod);
            shellTee = null;
            outerSkipped = sheath == 0;
            written += sheath;
            if (diamondCount > 0 && diamondsVisible(style)) {
                double flickerTime = timeSeconds * DIAMOND_FLICKER_RATE;
                int flickerFrame = (int) Math.floor(flickerTime);
                diamondVertices = diamonds(style, flickerFrame, (float) (flickerTime - flickerFrame));
                written += diamondVertices;
            }
        }
        if (glowVisible(style)) {
            written += nozzleGlow(lod);
        }
        boolean splashOn = splashVisible();
        if (outerSkipped && depthOut != null && (written > 0 || splashOn)) {
            prepareOuterShell(lod);
            emitShellTo(depthOut, lod);
        }
        if (splashOn) {
            written += splash(lod);
        }
        end();
        return written;
    }

    /**
     * Writes only the outermost shell drawn at this Lod (the sheath, or the body at FAR) plus the splash when the
     * plume hits, with the same geometry as {@link #build} for the same shape and time. Returns the vertex count.
     * Like the build, it writes nothing when no part of the plume would draw; when some other part draws, it writes
     * the outermost shell even if that shell's own colour is invisible.
     */
    public int buildDepthHull(PlumeShape s, Lod lod, float timeSeconds, PlumeVertexSink out) {
        if (!begin(s, timeSeconds, out)) {
            return 0;
        }
        boolean splashOn = splashVisible();
        if (!prepareOuterShell(lod) && !splashOn && !othersVisible(lod)) {
            end();
            return 0;
        }
        prepareOuterShell(lod); // othersVisible may have reused the shell scratch
        int written = emitShell(lod);
        if (splashOn) {
            written += splash(lod);
        }
        end();
        return written;
    }

    /** Sets the per-build state; false (and nothing set) when the shape draws nothing. */
    private boolean begin(PlumeShape s, float timeSeconds, PlumeVertexSink out) {
        StyleParams style = s.style;
        float cutLength = Math.min(s.cut, s.length);
        if (style == null || s.length <= 0 || s.baseRadius <= 0 || cutLength <= 0) {
            return false;
        }
        diamondVertices = 0;
        tailFactorsKey = -1;
        shape = s;
        sink = out;
        depthSink = null;
        shellTee = null;
        cut = cutLength;
        double expFactor = Math.max(0.0, Math.min(1.0, s.expansionFactor));
        boolean isPlasmaOrIon = !style.powerFlutter() && !style.cloudTexture();
        double clusterFactor = isPlasmaOrIon ? 0.0 : Math.max(0.0, Math.min(1.0, s.clusterTurbulence));
        expansionTan = PlumeMath.expansionTan(expFactor, style.baseExpansionDeg());
        diamondExpansionFade = expFactor > 0 ? PlumeMath.expansionDiamondFade(expFactor) : 1.0;
        double effectiveZoneEnd = style.diamondZoneEnd();
        double spacingMul = 1.0;
        if (clusterFactor > 0.0) {
            double targetZone = Math.min(effectiveZoneEnd, CLUSTER_DIAMOND_ZONE_FLOOR);
            effectiveZoneEnd = effectiveZoneEnd - (effectiveZoneEnd - targetZone) * clusterFactor;
            spacingMul = 1.0 + 0.35 * clusterFactor;
        }
        double diamondAlphaMul = diamondExpansionFade * (1.0 - 0.35 * clusterFactor);
        diamondCount = style.diamonds() && diamondAlphaMul > 1e-3
                ? PlumeMath.diamondCells(s.length, s.baseRadius, cutLength, clamp(s.maxDiamonds, 0, MAX_DIAMONDS),
                        effectiveZoneEnd, spacingMul, diamondT, diamondHalfT, diamondRadius, diamondAlpha)
                : 0;
        if (diamondAlphaMul < 1.0) {
            for (int i = 0; i < diamondCount; i++) {
                diamondAlpha[i] *= diamondAlphaMul;
            }
        }
        pinchCount = style.profile() == ProfileKind.DIAMOND_WAIST ? diamondCount : 0;
        flow = (double) timeSeconds * style.scrollSpeed() * SCROLL_GAIN;
        scroll = frac(flow); // the texture repeats, so only the fraction matters
        double jitterTime = timeSeconds * (style.powerFlutter() ? RAGING_JITTER_RATE : JITTER_RATE);
        jitterFrame = (int) Math.floor(jitterTime);
        jitterFrac = (float) (jitterTime - jitterFrame);
        jitterS = PlumeMath.smoothNoiseWeight(jitterFrac);
        jitterW0 = 1 - jitterS;
        jitterNorm = PlumeMath.smoothNoiseNorm(jitterW0, jitterS);
        setUpBend(s, isPlasmaOrIon, expFactor);
        return true;
    }

    /**
     * Sets the bend for this build: off for a hit plume, a zero direction or a zero angle. The bend starts at the
     * end of the last diamond cell (or {@link PlumeMath#BEND_TAIL_START}); the cells come from {@link #begin} at
     * every Lod, so the bend is the same at every Lod and for the depth hull.
     */
    private void setUpBend(PlumeShape s, boolean isPlasmaOrIon, double expFactor) {
        bendAeroFactor = 0;
        bendExpansionTan = 0;
        double dirLength = Math.sqrt((double) s.bendX * s.bendX + (double) s.bendZ * s.bendZ);
        bending = !s.hit && dirLength > 1e-6 && s.bendAngleRad > 0 && s.bendAngleRad < Math.PI / 2;
        if (!bending) {
            return;
        }
        double lastEnd = diamondCount > 0 ? diamondT[diamondCount - 1] + diamondHalfT[diamondCount - 1] : Double.NaN;
        bendStart = PlumeMath.bendStartT(lastEnd);
        bendTip = PlumeMath.bendTipOffset(s.length, bendStart, s.bendAngleRad);
        bendDirX = s.bendX / dirLength;
        bendDirZ = s.bendZ / dirLength;
        if (!isPlasmaOrIon) {
            bendAeroFactor = PlumeMath.bendAeroFactor(s.bendAngleRad, expFactor);
            bendExpansionTan = PlumeMath.bendExpansionTan(bendAeroFactor);
        }
    }

    /** Lateral bend offset magnitude at fraction {@code t} of the length; only valid while {@link #bending}. */
    private double bendOffset(double t) {
        return bendTip * PlumeMath.bendWeight(t, bendStart);
    }

    private void end() {
        shape = null;
        sink = null;
        depthSink = null;
        shellTee = null;
    }

    private float bodyAlpha() {
        return shape.style.bodyAlpha() * shape.brightness;
    }

    private int bodyShell(Lod lod) {
        return shell(lod, SHELL_BODY, 1f, shape.style.bodyArgb(), bodyAlpha());
    }

    private int sheathShell(Lod lod) {
        return shell(lod, SHELL_SHEATH, SHEATH_RADIUS, shape.style.sheathArgb(), bodyAlpha() * SHEATH_ALPHA);
    }

    private boolean prepareOuterShell(Lod lod) {
        return lod == Lod.FAR
                ? prepareShell(lod, SHELL_BODY, 1f, shape.style.bodyArgb(), bodyAlpha())
                : prepareShell(lod, SHELL_SHEATH, SHEATH_RADIUS, shape.style.sheathArgb(), bodyAlpha() * SHEATH_ALPHA);
    }

    /** Whether any part but the outermost shell and the splash would draw. Clobbers the shell scratch. */
    private boolean othersVisible(Lod lod) {
        StyleParams style = shape.style;
        if (lod == Lod.FAR) {
            return style.streaks() && prepareStreak(lod) || glowVisible(style);
        }
        return prepareShell(lod, SHELL_BODY, 1f, style.bodyArgb(), bodyAlpha())
                || style.streaks() && prepareStreak(lod)
                || diamondCount > 0 && diamondsVisible(style)
                || glowVisible(style);
    }

    private boolean prepareStreak(Lod lod) {
        StyleParams style = shape.style;
        return prepareShell(lod, SHELL_STREAK, STREAK_RADIUS, style.streakArgbA(), bodyAlpha() * style.streakAlpha());
    }

    /**
     * A part is skipped when every vertex would get alpha byte 0. {@code maxAlphaByte} is the largest alpha byte of
     * any colour the part can use, {@code maxAlpha} the largest alpha factor; both are upper bounds, and this rounds
     * exactly as {@link #withAlpha} does, so a part that could draw even one visible vertex is never skipped.
     */
    private static boolean invisible(int maxAlphaByte, float maxAlpha) {
        float a = Math.max(0f, Math.min(1f, maxAlpha));
        return Math.round(maxAlphaByte * a) == 0;
    }

    /** Largest alpha byte among the colours the shell can use. */
    private static int shellMaxAlphaByte(StyleParams style, int kind, int argb) {
        int max = argb >>> 24;
        if (kind == SHELL_STREAK) {
            return Math.max(max, Math.max(style.streakArgbB() >>> 24, style.streakArgbC() >>> 24));
        }
        if (style.axialGradient()) {
            // The gradient and, for the sheath, its lerp towards the sheath colour stay between these endpoints.
            max = Math.max(max, Math.max(style.nozzleArgb() >>> 24, Math.max(style.midArgb() >>> 24, style.tailArgb() >>> 24)));
            if (kind == SHELL_SHEATH) {
                max = Math.max(max, style.sheathArgb() >>> 24);
            }
        }
        return max;
    }

    private boolean diamondsVisible(StyleParams style) {
        int equatorArgb = lerpArgb(style.diamondArgb(), style.fringeArgb(), FRINGE_BLEND);
        float maxAlpha = 0f;
        for (int i = 0; i < diamondCount; i++) {
            // The flicker factor is at most 1.
            maxAlpha = Math.max(maxAlpha, (float) diamondAlpha[i] * shape.brightness);
        }
        return !invisible(Math.max(style.diamondArgb() >>> 24, equatorArgb >>> 24), maxAlpha);
    }

    private boolean glowVisible(StyleParams style) {
        return style.nozzleGlow() && !invisible(255, Math.min(1f, shape.brightness));
    }

    /** Softer splashes for faint styles (Ion, Vent); styles with an explicit burn splash stay full strength. */
    private float splashAlphaScale() {
        float splashScale = shape.style.splashArgb() != 0
                ? 1f
                : Math.min(1f, shape.style.bodyAlpha() / SPLASH_REFERENCE_BODY_ALPHA);
        return splashScale * shape.brightness;
    }

    private boolean splashVisible() {
        if (!shape.hit || shape.splashRadius <= 0) {
            return false;
        }
        StyleParams style = shape.style;
        int argb = splashBaseArgb(style);
        int maxByte = Math.max(argb >>> 24, Math.max(hotCoreArgb(style, argb) >>> 24, outerFireArgb(style, argb) >>> 24));
        // SPLASH_ALPHA[0] is its largest entry.
        return !invisible(maxByte, SPLASH_ALPHA[0] * splashAlphaScale());
    }

    private static int splashBaseArgb(StyleParams style) {
        if (style.splashArgb() != 0) {
            return style.splashArgb();
        }
        return style.cloudTexture() && style.axialGradient() ? style.tailArgb() : style.bodyArgb();
    }

    private static int hotCoreArgb(StyleParams style, int argb) {
        if (style.splashArgb() != 0) {
            return 0xFFFFE6A0;
        }
        return style.diamondArgb() != 0
                ? lerpArgb(argb, 0xFF000000 | (style.diamondArgb() & 0xFFFFFF), 0.45f)
                : argb;
    }

    private static int outerFireArgb(StyleParams style, int argb) {
        if (style.splashArgb() != 0) {
            return 0xFFFF4A10;
        }
        return style.fringeArgb() != 0
                ? lerpArgb(argb, 0xFF000000 | (style.fringeArgb() & 0xFFFFFF), 0.4f)
                : argb;
    }

    /**
     * Emits one shell. Every grid point (ring k, column j, with column {@code segments} the seam) is computed once
     * into the shell grid, then the quads are emitted from the grid in the 0.6.6 order. Per ring and per shell
     * values are hoisted out of the grid with their exact float expressions, so the stream is bit-for-bit the same.
     */
    private int shell(Lod lod, int kind, float radiusMul, int argb, float alpha) {
        return prepareShell(lod, kind, radiusMul, argb, alpha) ? emitShell(lod) : 0;
    }

    /**
     * Sets the shell state and the per-ring values for one shell; true when some vertex of it could draw at a
     * non-zero alpha. Leaves the tail factor cache alone, so a skipped shell cannot leave it half filled.
     */
    private boolean prepareShell(Lod lod, int kind, float radiusMul, int argb, float alpha) {
        int rings = lod.rings;
        StyleParams style = shape.style;
        shellKind = kind;
        // The streak shell follows the body's tail jitter and noise, so it stays inside the body.
        jitterKey = (kind == SHELL_SHEATH ? 1 : 0) * MAX_RINGS;
        shellArgb = argb;
        shellU0 = kind == SHELL_STREAK ? LINES_U0 : FLOW_U0;
        // Per shell tail constants. Plasma and Ion stay smooth/laminar (TAIL_START, 1x flutter);
        // all other styles flutter across 5/8 of length on smaller plumes (starting at 3/8 from nozzle) and
        // smoothly pull onset to 1/8 (7/8 of length fluttering) on 20+ engine clusters, keeping 1.5x strength
        // (Vent stays billowy from CLOUD_CHAOS_START near the nozzle).
        boolean isPlasmaOrIon = !style.powerFlutter() && !style.cloudTexture();
        float chaosStart;
        if (isPlasmaOrIon) {
            chaosStart = TAIL_START;
        } else if (style.cloudTexture() && !style.diamonds()) {
            chaosStart = CLOUD_CHAOS_START;
        } else {
            chaosStart = RAGING_FLUTTER_START;
        }
        float clusterFactor = isPlasmaOrIon ? 0f : Math.max(0f, Math.min(1f, shape.clusterTurbulence));
        if (clusterFactor > 0f && chaosStart > CLUSTER_CHAOS_START) {
            chaosStart -= (chaosStart - CLUSTER_CHAOS_START) * clusterFactor;
        }
        float powerClamped = Math.max(0f, Math.min(1f, shape.power));
        float powerFlutterMul = style.powerFlutter() ? (0.35f + 0.65f * powerClamped * powerClamped) : 1f;
        float overallFlutterMul = isPlasmaOrIon ? 1f : OVERALL_FLUTTER_MUL;
        shellJitterAmp = JITTER * style.tailChaos() * powerFlutterMul * overallFlutterMul;
        // Left prefix of the whip magnitude; gently damped on huge clusters so a wide booster doesn't whip blocks sideways.
        float whipDamp = clusterFactor > 0f ? 1f / (1f + 0.65f * clusterFactor) : 1f;
        float whipPrefix = shape.baseRadius * 0.45f * style.tailChaos() * powerFlutterMul * overallFlutterMul * whipDamp;
        for (int k = 0; k < rings; k++) {
            double d = (double) cut * k / (rings - 1);
            float t = (float) (d / shape.length);
            ringY[k] = (float) -d;
            ringT[k] = t;
            ringRadius[k] = (float) (radiusMul * bodyRadius(d));
            ringHalfD[k] = (float) (d / 2);
            // Streaks flow at the exact same speed as the mesh noise.
            ringV[k] = ringHalfD[k] / style.flowStretch() - scroll;
            float axialAlpha;
            float fade;
            if (style.nozzleAlphaScale() < 1f) {
                // Cold-gas condensation curve: stays translucent near the nozzle, thickens toward the end,
                // and only fades out in the final 15% so the dense cloud end reads visibly thicker than the throat.
                float u = Math.min(1f, t / 0.75f);
                axialAlpha = style.nozzleAlphaScale() + (1f - style.nozzleAlphaScale()) * u * u;
                fade = t <= 0.85f ? 1f : Math.max(0f, 1f - (t - 0.85f) / 0.15f);
            } else {
                axialAlpha = 1f;
                fade = tailFade(t);
            }
            ringAlpha[k] = alpha * axialAlpha * fade;
            if (bending) {
                double offset = bendOffset(d / shape.length);
                ringOx[k] = (float) (offset * bendDirX);
                ringOz[k] = (float) (offset * bendDirZ);
            }
            ringTail(k, t, chaosStart, whipPrefix);
            ringColour(k, t);
        }
        // Later factors (tail noise, streak pulse or line) are at most 1 and float multiplication is monotone, so
        // the largest ring alpha, times the streak tail boost where there is one, bounds every vertex.
        float maxAlpha = 0f;
        for (int k = 0; k < rings; k++) {
            float ring = ringAlpha[k];
            maxAlpha = Math.max(maxAlpha, kind == SHELL_STREAK ? ring * ringBoostAlpha[k] : ring);
        }
        return !invisible(shellMaxAlphaByte(style, kind, argb), maxAlpha);
    }

    /** Emits the shell last set up by {@link #prepareShell}: its grid, then its quads in the 0.6.6 order. */
    private int emitShell(Lod lod) {
        int rings = lod.rings;
        int segments = lod.segments;
        for (int j = 0; j <= segments; j++) {
            columnU[j] = shellU0 + U_SPAN * j / segments;
        }
        if (tailFactorsKey != jitterKey) {
            fillTailFactors(rings, segments, shellJitterAmp);
        }
        float[] cos = COS[lod.ordinal()];
        float[] sin = SIN[lod.ordinal()];
        fillShellGrid(rings, segments, cos, sin);
        int stride = segments + 1;
        for (int k = 0; k < rings - 1; k++) {
            for (int j = 0; j < segments; j++) {
                shellVertex(k, j, stride);
                shellVertex(k, j + 1, stride);
                shellVertex(k + 1, j + 1, stride);
                shellVertex(k + 1, j, stride);
            }
        }
        return (rings - 1) * segments * 4;
    }

    /** Emits the prepared shell to {@code target} alone: no colour sink, no tee. */
    private void emitShellTo(PlumeVertexSink target, Lod lod) {
        PlumeVertexSink savedSink = sink;
        PlumeVertexSink savedTee = shellTee;
        sink = target;
        shellTee = null;
        emitShell(lod);
        sink = savedSink;
        shellTee = savedTee;
    }

    /** Per ring tail state: whether the ring is in the chaotic tail, its ramp and its lateral whip. */
    private void ringTail(int k, float t, float chaosStart, float whipPrefix) {
        float whipX = 0f, whipZ = 0f;
        float bendMul = bendAeroFactor > 0 && t > bendStart
                ? 1f + (float) (PlumeMath.BEND_TURBULENCE_MAX_BOOST * bendAeroFactor * PlumeMath.bendWeight(t, bendStart))
                : 1f;
        ringTurbMul[k] = bendMul;
        boolean tail = t > chaosStart;
        ringTail[k] = tail;
        if (tail) {
            // Ramp the chaos in smoothly from chaosStart to the tip.
            float ramp = Math.min(1f, (t - chaosStart) / Math.max(1e-4f, 1f - chaosStart));
            ringRamp[k] = ramp;
            if (shape.style.powerFlutter()) {
                // Violent lateral tip flutter advected downstream, scaled quadratically with power.
                int adv = k - jitterFrame;
                float whipMag = whipPrefix * bendMul * ramp * ramp;
                whipX = whipMag * (2f * jitterHash(shape.seed ^ 0x243F6A88, adv, 1) - 1f);
                whipZ = whipMag * (2f * jitterHash(shape.seed ^ 0x85A308D3, adv, 2) - 1f);
            }
        }
        ringWhipX[k] = whipX;
        ringWhipZ[k] = whipZ;
    }

    /** Per ring colour: the axial gradient (body, sheath), or the streak flow bucket and tail boost (streak). */
    private void ringColour(int k, float t) {
        StyleParams style = shape.style;
        int argb = shellArgb;
        if (style.axialGradient() && shellKind != SHELL_STREAK) {
            int grad = axialGradientArgb(style, t);
            argb = shellKind == SHELL_SHEATH ? lerpArgb(grad, style.sheathArgb(), 0.35f) : grad;
        }
        ringArgb[k] = argb;
        if (shellKind == SHELL_STREAK) {
            // Bucket along the flowing texture coordinate so each random streak travels at the mesh noise speed.
            ringFlowCell[k] = (int) Math.floor(ringHalfD[k] - flow);
            // A factor of exactly 1 leaves the float unchanged, so unboosted rings multiply by 1.
            float boostAlpha = 1f;
            float boostRadius = 1f;
            if (style.tailStreakBoost() && t > 0.35f) {
                // Exaggerate random streaks toward the tail end for chaotic flow.
                float tailBoost = Math.min(1f, (t - 0.35f) / 0.65f);
                boostAlpha = 1f + 0.9f * tailBoost;
                boostRadius = 1f + 0.14f * tailBoost;
            }
            ringBoostAlpha[k] = boostAlpha;
            ringBoostRadius[k] = boostRadius;
        }
    }

    /**
     * Fills the tail jitter radius factor and alpha noise factor per (ring, column) for the current jitter key.
     * Rings outside the tail get 1, which leaves the radius and alpha unchanged.
     */
    private void fillTailFactors(int rings, int segments, float jitterAmp) {
        for (int k = 0; k < rings; k++) {
            int row = k * segments;
            if (!ringTail[k]) {
                for (int column = 0; column < segments; column++) {
                    tailJitter[row + column] = 1f;
                    tailNoise[row + column] = 1f;
                }
                continue;
            }
            float ramp = ringRamp[k];
            float ringAmp = jitterAmp * ringTurbMul[k];
            // Advect turbulence downstream along the plume so flame bursts shoot rapidly toward the tip.
            int adv = k - jitterFrame;
            for (int column = 0; column < segments; column++) {
                float fine = jitterHash(shape.seed, jitterKey + adv, column);
                float coarse = jitterHash(shape.seed ^ 0x5BD1E995, jitterKey + (adv >> 1), column >> 1);
                float h = JITTER_FINE * fine + (1f - JITTER_FINE) * coarse; // in [0, 1)
                tailJitter[row + column] = Math.max(0.15f, 1f + ringAmp * ramp * (2f * h - 1f));
                float noise = jitterHash(~shape.seed, jitterKey + adv, column);
                tailNoise[row + column] = 1f - ramp * (1f - TAIL_ALPHA_MIN) * (1f - noise);
            }
        }
        tailFactorsKey = jitterKey;
    }

    /**
     * Fills x, z and ARGB for every grid point of the current shell. The seam column ({@code segments}) shares
     * column 0's hashes and tints, so it reuses column 0's radius, alpha and colour with its own cos and sin.
     */
    private void fillShellGrid(int rings, int segments, float[] cos, float[] sin) {
        StyleParams style = shape.style;
        boolean streak = shellKind == SHELL_STREAK;
        int stride = segments + 1;
        for (int k = 0; k < rings; k++) {
            int row = k * stride;
            int tailRow = k * segments;
            float r0 = 0f;
            for (int column = 0; column < segments; column++) {
                // Radius: tail jitter, then streak boost. Alpha: tail noise, then streak boost, then pulse or line.
                float r = ringRadius[k] * tailJitter[tailRow + column];
                float alpha = ringAlpha[k] * tailNoise[tailRow + column];
                int argb = ringArgb[k];
                if (streak) {
                    int flowCell = ringFlowCell[k];
                    float pick = unitHash(shape.seed, 0x57AE, column, flowCell);
                    argb = pick < 1f / 3f ? style.streakArgbA()
                            : (pick < 2f / 3f ? style.streakArgbB() : style.streakArgbC());
                    alpha *= ringBoostAlpha[k];
                    r *= ringBoostRadius[k];
                    if (shape.textured) {
                        float pulse = unitHash(shape.seed ^ 0x3C6EF372, 0x57AE, column, flowCell);
                        alpha *= STREAK_INTENSITY_MIN + (1f - STREAK_INTENSITY_MIN) * pulse;
                    } else {
                        // No texture: even columns are lines of hashed brightness, odd columns near-transparent gaps.
                        alpha *= (column & 1) == 0
                                ? LINE_MIN + (1f - LINE_MIN) * unitHash(shape.seed, 0x11AE, column, flowCell)
                                : LINE_GAP_ALPHA;
                    }
                }
                if (column == 0) {
                    r0 = r;
                }
                gridArgb[row + column] = withAlpha(argb, alpha);
                gridPosition(row + column, k, r, cos[column], sin[column]);
            }
            gridArgb[row + segments] = gridArgb[row];
            gridPosition(row + segments, k, r0, cos[segments], sin[segments]);
        }
    }

    /** Stores the grid point's x and z: radius around the axis, plus the ring's whip and bend. */
    private void gridPosition(int i, int k, float r, float cos, float sin) {
        float x = r * cos + ringWhipX[k];
        float z = r * sin + ringWhipZ[k];
        if (bending) {
            // Branch rather than add a zero offset, so an unbent mesh keeps its exact floats (including -0.0).
            x += ringOx[k];
            z += ringOz[k];
        }
        gridX[i] = x;
        gridZ[i] = z;
    }

    private void shellVertex(int k, int j, int stride) {
        int i = k * stride + j;
        sink.vertex(gridX[i], ringY[k], gridZ[i], gridArgb[i], columnU[j], ringV[k]);
        if (shellTee != null) {
            shellTee.vertex(gridX[i], ringY[k], gridZ[i], gridArgb[i], columnU[j], ringV[k]);
        }
    }

    private int diamonds(StyleParams style, int flickerFrame, float flickerFrac) {
        int written = 0;
        double flickerS = PlumeMath.smoothNoiseWeight(flickerFrac);
        double flickerW0 = 1 - flickerS;
        double flickerNorm = PlumeMath.smoothNoiseNorm(flickerW0, flickerS);
        int equatorArgb = lerpArgb(style.diamondArgb(), style.fringeArgb(), FRINGE_BLEND);
        for (int i = 0; i < diamondCount; i++) {
            double centre = diamondT[i] * shape.length;
            double halfLength = diamondHalfT[i] * shape.length;
            float re = (float) diamondRadius[i];
            float flicker = PlumeMath.smoothNoise(unitHash(shape.seed, i, flickerFrame, -1),
                    unitHash(shape.seed, i, flickerFrame + 1, -1), flickerW0, flickerS, flickerNorm);
            float alpha = (float) diamondAlpha[i] * shape.brightness * (0.85f + 0.15f * flicker);
            int tip = withAlpha(style.diamondArgb(), alpha);
            int equator = withAlpha(equatorArgb, alpha);
            float yc = (float) -centre;
            float yFront = (float) (-centre + halfLength);
            float yBack = (float) (-centre - halfLength);
            // Shift diamond tips and equator along the bent centreline once past bendStart.
            double tFront = diamondT[i] - diamondHalfT[i];
            double tCenter = diamondT[i];
            double tBack = diamondT[i] + diamondHalfT[i];
            boolean shifted = bending && tBack > bendStart;
            float ox = 0, oz = 0;
            float oxFront = 0, ozFront = 0;
            float oxBack = 0, ozBack = 0;
            if (shifted) {
                double oCenter = bendOffset(tCenter);
                ox = (float) (oCenter * bendDirX);
                oz = (float) (oCenter * bendDirZ);
                double oFront = bendOffset(tFront);
                oxFront = (float) (oFront * bendDirX);
                ozFront = (float) (oFront * bendDirZ);
                double oBack = bendOffset(tBack);
                oxBack = (float) (oBack * bendDirX);
                ozBack = (float) (oBack * bendDirZ);
            }
            for (int j = 0; j < DIAMOND_SEGMENTS; j++) {
                float x0 = re * DIAMOND_COS[j];
                float z0 = re * DIAMOND_SIN[j];
                float x1 = re * DIAMOND_COS[j + 1];
                float z1 = re * DIAMOND_SIN[j + 1];
                if (shifted) {
                    x0 += ox;
                    z0 += oz;
                    x1 += ox;
                    z1 += oz;
                }
                sink.vertex(oxFront, yFront, ozFront, tip, DIAMOND_U, DIAMOND_V);
                sink.vertex(oxFront, yFront, ozFront, tip, DIAMOND_U, DIAMOND_V);
                sink.vertex(x1, yc, z1, equator, DIAMOND_U, DIAMOND_V);
                sink.vertex(x0, yc, z0, equator, DIAMOND_U, DIAMOND_V);

                sink.vertex(x0, yc, z0, equator, DIAMOND_U, DIAMOND_V);
                sink.vertex(x1, yc, z1, equator, DIAMOND_U, DIAMOND_V);
                sink.vertex(oxBack, yBack, ozBack, tip, DIAMOND_U, DIAMOND_V);
                sink.vertex(oxBack, yBack, ozBack, tip, DIAMOND_U, DIAMOND_V);
            }
            written += 2 * DIAMOND_SEGMENTS * 4;
        }
        return written;
    }

    private int splash(Lod lod) {
        int argb = splashBaseArgb(shape.style);
        float alphaScale = splashAlphaScale();
        double nx = shape.nx;
        double ny = shape.ny;
        double nz = shape.nz;
        double len = Math.sqrt(nx * nx + ny * ny + nz * nz);
        if (len < 1e-6) {
            nx = 0;
            ny = 1;
            nz = 0;
        } else {
            nx /= len;
            ny /= len;
            nz /= len;
        }
        // a = normalize(helper x n), b = n x a, with a helper axis that is not parallel to n.
        double hx = Math.abs(ny) < 0.9 ? 0 : 1;
        double hy = Math.abs(ny) < 0.9 ? 1 : 0;
        double ax = hy * nz;
        double ay = -hx * nz;
        double az = hx * ny - hy * nx;
        double aLen = Math.sqrt(ax * ax + ay * ay + az * az);
        ax /= aLen;
        ay /= aLen;
        az /= aLen;
        double bx = ny * az - nz * ay;
        double by = nz * ax - nx * az;
        double bz = nx * ay - ny * ax;

        float rCut = (float) bodyRadius(cut);
        splashRadii[0] = 0;
        splashRadii[1] = rCut;
        splashRadii[2] = Math.max(rCut, 0.6f * shape.splashRadius);
        splashRadii[3] = Math.max(rCut, shape.splashRadius);

        int segments = lod.segments;
        float[] cos = COS[lod.ordinal()];
        float[] sin = SIN[lod.ordinal()];
        int hotCoreArgb = hotCoreArgb(shape.style, argb);
        int outerFireArgb = outerFireArgb(shape.style, argb);
        fillSplashGrid(segments);
        int stride = segments + 1;
        for (int band = 0; band < SPLASH_ALPHA.length - 1; band++) {
            int c0 = band == 0 ? hotCoreArgb : (band == 1 ? argb : outerFireArgb);
            int c1 = band == 0 ? argb : outerFireArgb;
            int argb0 = withAlpha(c0, SPLASH_ALPHA[band] * alphaScale);
            int argb1 = withAlpha(c1, SPLASH_ALPHA[band + 1] * alphaScale);
            for (int j = 0; j < segments; j++) {
                splashVertex(band * stride, j, segments, argb0, cos, sin, ax, ay, az, bx, by, bz, nx, ny, nz);
                splashVertex(band * stride, j + 1, segments, argb0, cos, sin, ax, ay, az, bx, by, bz, nx, ny, nz);
                splashVertex((band + 1) * stride, j + 1, segments, argb1, cos, sin, ax, ay, az, bx, by, bz, nx, ny, nz);
                splashVertex((band + 1) * stride, j, segments, argb1, cos, sin, ax, ay, az, bx, by, bz, nx, ny, nz);
            }
        }
        return (SPLASH_ALPHA.length - 1) * segments * 4;
    }

    /**
     * Fills the splash grid: per radius index b (0 at the centre to the outer rim) and column j, the radius with its
     * animated flame tongue and the billow lift off the surface. The seam column shares column 0's hashes, so it
     * copies column 0.
     */
    private void fillSplashGrid(int segments) {
        int stride = segments + 1;
        boolean cloudy = shape.style.cloudTexture();
        float tongueJitter = cloudy ? SPLASH_TONGUE_JITTER * 1.35f : SPLASH_TONGUE_JITTER;
        float billowLift = cloudy ? SPLASH_BILLOW_LIFT * 1.65f : SPLASH_BILLOW_LIFT;
        for (int b = 0; b < SPLASH_ALPHA.length; b++) {
            int row = b * stride;
            float r = splashRadii[b];
            for (int col = 0; col < segments; col++) {
                float radius = r;
                double lift = 0;
                if (b >= 1 && radius > 0) {
                    // Animated chaotic flame tongues around the splash perimeter and billowing lift off the surface.
                    float tongue = jitterHash(shape.seed ^ 0x6A09E667, b, col);
                    float tongueScale = b == 1 ? 0.5f : 1f;
                    radius *= 1f + tongueJitter * tongueScale * (2f * tongue - 1f);
                    float billow = jitterHash(shape.seed ^ 0xBB67AE85, b, col);
                    float liftWeight = b == 1 ? 1f : (b == 2 ? 0.65f : 0.15f);
                    lift = shape.baseRadius * billowLift * liftWeight * (0.35 + 0.65 * billow);
                }
                splashGridRadius[row + col] = radius;
                splashGridLift[row + col] = lift;
            }
            splashGridRadius[row + segments] = splashGridRadius[row];
            splashGridLift[row + segments] = splashGridLift[row];
        }
    }

    /** Splash vertex at column {@code j} of the splash grid row starting at {@code row}. */
    private void splashVertex(int row, int j, int segments, int argb, float[] cos, float[] sin,
                              double ax, double ay, double az, double bx, double by, double bz,
                              double nx, double ny, double nz) {
        float radius = splashGridRadius[row + j];
        double lift = splashGridLift[row + j];
        double c = radius * cos[j];
        double s = radius * sin[j];
        float x = (float) (c * ax + s * bx + lift * nx);
        float y = (float) (-cut + c * ay + s * by + lift * ny);
        float z = (float) (c * az + s * bz + lift * nz);
        float u = FLOW_U0 + U_SPAN * j / segments;
        float v = radius / 2 / shape.style.flowStretch() - scroll;
        sink.vertex(x, y, z, argb, u, v);
        if (depthSink != null) {
            depthSink.vertex(x, y, z, argb, u, v);
        }
    }

    /**
     * Raptor 3 style axial colour gradient: deeper blue near the nozzle (0..1/8), transitioning into original
     * Plasma purple (2/8..4/8), then blending into the Traditional orange + purple mix across 5/8..8/8.
     */
    private static int axialGradientArgb(StyleParams style, float t) {
        float tc = Math.max(0f, Math.min(1f, t));
        if (tc < 1f / 8f) {
            return style.nozzleArgb();
        }
        if (tc < 2f / 8f) {
            return lerpArgb(style.nozzleArgb(), style.midArgb(), (tc - 1f / 8f) * 8f);
        }
        if (tc < 4f / 8f) {
            return style.midArgb();
        }
        return lerpArgb(style.midArgb(), style.tailArgb(), (tc - 4f / 8f) * 2f);
    }

    /**
     * Intense white glowing flat cylinder right at the nozzle exit (persistent across all LODs): three stacked
     * additive layers so the combustion throat blazes far brighter than the shock diamonds.
     */
    private int nozzleGlow(Lod lod) {
        int segments = lod.segments;
        float[] cos = COS[lod.ordinal()];
        float[] sin = SIN[lod.ordinal()];
        float yTop = -0.01f;
        float baseDepth = Math.min(cut, Math.max(0.10f, shape.baseRadius * 0.30f));
        float alpha = Math.min(1f, shape.brightness);
        int white = withAlpha(0xFFFFFFFF, alpha);
        int outerRim = withAlpha(0xFFFFFFFF, alpha * 0.95f);
        glowRadii[0] = shape.baseRadius * 0.90f;
        glowRadii[1] = shape.baseRadius * 0.72f;
        glowRadii[2] = shape.baseRadius * 0.52f;
        glowDepths[0] = baseDepth;
        glowDepths[1] = baseDepth * 0.85f;
        glowDepths[2] = baseDepth * 0.65f;
        for (int layer = 0; layer < GLOW_LAYERS; layer++) {
            float r = glowRadii[layer];
            float yBot = -Math.min(cut, glowDepths[layer]);
            int edge = layer == 0 ? outerRim : white;
            for (int j = 0; j < segments; j++) {
                float x0 = r * cos[j];
                float z0 = r * sin[j];
                float x1 = r * cos[j + 1];
                float z1 = r * sin[j + 1];
                // Short glowing cylindrical wall right at the nozzle lip.
                sink.vertex(x0, yTop, z0, edge, DIAMOND_U, DIAMOND_V);
                sink.vertex(x1, yTop, z1, edge, DIAMOND_U, DIAMOND_V);
                sink.vertex(x1, yBot, z1, edge, DIAMOND_U, DIAMOND_V);
                sink.vertex(x0, yBot, z0, edge, DIAMOND_U, DIAMOND_V);
                // Flat glowing white disc facing out of the nozzle.
                sink.vertex(0f, yBot, 0f, white, DIAMOND_U, DIAMOND_V);
                sink.vertex(0f, yBot, 0f, white, DIAMOND_U, DIAMOND_V);
                sink.vertex(x1, yBot, z1, edge, DIAMOND_U, DIAMOND_V);
                sink.vertex(x0, yBot, z0, edge, DIAMOND_U, DIAMOND_V);
            }
        }
        return 6 * segments * 4;
    }

    /** Body radius at distance {@code d} from the nozzle: profile, diamond pinch, altitude bell expansion and hit flare. */
    private double bodyRadius(double d) {
        double t = d / shape.length;
        StyleParams style = shape.style;
        double r = shape.baseRadius * (style.profile() == ProfileKind.DIAMOND_WAIST
                ? PlumeMath.diamondProfile(t)
                : PlumeMath.wideningProfile(t, style.endScale()));
        if (pinchCount > 0) {
            r *= 1 - PINCH_DEPTH * diamondExpansionFade * pinch(t);
        }
        if (expansionTan > 0) {
            r += shape.length * expansionTan * PlumeMath.expansionBell(t);
        }
        if (bendExpansionTan > 0 && t > bendStart) {
            r += shape.length * (t - bendStart) * bendExpansionTan;
        }
        if (shape.hit) {
            r *= 1 + FLARE_GAIN * Math.max(0, Math.min(1, (d / cut - FLARE_START) / (1 - FLARE_START)));
        }
        return r;
    }

    /**
     * 1 at each diamond centre, 0 at each dark-cell centre (a quarter cell after the cell start), cosine-smooth
     * between; 0 before the first dark centre, and relaxing to 0 again over half a cell after the last diamond.
     */
    private double pinch(double t) {
        double prev = 0; // previous diamond centre
        for (int i = 0; i < pinchCount; i++) {
            double cell = 4 * diamondHalfT[i];
            double dark = diamondT[i] - cell / 2;
            if (t < dark) {
                return i == 0 ? 0 : blend(prev, 1, dark, 0, t);
            }
            if (t < diamondT[i]) {
                return blend(dark, 0, diamondT[i], 1, t);
            }
            prev = diamondT[i];
        }
        if (pinchCount == 0 || t >= prev + 2 * diamondHalfT[pinchCount - 1]) {
            return 0;
        }
        return blend(prev, 1, prev + 2 * diamondHalfT[pinchCount - 1], 0, t);
    }

    private static double blend(double t0, double v0, double t1, double v1, double t) {
        double x = (t - t0) / (t1 - t0);
        return v0 + (v1 - v0) * (0.5 - 0.5 * Math.cos(Math.PI * x));
    }

    private static float frac(double x) {
        return (float) (x - Math.floor(x));
    }

    private static float tailFade(float t) {
        return t <= TAIL_START ? 1f : Math.max(0f, 1f - (t - TAIL_START) / (1f - TAIL_START));
    }

    /** Replaces the alpha with the colour's own alpha times {@code alpha} (clamped to [0,1]). */
    private static int withAlpha(int argb, float alpha) {
        float a = Math.max(0f, Math.min(1f, alpha));
        return (Math.round((argb >>> 24) * a) << 24) | (argb & 0xFFFFFF);
    }

    private static int lerpArgb(int from, int to, float f) {
        int result = 0;
        for (int shift = 0; shift < 32; shift += 8) {
            int a = (from >>> shift) & 0xFF;
            int b = (to >>> shift) & 0xFF;
            result |= Math.round(a + (b - a) * f) << shift;
        }
        return result;
    }

    /** Crisp stepped hash in [0, 1) for snappy fire turbulence (no smoothstep jelly interpolation). */
    private float jitterHash(int a, int b, int c) {
        return unitHash(a, b, c, jitterFrame);
    }

    /** Deterministic integer hash mapped to [0, 1). */
    private static float unitHash(int a, int b, int c, int d) {
        int h = a * 0x9E3779B1;
        h = Integer.rotateLeft(h ^ b, 13) * 0x85EBCA77;
        h = Integer.rotateLeft(h ^ c, 13) * 0xC2B2AE3D;
        h = Integer.rotateLeft(h ^ d, 13) * 0x27D4EB2F;
        h ^= h >>> 16;
        h *= 0x7FEB352D;
        h ^= h >>> 15;
        h *= 0x846CA68B;
        h ^= h >>> 16;
        return (h >>> 8) * 0x1p-24f;
    }

    private static void fillCircle(float[] cos, float[] sin, int segments) {
        for (int j = 0; j < segments; j++) {
            double angle = 2 * Math.PI * j / segments;
            cos[j] = (float) Math.cos(angle);
            sin[j] = (float) Math.sin(angle);
        }
        cos[segments] = cos[0]; // close the seam exactly
        sin[segments] = sin[0];
    }

    private static int maxRings() {
        int max = 0;
        for (Lod lod : Lod.values()) {
            max = Math.max(max, lod.rings);
        }
        return max;
    }

    private static int maxSegments() {
        int max = 0;
        for (Lod lod : Lod.values()) {
            max = Math.max(max, lod.segments);
        }
        return max;
    }

    private static int clamp(int v, int lo, int hi) {
        return Math.max(lo, Math.min(hi, v));
    }
}
