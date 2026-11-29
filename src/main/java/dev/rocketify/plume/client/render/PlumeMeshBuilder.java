package dev.rocketify.plume.client.render;

import dev.rocketify.plume.math.PlumeMath;
import dev.rocketify.plume.style.ProfileKind;
import dev.rocketify.plume.style.StyleParams;

/**
 * Builds the plume mesh as quads into a {@link PlumeVertexSink}. Pure geometry, no Minecraft imports.
 * Emission order: core shell, body shell, sheath shell, diamonds, splash.
 *
 * <p>One instance owns its scratch arrays and is not thread-safe; {@link #build} does not allocate.
 */
public final class PlumeMeshBuilder {
    private static final int MAX_DIAMONDS = 32;

    private static final int DIAMOND_SEGMENTS = 8;
    private static final int MAX_RINGS = maxRings();

    private static final float CORE_RADIUS = 0.35f;
    private static final float CORE_LENGTH = 0.4f;
    private static final float SHEATH_RADIUS = 1.25f;
    private static final float SHEATH_ALPHA = 0.35f;
    private static final double PINCH_DEPTH = 0.08;
    private static final double PINCH_WIDTH = 0.35;
    private static final double FLARE_START = 0.85;
    private static final double FLARE_GAIN = 0.6;
    private static final float TAIL_START = 0.7f;
    private static final float JITTER = 0.12f;
    private static final double DIAMOND_HALF_LENGTH = 0.45;
    private static final double DIAMOND_EQUATOR = 0.55;
    private static final float FRINGE_BLEND = 0.3f;
    /** Splash alpha at radii {0, r_cut, 0.6·S, S}, before the per-style scale. */
    private static final float[] SPLASH_ALPHA = {0.9f, 0.9f, 0.5f, 0f};
    /** Body alpha at which the splash keeps {@link #SPLASH_ALPHA} unscaled (Plasma's body alpha). */
    private static final float SPLASH_REFERENCE_BODY_ALPHA = 0.75f;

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
    private final double[] diamondScale = new double[MAX_DIAMONDS];
    private final float[] ringY = new float[MAX_RINGS];
    private final float[] ringT = new float[MAX_RINGS];
    private final float[] ringRadius = new float[MAX_RINGS];
    private final float[] ringV = new float[MAX_RINGS];
    private final int[] ringArgb = new int[MAX_RINGS];
    private final float[] splashRadii = new float[SPLASH_ALPHA.length];

    // Per-build state, set at the start of build() and cleared at the end.
    private PlumeShape shape;
    private PlumeVertexSink sink;
    private float cut;
    private int diamondCount;
    private int pinchCount;
    private float scroll;
    private int jitterFrame;

    /** Upper bound on the vertices {@link #build} writes for this Lod. */
    public static int maxVertices(Lod lod, int maxDiamonds) {
        int shellQuads = (lod.rings - 1) * lod.segments;
        int diamonds = clamp(maxDiamonds, 0, MAX_DIAMONDS);
        return 3 * shellQuads * 4 + diamonds * 2 * DIAMOND_SEGMENTS * 4 + (SPLASH_ALPHA.length - 1) * lod.segments * 4;
    }

    /** Writes the plume mesh into {@code out} and returns the number of vertices written. */
    public int build(PlumeShape s, Lod lod, float timeSeconds, PlumeVertexSink out) {
        StyleParams style = s.style;
        float cutLength = Math.min(s.cut, s.length);
        if (style == null || s.length <= 0 || s.baseRadius <= 0 || cutLength <= 0) {
            return 0;
        }
        shape = s;
        sink = out;
        cut = cutLength;
        diamondCount = style.diamonds()
                ? PlumeMath.diamonds(s.length, s.baseRadius, clamp(s.maxDiamonds, 0, MAX_DIAMONDS), diamondT, diamondScale)
                : 0;
        pinchCount = style.profile() == ProfileKind.DIAMOND_WAIST ? diamondCount : 0;
        double scrolled = (double) timeSeconds * style.scrollSpeed();
        scroll = (float) (scrolled - Math.floor(scrolled)); // the texture repeats, so only the fraction matters
        jitterFrame = (int) Math.floor(timeSeconds * 8.0);

        float bodyAlpha = style.bodyAlpha() * s.brightness;
        int written = shell(lod, 0, CORE_RADIUS, Math.min(cut, CORE_LENGTH * s.length), style.coreArgb(), s.brightness);
        written += shell(lod, 1, 1f, cut, style.bodyArgb(), bodyAlpha);
        if (lod != Lod.FAR) {
            written += shell(lod, 2, SHEATH_RADIUS, cut, style.sheathArgb(), bodyAlpha * SHEATH_ALPHA);
            if (diamondCount > 0) {
                written += diamonds(style, (int) Math.floor(timeSeconds * 20.0));
            }
        }
        if (s.hit && s.splashRadius > 0) {
            // Softer splashes for faint styles (Ion, Vent): scaled by bodyAlpha relative to Plasma, capped at 1.
            float splashScale = Math.min(1f, style.bodyAlpha() / SPLASH_REFERENCE_BODY_ALPHA);
            written += splash(lod, style.bodyArgb(), splashScale * s.brightness);
        }
        shape = null;
        sink = null;
        return written;
    }

    private int shell(Lod lod, int shellIndex, float radiusMul, float shellLength, int argb, float alpha) {
        int rings = lod.rings;
        int segments = lod.segments;
        for (int k = 0; k < rings; k++) {
            double d = (double) shellLength * k / (rings - 1);
            float t = (float) (d / shape.length);
            ringY[k] = (float) -d;
            ringT[k] = t;
            ringRadius[k] = (float) (radiusMul * bodyRadius(d));
            ringV[k] = (float) (d / 2 - scroll);
            ringArgb[k] = withAlpha(argb, alpha * tailFade(t));
        }
        float[] cos = COS[lod.ordinal()];
        float[] sin = SIN[lod.ordinal()];
        int ringKey = shellIndex * MAX_RINGS;
        for (int k = 0; k < rings - 1; k++) {
            for (int j = 0; j < segments; j++) {
                ringVertex(k, j, segments, ringKey, cos, sin);
                ringVertex(k, j + 1, segments, ringKey, cos, sin);
                ringVertex(k + 1, j + 1, segments, ringKey, cos, sin);
                ringVertex(k + 1, j, segments, ringKey, cos, sin);
            }
        }
        return (rings - 1) * segments * 4;
    }

    private void ringVertex(int k, int j, int segments, int ringKey, float[] cos, float[] sin) {
        float r = ringRadius[k];
        float t = ringT[k];
        if (t > TAIL_START) {
            // Ramp the jitter in over the tail so the shell has no kink at t = 0.7.
            float amount = JITTER * Math.min(1f, (t - TAIL_START) / (1f - TAIL_START));
            float h = unitHash(shape.seed, ringKey + k, j % segments, jitterFrame);
            r *= 1f + amount * (2f * h - 1f);
        }
        sink.vertex(r * cos[j], ringY[k], r * sin[j], ringArgb[k], (float) j / segments, ringV[k]);
    }

    private int diamonds(StyleParams style, int flickerFrame) {
        int written = 0;
        int equatorArgb = lerpArgb(style.diamondArgb(), style.fringeArgb(), FRINGE_BLEND);
        for (int i = 0; i < diamondCount; i++) {
            double centre = diamondT[i] * shape.length;
            double localRadius = bodyRadius(centre) * diamondScale[i];
            double halfLength = DIAMOND_HALF_LENGTH * localRadius;
            if (centre + halfLength > cut) {
                continue;
            }
            float re = (float) (DIAMOND_EQUATOR * localRadius);
            float flicker = unitHash(shape.seed, i, flickerFrame, -1);
            float alpha = (float) diamondScale[i] * shape.brightness * (0.85f + 0.15f * flicker);
            int tip = withAlpha(style.diamondArgb(), alpha);
            int equator = withAlpha(equatorArgb, alpha);
            float yc = (float) -centre;
            float yFront = (float) (-centre + halfLength);
            float yBack = (float) (-centre - halfLength);
            for (int j = 0; j < DIAMOND_SEGMENTS; j++) {
                float x0 = re * DIAMOND_COS[j];
                float z0 = re * DIAMOND_SIN[j];
                float x1 = re * DIAMOND_COS[j + 1];
                float z1 = re * DIAMOND_SIN[j + 1];
                sink.vertex(0, yFront, 0, tip, 0.5f, 0.5f);
                sink.vertex(0, yFront, 0, tip, 0.5f, 0.5f);
                sink.vertex(x1, yc, z1, equator, 0.5f, 0.5f);
                sink.vertex(x0, yc, z0, equator, 0.5f, 0.5f);

                sink.vertex(x0, yc, z0, equator, 0.5f, 0.5f);
                sink.vertex(x1, yc, z1, equator, 0.5f, 0.5f);
                sink.vertex(0, yBack, 0, tip, 0.5f, 0.5f);
                sink.vertex(0, yBack, 0, tip, 0.5f, 0.5f);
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
                argb, (float) j / segments, r / 2 - scroll);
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

    /** 1 at each diamond centre, falling linearly to 0 within ±0.35 of that diamond's spacing. */
    private double pinch(double t) {
        double p = 0;
        for (int i = 0; i < pinchCount; i++) {
            double f = 1 - Math.abs(t - diamondT[i]) / (PINCH_WIDTH * spacing(i));
            if (f > p) {
                p = f;
            }
        }
        return p;
    }

    private double spacing(int i) {
        if (i + 1 < pinchCount) {
            return diamondT[i + 1] - diamondT[i];
        }
        if (i > 0) {
            return diamondT[i] - diamondT[i - 1];
        }
        // A lone diamond: the step PlumeMath.diamonds would take next (0.9 x local diameter).
        return 0.9 * 2 * shape.baseRadius * PlumeMath.diamondProfile(diamondT[0]) / shape.length;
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

    private static int clamp(int v, int lo, int hi) {
        return Math.max(lo, Math.min(hi, v));
    }
}
