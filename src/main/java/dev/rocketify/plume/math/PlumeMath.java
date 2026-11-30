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
        if (clusterMax < baseMax || n <= n1) {
            return baseMax;
        }
        double span = log2(nFull / n1);
        if (span <= 0) {
            return clusterMax;
        }
        double t = clamp(log2(n / n1) / span, 0, 1);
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

    /**
     * Lays out shock cells from the nozzle: each is a dark part then a bright diamond. Cell {@code i} starts at
     * {@code s} (0 for the first) and is {@code 2 * D(s) * 1.08^i} long, where D is the unpinched local diameter.
     * The dark part fills the first half and the diamond the second, so the diamond centre is at 3/4 of the cell
     * with a half-length of 1/4 of it. The diamond's widest radius is 3/4 of the local radius at its centre, and
     * its alpha is {@code 0.92^i}. A cell is placed only if it ends within {@code min(cut, length)}.
     * Writes centre and half-length as fractions of {@code length}, plus radius and alpha, and returns the count.
     */
    public static int diamondCells(double length, double baseRadius, double cut, int maxDiamonds,
                                   double[] outCenterT, double[] outHalfLengthT, double[] outRadius, double[] outAlpha) {
        int limit = Math.min(maxDiamonds, Math.min(Math.min(outCenterT.length, outHalfLengthT.length),
                Math.min(outRadius.length, outAlpha.length)));
        double end = Math.min(cut, length);
        double s = 0;
        int count = 0;
        while (count < limit) {
            double cell = 2 * 2 * baseRadius * diamondProfile(s / length) * Math.pow(1.08, count);
            if (!(s + cell <= end)) {
                break;
            }
            double centre = s + 0.75 * cell;
            outCenterT[count] = centre / length;
            outHalfLengthT[count] = cell / 4 / length;
            outRadius[count] = 0.75 * baseRadius * diamondProfile(centre / length);
            outAlpha[count] = Math.pow(0.92, count);
            s += cell;
            count++;
        }
        return count;
    }

    /** Half-angle of a cone with the given base radius and length, in degrees. */
    public static double coneHalfAngleDeg(double maxRadius, double length) {
        return Math.toDegrees(Math.atan2(maxRadius, Math.max(length, 1e-6)));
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
