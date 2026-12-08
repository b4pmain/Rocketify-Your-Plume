package dev.rocketify.plume.newton.plume;

/**
 * Pure rule for the push cone's length and half-angle. Shared by the server sampler and the
 * client debug renderer so both always agree.
 */
public final class ConeParams {
    public static final double MAX_CONE_HALF_ANGLE_DEG = 45.0;

    private ConeParams() {}

    public static double halfAngleDeg(double maxRadius, double length) {
        return Math.toDegrees(Math.atan2(maxRadius, Math.max(length, 1e-6)));
    }

    /** {@link #halfAngleDeg} clamped to [0, 45] degrees; NaN gives 0. */
    public static double coneHalfAngleDeg(double maxRadius, double length) {
        double a = halfAngleDeg(maxRadius, length);
        if (!(a > 0.0)) return 0.0;
        return Math.min(MAX_CONE_HALF_ANGLE_DEG, a);
    }

    /**
     * Resolves the cone into {@code out[0] = length (blocks)}, {@code out[1] = half-angle (degrees)}.
     * The Rocketify plume values are used only when {@code scale && plumeOverrideActive && plumeLength > 0};
     * the derived half-angle is clamped to [0, 45]. Allocation-free.
     */
    public static void resolve(double configLength, double configHalfAngle, boolean scale,
                               boolean plumeOverrideActive, double plumeLength, double plumeMaxRadius,
                               double[] out) {
        if (scale && plumeOverrideActive && plumeLength > 0) {
            out[0] = plumeLength;
            out[1] = coneHalfAngleDeg(plumeMaxRadius, plumeLength);
        } else {
            out[0] = configLength;
            out[1] = configHalfAngle;
        }
    }

    /** Allocating convenience form of {@link #resolve(double, double, boolean, boolean, double, double, double[])}. */
    public static double[] resolve(double configLength, double configHalfAngle, boolean scale,
                                   boolean plumeOverrideActive, double plumeLength, double plumeMaxRadius) {
        double[] out = new double[2];
        resolve(configLength, configHalfAngle, scale, plumeOverrideActive, plumeLength, plumeMaxRadius, out);
        return out;
    }
}
