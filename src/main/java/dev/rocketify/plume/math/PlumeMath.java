package dev.rocketify.plume.math;

/** Pure maths for plume geometry. No Minecraft imports. */
public final class PlumeMath {
    private static final double LEVEL_ONE = 1.0 / 15;
    private static final double MIN_LENGTH = 1;
    private static final double MAX_LENGTH = 200;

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
        min = clamp(min, MIN_LENGTH, MAX_LENGTH);
        max = clamp(max, MIN_LENGTH, MAX_LENGTH);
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

    /** Length multiplier for a cluster: {@code 1 + gain * log2(max(1, N))}. */
    public static double clusterLengthFactor(double engineEquivalent, double gain) {
        return 1 + gain * log2(Math.max(1, engineEquivalent));
    }

    /** Radius multiplier along a diamond: 1 at t=0, 2 at t=1/3, 1 at t=1. */
    public static double diamondProfile(double t) {
        t = clamp(t, 0, 1);
        return t <= 1.0 / 3 ? 1 + smoothstep(0, 1.0 / 3, t) : 2 - smoothstep(1.0 / 3, 1, t);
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
     * Places diamonds along a plume. Writes centre positions (t) and scales into the output
     * arrays and returns how many were placed.
     */
    public static int diamonds(double length, double baseRadius, int maxDiamonds, double[] outT, double[] outScale) {
        int limit = Math.min(maxDiamonds, Math.min(outT.length, outScale.length));
        int count = 0;
        double t = 0.12;
        while (t <= 0.92 && count < limit) {
            outT[count] = t;
            outScale[count] = Math.pow(0.88, count);
            t += 0.9 * (2 * baseRadius * diamondProfile(t)) * Math.pow(1.08, count) / length;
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
