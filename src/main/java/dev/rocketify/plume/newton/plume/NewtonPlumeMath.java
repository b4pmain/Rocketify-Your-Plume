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

    /** Outer radius of the collision splash disk/cylinder at a hit, matching the visual splash spread rule. */
    public static double splashRadius(double hitRadius, double remainingLength, double spread, double maxRadius) {
        if (!(maxRadius > 0.0)) return 0.0;
        double r = hitRadius + Math.max(0.0, remainingLength) * Math.max(0.0, spread);
        return Math.max(hitRadius, Math.min(maxRadius, r));
    }

    /** Height (thickness off the impact surface) of the collision splash cylinder. */
    public static double splashDiskHeight(double hitRadius) {
        return Math.max(1.5, Math.min(6.0, hitRadius * 1.5));
    }

    /**
     * Combined falloff for a radial collision-disk hit: remaining jet energy at impact times radial decay across
     * the disk, using the same exponent {@code k} as the direct cone.
     */
    public static double splashFalloff(double hitDist, double radialDist, double length, double splashRadius, double k) {
        if (!(length > 0.0) || !(splashRadius > 0.0)) return 0.0;
        return falloff(hitDist, length, k) * falloff(radialDist, splashRadius, k);
    }

    /**
     * Unit radial push direction in the impact plane {@code (u, v)} plus slight upward billow lift along
     * {@code (nx, ny, nz)}, written into {@code out3}. Allocation-free.
     */
    public static void splashRadialDirection(double ux, double uy, double uz,
                                             double vx, double vy, double vz,
                                             double nx, double ny, double nz,
                                             double angleRad, double billowLift, double[] out3) {
        double c = Math.cos(angleRad);
        double s = Math.sin(angleRad);
        double dx = ux * c + vx * s + nx * billowLift;
        double dy = uy * c + vy * s + ny * billowLift;
        double dz = uz * c + vz * s + nz * billowLift;
        double len = Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (len > 1e-9) {
            dx /= len;
            dy /= len;
            dz /= len;
        }
        out3[0] = dx;
        out3[1] = dy;
        out3[2] = dz;
    }
}
