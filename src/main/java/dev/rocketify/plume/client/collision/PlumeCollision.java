package dev.rocketify.plume.client.collision;

import com.mojang.logging.LogUtils;
import dev.propulsionteam.propulsionsimulated.content.thruster.AbstractThrusterBlockEntity;
import dev.rocketify.plume.client.cluster.PlumeCluster;
import dev.rocketify.plume.client.cluster.ThrusterPlumeSource;
import dev.rocketify.plume.client.render.PlumeFrame;
import dev.rocketify.plume.client.render.RocketifyPlumeRenderer;
import dev.rocketify.plume.config.ClientConfig;
import dev.ryanhcode.sable.Sable;
import dev.ryanhcode.sable.companion.math.BoundingBox3d;
import dev.ryanhcode.sable.companion.math.BoundingBox3dc;
import dev.ryanhcode.sable.companion.math.Pose3dc;
import dev.ryanhcode.sable.sublevel.SubLevel;
import java.util.ArrayList;
import java.util.Arrays;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import org.jetbrains.annotations.Nullable;
import org.joml.Quaternionf;
import org.joml.Vector3d;
import org.joml.Vector3f;
import org.slf4j.Logger;

/**
 * Finds where each cluster's plume meets a block: a centre ray and four rim rays, cast a few times per second
 * per cluster, staggered across ticks and capped by the global {@link RayBudget}. Runs as the cluster
 * registry's per-tick hook, on the client thread. Results go into the cluster's collision fields, which the
 * renderer eases and draws.
 *
 * <p>Rays start at the cluster's world-space centroid and run along its world-space axis, so a cluster spanning
 * several sublevels casts once for all of them. Each ray is cast against the main level, and again against every
 * other sublevel near the plume in that sublevel's plot space (its blocks live in the main level at plot
 * coordinates, so a world-space clip passes through it). Sublevels carrying a member of the cluster are skipped.
 * The closest hit over all rays and targets wins; its world normal is brought into the leader's frame and then
 * into plume-local space, matching how the renderer orients the plume.
 *
 * <p>A cast pays its world rays first and stays pending when it cannot. It then takes only as many candidates as
 * half the remaining budget pays for: the sublevel it hit last time first, then the nearest along the axis. A short
 * cast that misses after skipping that sublevel keeps the previous result and stays pending, so a starved tick does
 * not make the cut flicker.
 *
 * <p>Scratch vectors, arrays and the candidate list are static and reused; each clip still allocates its
 * {@link ClipContext} and {@link Vec3}s, the candidate query allocates Sable's iterator, and a hit allocates its
 * normal. Casts happen only a few times per second per cluster, so this stays small.
 */
public final class PlumeCollision {
    /** Centre ray plus four rim rays. */
    static final int RAYS = 5;
    /** Rays start this far out along the axis so they clear the nozzle face. */
    private static final double ORIGIN_OFFSET = 0.05;
    /** Rim rays are offset from the centre by this multiple of the cluster's base radius. */
    private static final double RIM_SCALE = 1.6;

    private static final Vector3d AXIS_LOCAL = new Vector3d();
    private static final Vector3f PLUME_NORMAL = new Vector3f();
    private static final Quaternionf ROTATION = new Quaternionf();
    /** Rim offsets as multiples of the two perpendiculars (u, v); index 0 is the centre ray. */
    private static final double[] RIM_U = {0, 1, -1, 0, 0};
    private static final double[] RIM_V = {0, 0, 0, 1, -1};

    /** Other sublevels the current cast runs against; filled per cast and cleared after it. */
    private static final ArrayList<SubLevel> CANDIDATES = new ArrayList<>();
    private static final BoundingBox3d CAST_BOX = new BoundingBox3d();
    private static final double[] BOX = new double[6];
    /** A ray in plot space (origin, direction), then a hit back in world space (point, unit normal). */
    private static final double[] LOCAL_RAY = new double[6];
    private static final double[] WORLD_HIT = new double[6];
    /** Sublevels carrying a member of the cluster being gathered for; null-filled after each cast. */
    private static Object[] ownSubLevels = new Object[4];
    /** Per ray and target (the main level, then each candidate): hit distance (negative: none) and normal. */
    private static double[] distances = new double[RAYS];
    private static double[] normals = new double[3 * RAYS];
    /** Per candidate: its sort key while {@link #CANDIDATES} is ordered. Grown, never shrunk. */
    private static double[] candidateKeys = new double[16];

    /** {@code -Drocketify.debugCollision=true}: log the {@link CollisionStats} once a second. Read once. */
    private static final boolean DEBUG = Boolean.getBoolean("rocketify.debugCollision");
    private static final CollisionStats STATS = new CollisionStats();
    private static final Logger LOGGER = LogUtils.getLogger();

    private PlumeCollision() {
    }

    /** Registry hook: refreshes the cluster's collision result when its cast is due and the budget allows. */
    public static void update(PlumeCluster c, long gameTime) {
        if (!DEBUG) {
            refresh(c, gameTime);
            return;
        }
        if (STATS.beginTick(gameTime)) {
            LOGGER.info("Rocketify Plume collision, last {} ticks: {} casts, {} refused, candidates per cast mean {}"
                            + " max {}, {} clusters pending", CollisionStats.WINDOW_TICKS, STATS.casts(),
                    STATS.refusals(), String.format("%.2f", STATS.meanCandidates()), STATS.maxCandidates(),
                    STATS.pendingClusters());
            STATS.startWindow(gameTime);
        }
        refresh(c, gameTime);
        if (c.rayPending) {
            STATS.pending();
        }
    }

    private static void refresh(PlumeCluster c, long gameTime) {
        // A new leader drops the old result and requests an immediate (budget-permitting) cast.
        c.syncCollisionLeader();
        int rate = ClientConfig.COLLISION_RAYS_PER_SECOND.get();
        if (rate <= 0) {
            c.hit = false;
            c.cutTarget = (float) RocketifyPlumeRenderer.lengthOf(c);
            c.hasResult = true;
            c.rayPending = false;
            return;
        }
        if (!RayBudget.shouldCast(c.rayPending, gameTime, c.lastRayTime, RayBudget.phase(c.leader.sortKey()),
                rate)) {
            return;
        }
        if (!(c.leader instanceof ThrusterPlumeSource source)) {
            c.rayPending = false;
            return;
        }
        AbstractThrusterBlockEntity be = source.blockEntity();
        Level level = be.getLevel();
        double length = RocketifyPlumeRenderer.lengthOf(c);
        double axisLength = Math.sqrt(c.ax * c.ax + c.ay * c.ay + c.az * c.az);
        if (level == null || !(length > 0) || !(axisLength > 1e-9) || !Double.isFinite(axisLength)) {
            // Nothing to cast yet; a cluster still without a result keeps its request for when the plume appears.
            c.rayPending = !c.hasResult;
            return;
        }
        try {
            int found = gatherCandidates(c, level, length);
            // The world rays come first; without them there is no cast, and the previous result stays.
            if (!RayBudget.INSTANCE.tryConsume(RAYS)) {
                c.rayPending = true;
                if (DEBUG) {
                    STATS.refused();
                }
                return;
            }
            int k = SublevelRays.affordableCandidates(RayBudget.INSTANCE.remaining(), RAYS, found);
            boolean previousSkipped = false;
            if (k < found) {
                // Keep the last-hit sublevel and the nearest others; cut from the end, which allocates nothing.
                orderCandidates(c, found);
                int previous = indexOf(CANDIDATES, c.lastHitTarget);
                // Only a previous hit has a cut worth keeping.
                previousSkipped = c.hit && previous >= k;
                while (CANDIDATES.size() > k) {
                    CANDIDATES.remove(CANDIDATES.size() - 1);
                }
            }
            // Always granted: k candidates cost at most half of what remains.
            RayBudget.INSTANCE.tryConsume(RAYS * k);
            if (DEBUG) {
                STATS.cast(k);
            }
            c.lastRayTime = gameTime;
            int best = castRays(c, level, length);
            // Rays start ORIGIN_OFFSET out from the centroid, so this is comparable with the cut.
            double hitDistance = best >= 0 ? distances[best] + ORIGIN_OFFSET : Double.POSITIVE_INFINITY;
            if (SublevelRays.keepPrevious(best >= 0, hitDistance, c.cutTarget, k < found, previousSkipped)) {
                // A short cast that skipped the ship hit last time found nothing nearer than its cut (a miss, or
                // the terrain behind it); that says nothing about the ship, so keep its cut and retry next tick.
                c.rayPending = true;
                return;
            }
            c.rayPending = false;
            applyResult(c, level, be.getBlockPos(), length, best);
        } finally {
            CANDIDATES.clear();
            Arrays.fill(ownSubLevels, null);
        }
    }

    /**
     * Fills {@link #CANDIDATES} with the sublevels whose bounds meet the box the rays sweep, skipping removed ones
     * and those carrying a member of the cluster, up to as many as one tick's budget can pay for; past that cap
     * only the sublevel hit last time is still looked for, so it is never lost to the cap. None when Sable's clip
     * flag is unavailable: a plot-space clip would then be projected back out by Sable.
     *
     * @return the candidate count
     */
    private static int gatherCandidates(PlumeCluster c, Level level, double length) {
        int cap = SublevelRays.maxCandidates(ClientConfig.MAX_RAYS_PER_TICK.get(), RAYS);
        if (cap == 0 || !SableClipFlags.available()) {
            return 0;
        }
        SublevelRays.rayBox(c.cx, c.cy, c.cz, c.ax, c.ay, c.az, length + ORIGIN_OFFSET, searchRadius(c.baseRadius),
                BOX);
        CAST_BOX.set(BOX[0], BOX[1], BOX[2], BOX[3], BOX[4], BOX[5]);
        int own = collectOwnSubLevels(c);
        Object previous = c.lastHitTarget;
        boolean previousAdded = false;
        for (SubLevel subLevel : Sable.HELPER.getAllIntersecting(level, CAST_BOX)) {
            if (!SublevelRays.accept(subLevel.isRemoved(), indexOf(ownSubLevels, own, subLevel) >= 0)) {
                continue;
            }
            boolean isPrevious = subLevel == previous;
            if (CANDIDATES.size() >= cap && !isPrevious) {
                if (previous == null || previousAdded) {
                    break;
                }
                continue;
            }
            CANDIDATES.add(subLevel);
            previousAdded |= isPrevious;
            if (CANDIDATES.size() > cap) {
                break;
            }
        }
        return CANDIDATES.size();
    }

    /**
     * Orders the first {@code n} candidates for the cut that follows: the sublevel hit last time first, then the
     * rest by how far along the axis their bounds' centre lies from the plume's centroid, nearest first.
     */
    private static void orderCandidates(PlumeCluster c, int n) {
        if (n > candidateKeys.length) {
            candidateKeys = new double[Math.max(n, candidateKeys.length * 2)];
        }
        for (int i = 0; i < n; i++) {
            SubLevel subLevel = CANDIDATES.get(i);
            if (subLevel == c.lastHitTarget) {
                candidateKeys[i] = Double.NEGATIVE_INFINITY;
                continue;
            }
            BoundingBox3dc bounds = subLevel.boundingBox();
            double mx = (bounds.minX() + bounds.maxX()) * 0.5 - c.cx;
            double my = (bounds.minY() + bounds.maxY()) * 0.5 - c.cy;
            double mz = (bounds.minZ() + bounds.maxZ()) * 0.5 - c.cz;
            candidateKeys[i] = mx * c.ax + my * c.ay + mz * c.az;
        }
        SublevelRays.sortByKey(CANDIDATES, candidateKeys, n);
    }

    /**
     * Writes the distinct sublevels that carry a member of the cluster into {@link #ownSubLevels}. A member's frame
     * is {@code Sable.HELPER.getContaining} of its block entity, sampled this tick (the level when off a sublevel).
     */
    private static int collectOwnSubLevels(PlumeCluster c) {
        int n = 0;
        for (int i = 0; i < c.count; i++) {
            if (!(c.member(i).frame() instanceof SubLevel subLevel) || indexOf(ownSubLevels, n, subLevel) >= 0) {
                continue;
            }
            if (n == ownSubLevels.length) {
                ownSubLevels = Arrays.copyOf(ownSubLevels, n * 2);
            }
            ownSubLevels[n++] = subLevel;
        }
        return n;
    }

    private static int indexOf(Object[] subLevels, int n, Object subLevel) {
        for (int i = 0; i < n; i++) {
            if (subLevels[i] == subLevel) {
                return i;
            }
        }
        return -1;
    }

    /** Index of {@code subLevel} (by identity) in {@code list}, or -1; -1 for null. */
    private static int indexOf(ArrayList<SubLevel> list, Object subLevel) {
        if (subLevel == null) {
            return -1;
        }
        for (int i = 0; i < list.size(); i++) {
            if (list.get(i) == subLevel) {
                return i;
            }
        }
        return -1;
    }

    /**
     * Casts the rays against the main level and every candidate, filling {@link #distances} and {@link #normals}.
     *
     * @return the slot of the closest hit, or -1 when nothing was hit; slot {@code i * targets + t} is ray
     *         {@code i} against target {@code t} (0 the main level, {@code t > 0} candidate {@code t - 1})
     */
    private static int castRays(PlumeCluster c, Level level, double length) {
        // The cluster axis is a unit vector in world space.
        double dx = c.ax;
        double dy = c.ay;
        double dz = c.az;
        double originX = c.cx + dx * ORIGIN_OFFSET;
        double originY = c.cy + dy * ORIGIN_OFFSET;
        double originZ = c.cz + dz * ORIGIN_OFFSET;

        // Stable perpendicular basis: u = normalize(d x h), v = d x u, with h = +Y unless d is nearly vertical.
        boolean nearVertical = Math.abs(dy) >= 0.9;
        double hx = nearVertical ? 1 : 0;
        double hy = nearVertical ? 0 : 1;
        double ux = -dz * hy;
        double uy = dz * hx;
        double uz = dx * hy - dy * hx;
        double uLength = Math.sqrt(ux * ux + uy * uy + uz * uz);
        ux /= uLength;
        uy /= uLength;
        uz /= uLength;
        double vx = dy * uz - dz * uy;
        double vy = dz * ux - dx * uz;
        double vz = dx * uy - dy * ux;

        int targets = 1 + CANDIDATES.size();
        ensureHitCapacity(RAYS * targets);
        double rim = c.baseRadius * RIM_SCALE;
        for (int i = 0; i < RAYS; i++) {
            double ox = originX + (RIM_U[i] * ux + RIM_V[i] * vx) * rim;
            double oy = originY + (RIM_U[i] * uy + RIM_V[i] * vy) * rim;
            double oz = originZ + (RIM_U[i] * uz + RIM_V[i] * vz) * rim;
            int slot = i * targets;

            Vec3 start = new Vec3(ox, oy, oz);
            BlockHitResult result = clip(level, start,
                    new Vec3(ox + dx * length, oy + dy * length, oz + dz * length));
            distances[slot] = -1;
            // Without Sable's clip flag the world clip can return another sublevel's hit in plot coordinates.
            if (counts(result, i) && !Sable.HELPER.isInPlotGrid(level, result.getBlockPos())) {
                Direction face = result.getDirection();
                setHit(slot, result.getLocation().distanceTo(start), face.getStepX(), face.getStepY(),
                        face.getStepZ());
            }

            for (int k = 0; k < CANDIDATES.size(); k++) {
                SubLevel subLevel = CANDIDATES.get(k);
                Pose3dc pose = subLevel.logicalPose();
                SublevelRays.toLocal(pose, ox, oy, oz, dx, dy, dz, LOCAL_RAY);
                BlockHitResult local = clip(level, new Vec3(LOCAL_RAY[0], LOCAL_RAY[1], LOCAL_RAY[2]),
                        new Vec3(LOCAL_RAY[0] + LOCAL_RAY[3] * length, LOCAL_RAY[1] + LOCAL_RAY[4] * length,
                                LOCAL_RAY[2] + LOCAL_RAY[5] * length));
                int at = slot + 1 + k;
                distances[at] = -1;
                // The plot-space ray may stray into a neighbouring plot; only this sublevel's blocks count.
                if (!counts(local, i) || Sable.HELPER.getContaining(level, local.getBlockPos()) != subLevel) {
                    continue;
                }
                Vec3 point = local.getLocation();
                Direction face = local.getDirection();
                SublevelRays.toWorld(pose, point.x, point.y, point.z, face.getStepX(), face.getStepY(),
                        face.getStepZ(), WORLD_HIT);
                double toHitX = WORLD_HIT[0] - ox;
                double toHitY = WORLD_HIT[1] - oy;
                double toHitZ = WORLD_HIT[2] - oz;
                setHit(at, Math.sqrt(toHitX * toHitX + toHitY * toHitY + toHitZ * toHitZ),
                        WORLD_HIT[3], WORLD_HIT[4], WORLD_HIT[5]);
            }
        }

        return closest(distances, RAYS * targets);
    }

    /**
     * Writes a cast's result into the cluster: the cut, and on a hit the normal in plume-local space. Remembers
     * the hit sublevel for the next cast, or forgets it after a world hit or a miss.
     */
    private static void applyResult(PlumeCluster c, Level level, BlockPos pos, double length, int best) {
        int targets = 1 + CANDIDATES.size();
        int target = best < 0 ? 0 : best % targets;
        c.lastHitTarget = target == 0 ? null : CANDIDATES.get(target - 1);
        double dx = c.ax;
        double dy = c.ay;
        double dz = c.az;
        if (best < 0) {
            c.hit = false;
            c.cutTarget = (float) length;
        } else {
            c.hit = true;
            // Rays start ORIGIN_OFFSET out from the centroid, where the plume geometry begins.
            c.cutTarget = (float) (distances[best] + ORIGIN_OFFSET);
            SubLevel subLevel = Sable.HELPER.getContaining(level, pos);
            Pose3dc pose = subLevel == null ? null : subLevel.logicalPose();
            Vec3 worldNormal = new Vec3(normals[3 * best], normals[3 * best + 1], normals[3 * best + 2]);
            Vec3 localNormal = toLocalNormal(pose, worldNormal);
            // Frame-local to plume-local: undo the renderer's axis rotation, which is built from the axis in the
            // leader's frame.
            AXIS_LOCAL.set(dx, dy, dz);
            if (pose != null) {
                pose.transformNormalInverse(AXIS_LOCAL);
                AXIS_LOCAL.normalize();
            }
            PlumeFrame.axisRotation(AXIS_LOCAL.x, AXIS_LOCAL.y, AXIS_LOCAL.z, ROTATION).conjugate();
            PLUME_NORMAL.set((float) localNormal.x, (float) localNormal.y, (float) localNormal.z);
            ROTATION.transform(PLUME_NORMAL);
            c.hnx = PLUME_NORMAL.x;
            c.hny = PLUME_NORMAL.y;
            c.hnz = PLUME_NORMAL.z;
        }
        c.hasResult = true;
    }

    /**
     * A plain block clip of the level at the given coordinates. Sable's clip override also casts through every
     * sublevel and returns their hits in plot coordinates; this class casts sublevels itself, so it asks for the
     * plain clip when {@link SableClipFlags} can.
     */
    private static BlockHitResult clip(Level level, Vec3 from, Vec3 to) {
        ClipContext context = new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE,
                CollisionContext.empty());
        if (SableClipFlags.available()) {
            SableClipFlags.setDoNotProject(context);
        }
        return level.clip(context);
    }

    /** Whether a clip result cuts the plume: a hit, unless a rim ray starts inside a block (a nozzle neighbour). */
    private static boolean counts(BlockHitResult result, int ray) {
        return result.getType() != HitResult.Type.MISS && !(ray > 0 && result.isInside());
    }

    private static void setHit(int at, double distance, double nx, double ny, double nz) {
        distances[at] = distance;
        normals[3 * at] = nx;
        normals[3 * at + 1] = ny;
        normals[3 * at + 2] = nz;
    }

    private static void ensureHitCapacity(int n) {
        if (n > distances.length) {
            int capacity = Math.max(n, distances.length * 2);
            distances = new double[capacity];
            normals = new double[3 * capacity];
        }
    }

    /**
     * Radius of the box searched for other sublevels: the rim rays' offset plus one block. The splash is drawn at
     * the hit and needs no ray coverage, so it does not widen the box.
     */
    static double searchRadius(double baseRadius) {
        return baseRadius * RIM_SCALE + 1;
    }

    /** Index of the smallest non-negative distance among the first {@code n}, or -1 when none is a hit. */
    static int closest(double[] distances, int n) {
        int best = -1;
        double bestDistance = Double.POSITIVE_INFINITY;
        for (int i = 0; i < n; i++) {
            double d = distances[i];
            if (d >= 0 && d < bestDistance) {
                best = i;
                bestDistance = d;
            }
        }
        return best;
    }

    /**
     * Converts a world-space normal into the frame of {@code pose} (a sublevel's pose). Identity when
     * {@code pose} is null (the emitter is not on a sublevel).
     */
    public static Vec3 toLocalNormal(@Nullable Pose3dc pose, Vec3 worldNormal) {
        return pose == null ? worldNormal : pose.transformNormalInverse(worldNormal);
    }
}
