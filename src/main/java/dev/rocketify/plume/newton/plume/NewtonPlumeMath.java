package dev.rocketify.plume.newton.plume;

/** MC-free math helpers for NewtonThree plume push. Static scratch state is for the server thread only. */
public final class NewtonPlumeMath {
    /** Exit t of the last {@link #raySlab} hit; may exceed tMax (not clamped). Undefined after a miss. */
    public static double lastExit;

    private NewtonPlumeMath() {}

    /** clamp(1 - d/length, 0, 1)^k */
    public static double falloff(double d, double length, double k) {
        double f = 1.0 - d / length;
        if (f <= 0.0) return 0.0;
        if (f > 1.0) f = 1.0;
        return Math.pow(f, k);
    }

    /**
     * Ray vs AABB slab test. Direction need not be normalized and may have zero components.
     * Returns entry t clamped to >= 0 (origin inside box gives 0.0), or -1 if the ray misses
     * within [0, tMax]. On a hit, {@link #lastExit} is set to the unclamped exit t.
     */
    public static double raySlab(double ox, double oy, double oz, double dx, double dy, double dz,
                                 double minX, double minY, double minZ,
                                 double maxX, double maxY, double maxZ, double tMax) {
        double tNear = 0.0;
        double tFar = Double.POSITIVE_INFINITY;

        if (dx == 0.0) {
            if (ox < minX || ox > maxX) return -1;
        } else {
            double inv = 1.0 / dx;
            double t1 = (minX - ox) * inv, t2 = (maxX - ox) * inv;
            if (t1 > t2) { double s = t1; t1 = t2; t2 = s; }
            if (t1 > tNear) tNear = t1;
            if (t2 < tFar) tFar = t2;
            if (tNear > tFar) return -1;
        }
        if (dy == 0.0) {
            if (oy < minY || oy > maxY) return -1;
        } else {
            double inv = 1.0 / dy;
            double t1 = (minY - oy) * inv, t2 = (maxY - oy) * inv;
            if (t1 > t2) { double s = t1; t1 = t2; t2 = s; }
            if (t1 > tNear) tNear = t1;
            if (t2 < tFar) tFar = t2;
            if (tNear > tFar) return -1;
        }
        if (dz == 0.0) {
            if (oz < minZ || oz > maxZ) return -1;
        } else {
            double inv = 1.0 / dz;
            double t1 = (minZ - oz) * inv, t2 = (maxZ - oz) * inv;
            if (t1 > t2) { double s = t1; t1 = t2; t2 = s; }
            if (t1 > tNear) tNear = t1;
            if (t2 < tFar) tFar = t2;
            if (tNear > tFar) return -1;
        }
        if (tNear > tMax || tFar < 0.0) return -1;
        lastExit = tFar;
        return tNear;
    }

    /** Fills out6 = {ux,uy,uz,vx,vy,vz}, unit vectors orthogonal to each other and to the (normalized) axis. */
    public static void basis(double ax, double ay, double az, double[] out6) {
        double axa = Math.abs(ax), aya = Math.abs(ay), aza = Math.abs(az);
        double hx, hy, hz;
        if (axa <= aya && axa <= aza) { hx = 1; hy = 0; hz = 0; }
        else if (aya <= aza) { hx = 0; hy = 1; hz = 0; }
        else { hx = 0; hy = 0; hz = 1; }
        double ux = ay * hz - az * hy, uy = az * hx - ax * hz, uz = ax * hy - ay * hx;
        double ul = Math.sqrt(ux * ux + uy * uy + uz * uz);
        ux /= ul; uy /= ul; uz /= ul;
        out6[0] = ux; out6[1] = uy; out6[2] = uz;
        out6[3] = ay * uz - az * uy;
        out6[4] = az * ux - ax * uz;
        out6[5] = ax * uy - ay * ux;
    }
}
