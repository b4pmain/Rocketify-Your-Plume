package dev.rocketify.plume.client.collision;

import dev.ryanhcode.sable.companion.math.Pose3dc;
import java.util.List;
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
     * Most candidate sublevels one cast gathers before ordering: as many as one tick's whole budget could pay for
     * after the world rays. The cast then keeps only {@link #affordableCandidates} of them.
     */
    public static int maxCandidates(int raysPerTick, int raysPerTarget) {
        return Math.max(0, raysPerTick / raysPerTarget - 1);
    }

    /**
     * How many of the {@code found} candidates a cast takes once its world rays are paid: as many as half the
     * remaining budget pays for at {@code raysPerTarget} each, so one cast never drains the tick for the others.
     */
    public static int affordableCandidates(int remainingAfterWorld, int raysPerTarget, int found) {
        return Math.max(0, Math.min(found, (remainingAfterWorld / 2) / raysPerTarget));
    }

    /**
     * Whether a cast keeps the previous result instead of its own: it dropped candidates for lack of budget, the
     * sublevel hit last time was among those dropped, and the cast found nothing nearer than the previous cut (it
     * missed, or hit something farther, such as the terrain behind that sublevel). Such a cast says nothing about
     * that sublevel, so taking it would make the cut flicker. Distances are along the plume, like the cut.
     */
    public static boolean keepPrevious(boolean castHit, double castHitDistance, double previousCutDistance,
                                       boolean partial, boolean previousTargetSkipped) {
        return partial && previousTargetSkipped && (!castHit || castHitDistance > previousCutDistance);
    }

    /**
     * Sorts the first {@code n} items ascending by {@code keys} (one per item, moved along with it), in place and
     * stable: an insertion sort, which allocates nothing and suits the few candidates a cast has.
     */
    public static <T> void sortByKey(List<T> items, double[] keys, int n) {
        for (int i = 1; i < n; i++) {
            T item = items.get(i);
            double key = keys[i];
            int j = i - 1;
            while (j >= 0 && keys[j] > key) {
                items.set(j + 1, items.get(j));
                keys[j + 1] = keys[j];
                j--;
            }
            items.set(j + 1, item);
            keys[j + 1] = key;
        }
    }
}
