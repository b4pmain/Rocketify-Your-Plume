package dev.rocketify.plume.client.collision;

import dev.ryanhcode.sable.companion.math.Pose3dc;
import org.joml.Vector3d;

/**
 * Pure maths for casting plume rays against other Sable sublevels, whose blocks sit in the main level at plot
 * coordinates: the world box a cast sweeps, moving a ray into a sublevel's plot space and its hit back out, and
 * which candidates to cast against. Client thread only (the transform scratch vector is shared).
 */
public final class SublevelRays {
    private static final Vector3d SCRATCH = new Vector3d();

    private SublevelRays() {
    }

    /**
     * World AABB of a cylinder segment from {@code o} along unit {@code d} for {@code length}, with the given
     * radius: both endpoints inflated by the radius on every axis, written as min x, y, z then max x, y, z.
     */
    public static void rayBox(double ox, double oy, double oz, double dx, double dy, double dz, double length,
                              double radius, double[] out6) {
        double ex = ox + dx * length;
        double ey = oy + dy * length;
        double ez = oz + dz * length;
        out6[0] = Math.min(ox, ex) - radius;
        out6[1] = Math.min(oy, ey) - radius;
        out6[2] = Math.min(oz, ez) - radius;
        out6[3] = Math.max(ox, ex) + radius;
        out6[4] = Math.max(oy, ey) + radius;
        out6[5] = Math.max(oz, ez) + radius;
    }

    /**
     * Brings a world ray into the plot space of the sublevel at {@code pose}: the origin as a position, the direction
     * through the inverse linear part. The direction is not renormalized, so {@code origin + direction * length}
     * is the plot-space image of the world end point even under a pose scale. Writes origin then direction.
     */
    public static void toLocal(Pose3dc pose, double ox, double oy, double oz, double dx, double dy, double dz,
                               double[] out6) {
        pose.transformPositionInverse(SCRATCH.set(ox, oy, oz));
        out6[0] = SCRATCH.x;
        out6[1] = SCRATCH.y;
        out6[2] = SCRATCH.z;
        pose.transformNormalInverse(SCRATCH.set(dx, dy, dz));
        out6[3] = SCRATCH.x;
        out6[4] = SCRATCH.y;
        out6[5] = SCRATCH.z;
    }

    /**
     * Brings a plot-space hit out to world space: the point as a position, the normal rotated (and renormalized,
     * since the pose scale applies). Writes point then unit normal.
     */
    public static void toWorld(Pose3dc pose, double px, double py, double pz, double nx, double ny, double nz,
                               double[] out6) {
        pose.transformPosition(SCRATCH.set(px, py, pz));
        out6[0] = SCRATCH.x;
        out6[1] = SCRATCH.y;
        out6[2] = SCRATCH.z;
        pose.transformNormal(SCRATCH.set(nx, ny, nz));
        double length = SCRATCH.length();
        double inv = length > 1e-9 ? 1 / length : 0;
        out6[3] = SCRATCH.x * inv;
        out6[4] = SCRATCH.y * inv;
        out6[5] = SCRATCH.z * inv;
    }

    /** Whether a sublevel is cast against: not removed, and not carrying any member of the cluster. */
    public static boolean accept(boolean removed, boolean ownsMember) {
        return !removed && !ownsMember;
    }

    /**
     * Most candidate sublevels one cast may take. A cast reserves {@code raysPerTarget} rays for the world plus as
     * many per candidate, all at once, so the total must fit in one tick's budget or it could never be granted.
     */
    public static int maxCandidates(int raysPerTick, int raysPerTarget) {
        return Math.max(0, raysPerTick / raysPerTarget - 1);
    }
}
