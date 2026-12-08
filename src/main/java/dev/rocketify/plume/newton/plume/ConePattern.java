package dev.rocketify.plume.newton.plume;

/** Vogel-spiral ray offsets in the tangent plane of a cone axis. MC-free; server thread only. */
public final class ConePattern {
    private static final double GOLDEN_ANGLE = 2.39996323;
    private static ConePattern cached;

    private final int rays;
    private final double halfAngleDeg;
    private final double[] offX;
    private final double[] offY;

    private ConePattern(int rays, double halfAngleDeg) {
        this.rays = rays;
        this.halfAngleDeg = halfAngleDeg;
        this.offX = new double[rays];
        this.offY = new double[rays];
        double tan = Math.tan(Math.toRadians(halfAngleDeg));
        for (int i = 0; i < rays; i++) {
            double r = i == 0 ? 0.0 : tan * Math.sqrt((i - 0.5) / (rays - 1));
            double phi = i * GOLDEN_ANGLE;
            offX[i] = r * Math.cos(phi);
            offY[i] = r * Math.sin(phi);
        }
    }

    /** Cached: rebuilt only when the arguments change. */
    public static ConePattern get(int rays, double halfAngleDeg) {
        ConePattern c = cached;
        if (c == null || c.rays != rays || Double.compare(c.halfAngleDeg, halfAngleDeg) != 0) {
            c = new ConePattern(rays, halfAngleDeg);
            cached = c;
        }
        return c;
    }

    public int size() {
        return rays;
    }

    public double offX(int i) {
        return offX[i];
    }

    public double offY(int i) {
        return offY[i];
    }
}
