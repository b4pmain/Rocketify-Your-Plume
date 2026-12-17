package dev.rocketify.plume.math;

/** Pure maths for plume geometry. No Minecraft imports. */
public final class PlumeMath {
    private static final double LEVEL_ONE = 1.0 / 15;
    private static final double MIN_LENGTH = 1;
    /** No combination of config, style or clustering exceeds this length. */
    public static final double HARD_MAX_LENGTH = 200.0;

    private PlumeMath() {}

    /**
     * Plume length for a normalized thrust {@code n} in [0,1]. Min and max are swapped if
     * reversed and clamped to [1,200]. Below level one the length shrinks linearly to zero.
     */
    public static double lengthFor(double n, double min, double max) {
        if (min > max) {
            double tmp = min;
            min = max;
            max = tmp;
        }
        min = clamp(min, MIN_LENGTH, HARD_MAX_LENGTH);
        max = clamp(max, MIN_LENGTH, HARD_MAX_LENGTH);
        if (n <= 0) {
            return 0;
        }
        if (n >= LEVEL_ONE) {
            return min + (max - min) * (n - LEVEL_ONE) / (14.0 / 15);
        }
        return min * n * 15;
    }

    /** Equivalent engine count for a square cluster of the given width. */
    public static double engineEquivalent(int width) {
        int w = Math.max(1, width);
        return (double) w * w;
    }

    /** Engine-equivalents of the 33-engine test pad: a cluster this big reaches the cluster maximum. */
    public static final double N_FULL = 33.0;

    /** Engine base maximum: the single-engine maximum for a 1x1 engine, the multiblock maximum otherwise. */
    public static double engineBaseMax(int width, double singleMax, double multiMax) {
        return width <= 1 ? singleMax : multiMax;
    }

    /**
     * Full-power length a cluster of {@code n} engine-equivalents can reach. {@code n1} is the equivalent of its
     * largest single member. Grows logarithmically from {@code baseMax} (at n = n1) to {@code clusterMax} (at
     * n = nFull). A cluster maximum below the base never shrinks the plume.
     */
    public static double clusterMax(double baseMax, double clusterMax, double n, double n1, double nFull) {
        return clusterMax(baseMax, clusterMax, n, n1, nFull, 1.0);
    }

    /**
     * As {@link #clusterMax(double, double, double, double, double)}, with the progress raised to
     * {@code progressExponent} (1 = the plain log curve; above 1 the cluster grows slower before reaching full).
     */
    public static double clusterMax(double baseMax, double clusterMax, double n, double n1, double nFull,
                                    double progressExponent) {
        if (clusterMax < baseMax || n <= n1) {
            return baseMax;
        }
        double span = log2(nFull / n1);
        if (span <= 0) {
            return clusterMax;
        }
        double t = clamp(log2(n / n1) / span, 0, 1);
        if (progressExponent != 1.0) {
            t = Math.pow(t, progressExponent);
        }
        return baseMax + (clusterMax - baseMax) * t;
    }

    /**
     * Plume length for a cluster visual power {@code power}: power scaling up to {@code maxLen}, times the style
     * multiplier, never above {@link #HARD_MAX_LENGTH}.
     */
    public static double plumeLength(double power, double minLen, double maxLen, double lengthMul) {
        return Math.min(lengthFor(power, Math.min(minLen, maxLen), maxLen) * lengthMul, HARD_MAX_LENGTH);
    }

    /**
     * Exponential ease of {@code current} toward {@code target} over {@code dtSeconds} with time constant
     * {@code tau}: {@code current + (target - current) * (1 - exp(-dt / tau))}. Frame-rate independent. Returns
     * {@code target} when {@code dt >= 10 tau} or {@code tau <= 0}, and {@code current} when {@code dt <= 0}.
     */
    public static double ease(double current, double target, double dtSeconds, double tau) {
        if (!(dtSeconds > 0)) {
            return current;
        }
        if (!(tau > 0) || dtSeconds >= 10 * tau) {
            return target;
        }
        return current + (target - current) * (1 - Math.exp(-dtSeconds / tau));
    }

    /** Peak of {@link #diamondProfile}: the diamond-waist plume is this many times its start radius at t=1/3. */
    public static final double DIAMOND_PEAK = 1.4;

    /** Radius multiplier along a diamond waist: 1 at t=0, {@link #DIAMOND_PEAK} at t=1/3, 1 at t=1. */
    public static double diamondProfile(double t) {
        t = clamp(t, 0, 1);
        double rise = DIAMOND_PEAK - 1;
        return t <= 1.0 / 3
                ? 1 + rise * smoothstep(0, 1.0 / 3, t)
                : DIAMOND_PEAK - rise * smoothstep(1.0 / 3, 1, t);
    }

    /** Radius scale that eases from 1 at t=0 to {@code endScale} at t=1. */
    public static double wideningProfile(double t, double endScale) {
        return 1 + (endScale - 1) * smoothstep(0, 1, t);
    }

    /**
     * Splash radius growing with remaining distance, clamped to [radiusAtHit, maxRadius]. A {@code maxRadius} of
     * 0 (or less) means no splash and returns 0.
     */
    public static double splashRadius(double radiusAtHit, double remaining, double spread, double maxRadius) {
        if (!(maxRadius > 0)) {
            return 0;
        }
        return clamp(radiusAtHit + remaining * spread, radiusAtHit, maxRadius);
    }

    /** Fraction of the plume length where shock cells exist (the supersonic core); the tail beyond is diamond-free. */
    public static final double DIAMOND_ZONE_END = 0.65;
    /** Fraction of the plume length where shock-diamond alpha starts fading toward zero at {@link #DIAMOND_ZONE_END}. */
    private static final double DIAMOND_FADE_START = 0.15;

    /**
     * Lays out shock cells from the nozzle through the supersonic core ({@code 0..DIAMOND_ZONE_END} of length):
     * each is a dark part then a bright diamond. Cell {@code i} starts at {@code s} (0 for the first) and is
     * {@code 2 * D(s) * 1.08^i} long, where D is the unpinched local diameter. The dark part fills the first half
     * and the diamond the second, so the diamond centre is at 3/4 of the cell with a half-length of 1/4 of it.
     * The diamond's widest radius is 3/4 of the local radius at its centre, and its alpha decays downstream with
     * {@code 0.85^i * (1 - smoothstep(0.15, DIAMOND_ZONE_END, centreT))} so diamonds dissolve smoothly before the
     * turbulent tail. A cell is placed only if it ends within {@code min(cut, length * DIAMOND_ZONE_END)}.
     * Writes centre and half-length as fractions of {@code length}, plus radius and alpha, and returns the count.
     */
    public static int diamondCells(double length, double baseRadius, double cut, int maxDiamonds,
                                   double[] outCenterT, double[] outHalfLengthT, double[] outRadius, double[] outAlpha) {
        return diamondCells(length, baseRadius, cut, maxDiamonds, DIAMOND_ZONE_END,
                outCenterT, outHalfLengthT, outRadius, outAlpha);
    }

    /** Overload with a custom shock-diamond zone fraction {@code zoneEnd} (e.g. {@code 0.375} for Solid). */
    public static int diamondCells(double length, double baseRadius, double cut, int maxDiamonds, double zoneEnd,
                                   double[] outCenterT, double[] outHalfLengthT, double[] outRadius, double[] outAlpha) {
        return diamondCells(length, baseRadius, cut, maxDiamonds, zoneEnd, 1.0,
                outCenterT, outHalfLengthT, outRadius, outAlpha);
    }

    /**
     * Overload with custom {@code zoneEnd} and {@code spacingMul} ({@code >= 1}; wider spacing on clustered engines
     * makes shock diamonds less frequent before shear-layer turbulence breaks them up).
     */
    public static int diamondCells(double length, double baseRadius, double cut, int maxDiamonds, double zoneEnd,
                                   double spacingMul,
                                   double[] outCenterT, double[] outHalfLengthT, double[] outRadius, double[] outAlpha) {
        int limit = Math.min(maxDiamonds, Math.min(Math.min(outCenterT.length, outHalfLengthT.length),
                Math.min(outRadius.length, outAlpha.length)));
        double clampedZone = clamp(zoneEnd, 0, 1);
        double spacing = spacingMul > 1.0 ? spacingMul : 1.0;
        double end = Math.min(cut, length * clampedZone);
        double fadeStart = Math.min(DIAMOND_FADE_START, clampedZone * 0.4);
        double s = 0;
        int count = 0;
        while (count < limit) {
            double cell = 2 * 2 * baseRadius * spacing * diamondProfile(s / length) * Math.pow(1.08, count);
            if (!(s + cell <= end)) {
                break;
            }
            double centre = s + 0.75 * cell;
            double centreT = centre / length;
            double zoneFade = 1.0 - smoothstep(fadeStart, clampedZone, centreT);
            outCenterT[count] = centreT;
            outHalfLengthT[count] = cell / 4 / length;
            outRadius[count] = 0.75 * baseRadius * diamondProfile(centreT);
            outAlpha[count] = Math.pow(0.85, count) * zoneFade;
            s += cell;
            count++;
        }
        return count;
    }

    /**
     * Cluster/multiblock turbulence factor in [0, 1]: 0 for a single 1x1 engine (untouched baseline), slight shift
     * for single multiblocks (2x2 ~0.21, 3x3 ~0.41), rising logarithmically to 1.0 for large clusters (~20 engines).
     */
    public static double clusterTurbulenceFactor(int memberCount, double engineEquivalent) {
        if (memberCount <= 1 && !(engineEquivalent > 1.0)) {
            return 0.0;
        }
        double eq = Math.max(1.0, Double.isFinite(engineEquivalent) ? engineEquivalent : 1.0);
        double eff = memberCount > 1
                ? Math.max(memberCount, eq)
                : 1.0 + 0.30 * (eq - 1.0);
        return clamp(Math.log(eff) / Math.log(20.0), 0.0, 1.0);
    }

    /** Half-angle of a cone with the given base radius and length, in degrees. */
    public static double coneHalfAngleDeg(double maxRadius, double length) {
        return Math.toDegrees(Math.atan2(maxRadius, Math.max(length, 1e-6)));
    }

    /** Sideways speed (blocks/s) where the plume starts to bend. */
    public static final double BEND_SPEED_MIN = 8;
    /** Sideways speed (blocks/s) at which the bend reaches full strength. */
    public static final double BEND_SPEED_MAX = 45;
    /** Fraction of the plume length where the bend begins (leaving the remaining 3/4 = 6/8 of the plume to curve). */
    public static final double BEND_TAIL_START = 0.25;

    /**
     * Bend strength in [0,1] for a sideways speed: smoothstep over [{@link #BEND_SPEED_MIN},
     * {@link #BEND_SPEED_MAX}], divided by {@code engineEquivalent^0.75} (floored at 1) so larger/merged clusters
     * resist sideways bending significantly more than single engines. NaN gives 0.
     */
    public static double bendStrength(double perpSpeed, double engineEquivalent) {
        if (Double.isNaN(perpSpeed) || Double.isNaN(engineEquivalent)) {
            return 0;
        }
        return smoothstep(BEND_SPEED_MIN, BEND_SPEED_MAX, perpSpeed) / Math.pow(Math.max(1, engineEquivalent), 0.75);
    }

    /**
     * Share of the tip offset applied at fraction {@code t} of the length: 0 up to {@code startT}, then {@code u^2}
     * with {@code u = (t - startT) / (1 - startT)}, reaching 1 at t = 1. Zero slope at {@code startT}.
     */
    public static double bendWeight(double t, double startT) {
        if (!(t > startT)) {
            return 0;
        }
        double u = Math.min(1, (t - startT) / (1 - startT));
        return u * u;
    }

    /**
     * Whether a plume is drawn as hit: the collision found a hit and the cut is clearly short of the drawn length.
     * The mesh and the bend easing share this so the tail only straightens when a splash is actually drawn.
     */
    public static boolean isDrawnHit(boolean hit, double cut, double length, double margin) {
        return hit && cut < length - margin;
    }

    /**
     * Lateral offset at t = 1 for the offset curve {@code tipOffset * bendWeight(t, startT)}, chosen so the tail's
     * tangent at the tip makes {@code angleRad} with the axis: {@code length * (1 - startT) * tan(angle) / 2}.
     */
    public static double bendTipOffset(double length, double startT, double angleRad) {
        return length * (1 - startT) * Math.tan(angleRad) / 2;
    }

    /** Reference bend tip angle (60 deg) at which atmospheric bend bloom and tip turbulence reach full strength. */
    public static final double BEND_EFFECT_REF_ANGLE_RAD = Math.toRadians(60.0);
    /** Maximum outward cone expansion half-angle (degrees) past the bend point at full atmospheric bend (10 deg full cone). */
    public static final double BEND_EXPANSION_MAX_HALF_ANGLE_DEG = 5.0;
    /** Extra turbulence multiplier added at the tip at full atmospheric bend (1x -> 2x). */
    public static final double BEND_TURBULENCE_MAX_BOOST = 1.0;

    /**
     * Atmospheric bend effect intensity in [0, 1] for a given bend tip angle and altitude expansion factor:
     * ramps linearly with bend angle up to {@link #BEND_EFFECT_REF_ANGLE_RAD} and tapers smoothly to 0 in thin
     * atmosphere / vacuum ({@code 1 - expansionFactor}) as aerodynamic drag drops away.
     */
    public static double bendAeroFactor(double bendAngleRad, double expansionFactor) {
        if (Double.isNaN(bendAngleRad) || !(bendAngleRad > 0)) {
            return 0;
        }
        double angleFactor = clamp(bendAngleRad / BEND_EFFECT_REF_ANGLE_RAD, 0, 1);
        double atmFactor = 1.0 - (Double.isNaN(expansionFactor) ? 0 : clamp(expansionFactor, 0, 1));
        return angleFactor * atmFactor;
    }

    /** Tangent of the aerodynamic bend cone expansion half-angle (0..{@link #BEND_EXPANSION_MAX_HALF_ANGLE_DEG} deg). */
    public static double bendExpansionTan(double aeroFactor) {
        double f = Double.isNaN(aeroFactor) ? 0 : clamp(aeroFactor, 0, 1);
        double deg = BEND_EXPANSION_MAX_HALF_ANGLE_DEG * f;
        return deg > 0 ? Math.tan(Math.toRadians(deg)) : 0;
    }

    /** Maximum outward expansion half-angle (degrees) at or above max expansion altitude (vacuum). */
    public static final double EXPANSION_MAX_ANGLE_DEG = 45.0;

    /**
     * Normalized altitude expansion factor in [0, 1], linear from {@code minY} (0) to {@code maxY} (1).
     * Returns 0 for NaN or degenerate bounds ({@code maxY <= minY}).
     */
    public static double expansionFactor(double y, double minY, double maxY) {
        if (Double.isNaN(y) || Double.isNaN(minY) || Double.isNaN(maxY) || !(maxY > minY)) {
            return 0;
        }
        return clamp((y - minY) / (maxY - minY), 0, 1);
    }

    /** Tangent of the outward expansion half-angle (0..{@link #EXPANSION_MAX_ANGLE_DEG} degrees) for {@code factor}. */
    public static double expansionTan(double factor) {
        return expansionTan(factor, 0.0);
    }

    /**
     * Tangent of the outward expansion half-angle starting at {@code baseDeg} (e.g. 30 deg for compressed-gas RCS at
     * 1 bar) and increasing linearly with {@code factor} up to {@link #EXPANSION_MAX_ANGLE_DEG} (45 deg in vacuum).
     */
    public static double expansionTan(double factor, double baseDeg) {
        double f = Double.isNaN(factor) ? 0 : clamp(factor, 0, 1);
        double base = Double.isNaN(baseDeg) ? 0 : clamp(baseDeg, 0, EXPANSION_MAX_ANGLE_DEG);
        double deg = base + (EXPANSION_MAX_ANGLE_DEG - base) * f;
        return deg > 0 ? Math.tan(Math.toRadians(deg)) : 0;
    }

    /**
     * Slightly bell-shaped expansion profile along fraction {@code t} in [0, 1]: flares noticeably right from
     * the nozzle ({@code slope 1.25}) and eases gently to 1 at the tip.
     */
    public static double expansionBell(double t) {
        double tc = clamp(t, 0, 1);
        return tc * (1.0 + 0.25 * (1.0 - tc));
    }

    /** Shock-diamond visibility multiplier as the plume expands with altitude: 1 at sea level, fading smoothly to 0. */
    public static double expansionDiamondFade(double factor) {
        double f = Double.isNaN(factor) ? 0 : clamp(factor, 0, 1);
        return 1.0 - smoothstep(0.0, 0.7, f);
    }

    /** Where the bend starts: {@link #BEND_TAIL_START} (first quarter straight, remaining 3/4 curves). */
    public static double bendStartT(double lastDiamondEndT) {
        return BEND_TAIL_START;
    }

    /** Largest float below 1: the top of a {@code [0, 1)} hash. */
    private static final double BELOW_ONE = 0x1.fffffep-1f;

    /**
     * Blends two hashes in [0, 1) from consecutive frames, keeping their spread: {@code s} is the smoothstep of
     * {@code frac} (clamped to [0, 1]), and the result is
     * {@code 0.5 + ((h0 - 0.5)(1 - s) + (h1 - 0.5)s) / sqrt((1 - s)^2 + s^2)} clamped to [0, 1). A plain lerp would
     * shrink the spread by up to 1/sqrt(2) mid-frame; the divisor keeps the variance of independent hashes constant.
     * frac 0 gives exactly h0 and frac 1 exactly h1.
     */
    public static float smoothNoise(float h0, float h1, float frac) {
        // The reference form; the weights-taking overload below must stay bit-identical to it.
        double f = clamp(frac, 0, 1);
        double s = f * f * (3 - 2 * f);
        double w0 = 1 - s;
        double v = 0.5 + ((h0 - 0.5) * w0 + (h1 - 0.5) * s) / Math.sqrt(w0 * w0 + s * s);
        // BELOW_ONE is a float, so the clamped value never rounds up to 1 in the cast.
        return (float) clamp(v, 0, BELOW_ONE);
    }

    /** The weight {@code s} of the later hash in {@link #smoothNoise(float, float, float)}: smoothstep of frac. */
    public static double smoothNoiseWeight(float frac) {
        double f = clamp(frac, 0, 1);
        return f * f * (3 - 2 * f);
    }

    /** The divisor {@code sqrt(w0^2 + s^2)} of {@link #smoothNoise(float, float, float)}, with {@code w0 = 1 - s}. */
    public static double smoothNoiseNorm(double w0, double s) {
        return Math.sqrt(w0 * w0 + s * s);
    }

    /**
     * {@link #smoothNoise(float, float, float)} with its weights precomputed once per frac ({@code s} from
     * {@link #smoothNoiseWeight}, {@code w0 = 1 - s}, {@code norm} from {@link #smoothNoiseNorm}). Bit-identical.
     */
    public static float smoothNoise(float h0, float h1, double w0, double s, double norm) {
        double v = 0.5 + ((h0 - 0.5) * w0 + (h1 - 0.5) * s) / norm;
        // BELOW_ONE is a float, so the clamped value never rounds up to 1 in the cast.
        return (float) clamp(v, 0, BELOW_ONE);
    }

    private static double smoothstep(double a, double b, double x) {
        double t = clamp((x - a) / (b - a), 0, 1);
        return t * t * (3 - 2 * t);
    }

    private static double log2(double x) {
        return Math.log(x) / Math.log(2);
    }

    private static double clamp(double v, double lo, double hi) {
        return Math.max(lo, Math.min(hi, v));
    }
}
