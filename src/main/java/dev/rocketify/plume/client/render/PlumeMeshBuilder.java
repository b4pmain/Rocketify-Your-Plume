package dev.rocketify.plume.client.render;

import dev.rocketify.plume.math.PlumeMath;
import dev.rocketify.plume.style.PlumeStyle;
import dev.rocketify.plume.style.ProfileKind;
import dev.rocketify.plume.style.StyleParams;
import dev.rocketify.plume.style.StyleTable;

/**
 * Builds the plume mesh as quads into a {@link PlumeVertexSink}. Pure geometry, no Minecraft imports.
 * Emission order: body shell, streak shell (styles with streaks), sheath shell (not at FAR), diamonds (not at FAR),
 * splash. There is no core shell.
 *
 * <p>Textures are two-column atlases: the body, sheath, diamonds and splash sample u in [0, 0.5) (the flow
 * texture); the streak shell samples u in [0.5, 1) (sparse fast lines). Both halves repeat along v.
 *
 * <p>{@link #buildDepthHull} emits only the outermost shell at the Lod (sheath, or body at FAR) and the splash,
 * with exactly the geometry {@link #build} gives them.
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
    private static final float STREAK_RADIUS = 0.85f;
    private static final float STREAK_ALPHA = 0.6f;
    /** The streak shell scrolls this much faster than the body, each column varied by up to the spread. */
    private static final double STREAK_SCROLL = 1.5;
    private static final double STREAK_SPEED_SPREAD = 0.15;
    /** Untextured (LIGHTNING) streak shell: line columns get [LINE_MIN, 1] of the alpha, gap columns this. */
    private static final float LINE_MIN = 0.6f;
    private static final float LINE_GAP_ALPHA = 0.05f;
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
    private static final float JITTER = 0.20f;
    /** Tail jitter frames per second: a new frame every 2 game ticks. */
    private static final double JITTER_RATE = 10;
    /** Weight of the fine (per ring, per column) hash; the coarse (2x2 cell) hash gets the rest. */
    private static final float JITTER_FINE = 0.6f;
    /** Tail alpha is multiplied by noise in [TAIL_ALPHA_MIN, 1], ramped in over the tail. */
    private static final float TAIL_ALPHA_MIN = 0.4f;
    private static final float FRINGE_BLEND = 0.3f;
    /** Splash alpha at radii {0, r_cut, 0.6·S, S}, before the per-style scale. */
    private static final float[] SPLASH_ALPHA = {0.9f, 0.9f, 0.5f, 0f};
    /** Body alpha at which the splash keeps {@link #SPLASH_ALPHA} unscaled (Plasma's body alpha). */
    private static final float SPLASH_REFERENCE_BODY_ALPHA = StyleTable.of(PlumeStyle.PLASMA).bodyAlpha();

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
    /** Scroll offset per quad column; uniform except on the streak shell. */
    private final float[] columnScroll = new float[MAX_SEGMENTS];
    private final float[] splashRadii = new float[SPLASH_ALPHA.length];

    // Per-build state, set at the start of build() and cleared at the end.
    private PlumeShape shape;
    private PlumeVertexSink sink;
    private float cut;
    private int diamondCount;
    private int pinchCount;
    private double flow;
    private float scroll;
    private int jitterFrame;
    /** True when this build bends the tail; when false the geometry is exactly the unbent mesh. */
    private boolean bending;
    private double bendStart;
    private double bendTip;
    private double bendDirX;
    private double bendDirZ;
    // Per-shell state, set by shell().
    private int shellKind;
    private int jitterKey;
    private int shellArgb;
    private float shellU0;
    private int diamondVertices;

    /** Diamond vertices written by the last {@link #build}. */
    int diamondVerticesWritten() {
        return diamondVertices;
    }

    /** Upper bound on the vertices {@link #build} writes for this Lod: body, streak and sheath shells. */
    public static int maxVertices(Lod lod, int maxDiamonds) {
        int shellQuads = (lod.rings - 1) * lod.segments;
        int diamonds = clamp(maxDiamonds, 0, MAX_DIAMONDS);
        return 3 * shellQuads * 4 + diamonds * 2 * DIAMOND_SEGMENTS * 4 + (SPLASH_ALPHA.length - 1) * lod.segments * 4;
    }

    /** Writes the plume mesh into {@code out} and returns the number of vertices written. */
    public int build(PlumeShape s, Lod lod, float timeSeconds, PlumeVertexSink out) {
        if (!begin(s, timeSeconds, out)) {
            return 0;
        }
        StyleParams style = s.style;
        int written = bodyShell(lod);
        if (style.streaks()) {
            written += shell(lod, SHELL_STREAK, STREAK_RADIUS, style.streakArgbA(), bodyAlpha() * STREAK_ALPHA);
        }
        if (lod != Lod.FAR) {
            written += sheathShell(lod);
            if (diamondCount > 0) {
                diamondVertices = diamonds(style, (int) Math.floor(timeSeconds * 20.0));
                written += diamondVertices;
            }
        }
        written += splashIfHit(lod);
        end();
        return written;
    }

    /**
     * Writes only the outermost shell drawn at this Lod (the sheath, or the body at FAR) plus the splash when the
     * plume hits, with the same geometry as {@link #build} for the same shape and time. Returns the vertex count.
     */
    public int buildDepthHull(PlumeShape s, Lod lod, float timeSeconds, PlumeVertexSink out) {
        if (!begin(s, timeSeconds, out)) {
            return 0;
        }
        int written = lod == Lod.FAR ? bodyShell(lod) : sheathShell(lod);
        written += splashIfHit(lod);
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
        shape = s;
        sink = out;
        cut = cutLength;
        diamondCount = style.diamonds()
                ? PlumeMath.diamondCells(s.length, s.baseRadius, cutLength, clamp(s.maxDiamonds, 0, MAX_DIAMONDS),
                        diamondT, diamondHalfT, diamondRadius, diamondAlpha)
                : 0;
        pinchCount = style.profile() == ProfileKind.DIAMOND_WAIST ? diamondCount : 0;
        flow = (double) timeSeconds * style.scrollSpeed() * SCROLL_GAIN;
        scroll = frac(flow); // the texture repeats, so only the fraction matters
        jitterFrame = (int) Math.floor(timeSeconds * JITTER_RATE);
        setUpBend(s);
        return true;
    }

    /**
     * Sets the bend for this build: off for a hit plume, a zero direction or a zero angle. The bend starts at the
     * end of the last diamond cell (or {@link PlumeMath#BEND_TAIL_START}); the cells come from {@link #begin} at
     * every Lod, so the bend is the same at every Lod and for the depth hull.
     */
    private void setUpBend(PlumeShape s) {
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
    }

    /** Lateral bend offset magnitude at fraction {@code t} of the length; only valid while {@link #bending}. */
    private double bendOffset(double t) {
        return bendTip * PlumeMath.bendWeight(t, bendStart);
    }

    private void end() {
        shape = null;
        sink = null;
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

    private int splashIfHit(Lod lod) {
        if (!shape.hit || shape.splashRadius <= 0) {
            return 0;
        }
        // Softer splashes for faint styles (Ion, Vent): scaled by bodyAlpha relative to Plasma, capped at 1.
        StyleParams style = shape.style;
        float splashScale = Math.min(1f, style.bodyAlpha() / SPLASH_REFERENCE_BODY_ALPHA);
        return splash(lod, style.bodyArgb(), splashScale * shape.brightness);
    }

    private int shell(Lod lod, int kind, float radiusMul, int argb, float alpha) {
        int rings = lod.rings;
        int segments = lod.segments;
        shellKind = kind;
        // The streak shell follows the body's tail jitter and noise, so it stays inside the body.
        jitterKey = (kind == SHELL_SHEATH ? 1 : 0) * MAX_RINGS;
        shellArgb = argb;
        shellU0 = kind == SHELL_STREAK ? LINES_U0 : FLOW_U0;
        for (int k = 0; k < rings; k++) {
            double d = (double) cut * k / (rings - 1);
            float t = (float) (d / shape.length);
            ringY[k] = (float) -d;
            ringT[k] = t;
            ringRadius[k] = (float) (radiusMul * bodyRadius(d));
            ringHalfD[k] = (float) (d / 2);
            ringAlpha[k] = alpha * tailFade(t);
            if (bending) {
                double offset = bendOffset(d / shape.length);
                ringOx[k] = (float) (offset * bendDirX);
                ringOz[k] = (float) (offset * bendDirZ);
            }
        }
        for (int j = 0; j < segments; j++) {
            if (kind == SHELL_STREAK) {
                // Per-column speed in [1 - spread, 1 + spread] so lines don't move in lockstep.
                double speed = STREAK_SCROLL
                        * (1 + STREAK_SPEED_SPREAD * (2 * unitHash(shape.seed, 0x57AE, j, 0) - 1));
                columnScroll[j] = frac(flow * speed);
            } else {
                columnScroll[j] = scroll;
            }
        }
        float[] cos = COS[lod.ordinal()];
        float[] sin = SIN[lod.ordinal()];
        for (int k = 0; k < rings - 1; k++) {
            for (int j = 0; j < segments; j++) {
                ringVertex(k, j, j, segments, cos, sin);
                ringVertex(k, j + 1, j, segments, cos, sin);
                ringVertex(k + 1, j + 1, j, segments, cos, sin);
                ringVertex(k + 1, j, j, segments, cos, sin);
            }
        }
        return (rings - 1) * segments * 4;
    }

    /** Vertex at ring {@code k}, column {@code j}, of the quad in column {@code quad} (which sets its scroll). */
    private void ringVertex(int k, int j, int quad, int segments, float[] cos, float[] sin) {
        int column = j % segments; // the seam column shares hashes and tints with column 0
        float r = ringRadius[k];
        float t = ringT[k];
        float alpha = ringAlpha[k];
        if (t > TAIL_START) {
            // Ramp the chaos in over the tail so the shell has no kink at t = 0.7.
            float ramp = Math.min(1f, (t - TAIL_START) / (1f - TAIL_START));
            float fine = unitHash(shape.seed, jitterKey + k, column, jitterFrame);
            float coarse = unitHash(shape.seed ^ 0x5BD1E995, jitterKey + (k >> 1), column >> 1, jitterFrame);
            float h = JITTER_FINE * fine + (1f - JITTER_FINE) * coarse; // in [0, 1)
            r *= 1f + JITTER * ramp * (2f * h - 1f);
            float noise = unitHash(~shape.seed, jitterKey + k, column, jitterFrame);
            alpha *= 1f - ramp * (1f - TAIL_ALPHA_MIN) * (1f - noise);
        }
        int argb = shellArgb;
        if (shellKind == SHELL_STREAK) {
            StyleParams style = shape.style;
            if (shape.textured) {
                // Even columns tint A, odd tint B; the quad blends between them.
                argb = (column & 1) == 0 ? style.streakArgbA() : style.streakArgbB();
            } else {
                // No texture: even columns are lines of hashed brightness, odd columns near-transparent gaps.
                argb = ((column >> 1) & 1) == 0 ? style.streakArgbA() : style.streakArgbB();
                alpha *= (column & 1) == 0
                        ? LINE_MIN + (1f - LINE_MIN) * unitHash(shape.seed, 0x11AE, column, 0)
                        : LINE_GAP_ALPHA;
            }
        }
        float x = r * cos[j];
        float z = r * sin[j];
        if (bending) {
            // Branch rather than add a zero offset, so an unbent mesh keeps its exact floats (including -0.0).
            x += ringOx[k];
            z += ringOz[k];
        }
        sink.vertex(x, ringY[k], z, withAlpha(argb, alpha),
                shellU0 + U_SPAN * j / segments, ringHalfD[k] - columnScroll[quad]);
    }

    private int diamonds(StyleParams style, int flickerFrame) {
        int written = 0;
        int equatorArgb = lerpArgb(style.diamondArgb(), style.fringeArgb(), FRINGE_BLEND);
        for (int i = 0; i < diamondCount; i++) {
            double centre = diamondT[i] * shape.length;
            double halfLength = diamondHalfT[i] * shape.length;
            float re = (float) diamondRadius[i];
            float flicker = unitHash(shape.seed, i, flickerFrame, -1);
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

    private int splash(Lod lod, int argb, float alphaScale) {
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
        for (int band = 0; band < SPLASH_ALPHA.length - 1; band++) {
            float r0 = splashRadii[band];
            float r1 = splashRadii[band + 1];
            int argb0 = withAlpha(argb, SPLASH_ALPHA[band] * alphaScale);
            int argb1 = withAlpha(argb, SPLASH_ALPHA[band + 1] * alphaScale);
            for (int j = 0; j < segments; j++) {
                splashVertex(r0, j, segments, argb0, cos, sin, ax, ay, az, bx, by, bz);
                splashVertex(r0, j + 1, segments, argb0, cos, sin, ax, ay, az, bx, by, bz);
                splashVertex(r1, j + 1, segments, argb1, cos, sin, ax, ay, az, bx, by, bz);
                splashVertex(r1, j, segments, argb1, cos, sin, ax, ay, az, bx, by, bz);
            }
        }
        return (SPLASH_ALPHA.length - 1) * segments * 4;
    }

    private void splashVertex(float r, int j, int segments, int argb, float[] cos, float[] sin,
                              double ax, double ay, double az, double bx, double by, double bz) {
        double c = r * cos[j];
        double s = r * sin[j];
        sink.vertex((float) (c * ax + s * bx), (float) (-cut + c * ay + s * by), (float) (c * az + s * bz),
                argb, FLOW_U0 + U_SPAN * j / segments, r / 2 - scroll);
    }

    /** Body radius at distance {@code d} from the nozzle: profile, diamond pinch and hit flare. */
    private double bodyRadius(double d) {
        double t = d / shape.length;
        StyleParams style = shape.style;
        double r = shape.baseRadius * (style.profile() == ProfileKind.DIAMOND_WAIST
                ? PlumeMath.diamondProfile(t)
                : PlumeMath.wideningProfile(t, style.endScale()));
        if (pinchCount > 0) {
            r *= 1 - PINCH_DEPTH * pinch(t);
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
