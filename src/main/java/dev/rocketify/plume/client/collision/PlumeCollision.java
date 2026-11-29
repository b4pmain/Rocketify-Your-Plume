package dev.rocketify.plume.client.collision;

import dev.propulsionteam.propulsionsimulated.content.thruster.AbstractThrusterBlockEntity;
import dev.propulsionteam.propulsionsimulated.content.thruster.SimulatedThrustAdapter;
import dev.rocketify.plume.client.cluster.PlumeCluster;
import dev.rocketify.plume.client.cluster.ThrusterPlumeSource;
import dev.rocketify.plume.client.render.PlumeFrame;
import dev.rocketify.plume.client.render.RocketifyPlumeRenderer;
import dev.rocketify.plume.config.ClientConfig;
import dev.ryanhcode.sable.Sable;
import dev.ryanhcode.sable.companion.math.Pose3dc;
import dev.ryanhcode.sable.sublevel.SubLevel;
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

/**
 * Finds where each cluster's plume meets a block: a centre ray and four rim rays, cast a few times per second
 * per cluster, staggered across ticks and capped by the global {@link RayBudget}. Runs as the cluster
 * registry's per-tick hook, on the client thread. Results go into the cluster's collision fields, which the
 * renderer eases and draws.
 *
 * <p>Scratch vectors are static and reused; each ray still allocates its {@link ClipContext} and {@link Vec3}s,
 * the CPS world projection allocates its result, and a hit allocates its normal. Casts happen only a few times
 * per second per cluster, so this stays small.
 */
public final class PlumeCollision {
    /** Centre ray plus four rim rays. */
    static final int RAYS = 5;
    /** Rays start this far out along the axis so they clear the nozzle face. */
    private static final double ORIGIN_OFFSET = 0.05;
    /** Rim rays are offset from the centre by this multiple of the cluster's base radius. */
    private static final double RIM_SCALE = 1.6;

    private static final Vector3d ORIGIN_LOCAL = new Vector3d();
    private static final Vector3d AXIS_LOCAL = new Vector3d();
    private static final Vector3f PLUME_NORMAL = new Vector3f();
    private static final Quaternionf ROTATION = new Quaternionf();
    /** Rim offsets as multiples of the two perpendiculars (u, v); index 0 is the centre ray. */
    private static final double[] RIM_U = {0, 1, -1, 0, 0};
    private static final double[] RIM_V = {0, 0, 0, 1, -1};

    private PlumeCollision() {
    }

    /** Registry hook: refreshes the cluster's collision result when its cast is due and the budget allows. */
    public static void update(PlumeCluster c, long gameTime) {
        // A new leader drops the old result and requests an immediate (budget-permitting) cast.
        c.syncCollisionLeader();
        int interval = RayBudget.intervalFor(ClientConfig.COLLISION_RAYS_PER_SECOND.get());
        if (interval < 0) {
            c.hit = false;
            c.cutTarget = (float) RocketifyPlumeRenderer.lengthOf(c);
            c.hasResult = true;
            c.rayPending = false;
            return;
        }
        if (!RayBudget.shouldCast(c.rayPending, gameTime, c.lastRayTime, RayBudget.phase(c.leader.sortKey()),
                interval)) {
            return;
        }
        if (!(c.leader instanceof ThrusterPlumeSource source)) {
            c.rayPending = false;
            return;
        }
        AbstractThrusterBlockEntity be = source.blockEntity();
        Level level = be.getLevel();
        double length = RocketifyPlumeRenderer.lengthOf(c);
        if (level == null || !(length > 0)) {
            // Nothing to cast yet; a cluster still without a result keeps its request for when the plume appears.
            c.rayPending = !c.hasResult;
            return;
        }
        if (!RayBudget.INSTANCE.tryConsume(RAYS)) {
            c.rayPending = true;
            return;
        }
        c.rayPending = false;
        c.lastRayTime = gameTime;
        cast(c, level, be.getBlockPos(), length);
    }

    private static void cast(PlumeCluster c, Level level, BlockPos pos, double length) {
        ORIGIN_LOCAL.set(c.cx + c.ax * ORIGIN_OFFSET, c.cy + c.ay * ORIGIN_OFFSET, c.cz + c.az * ORIGIN_OFFSET);
        AXIS_LOCAL.set(c.ax, c.ay, c.az);
        SimulatedThrustAdapter.Projection projection =
                SimulatedThrustAdapter.projectToWorld(level, pos, ORIGIN_LOCAL, AXIS_LOCAL);
        Level world = projection.level();
        Vec3 origin = projection.position();
        Vec3 direction = projection.direction();

        double dx = direction.x;
        double dy = direction.y;
        double dz = direction.z;
        double dirLength = Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (!(dirLength > 1e-9)) {
            return;
        }
        dx /= dirLength;
        dy /= dirLength;
        dz /= dirLength;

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

        double rim = c.baseRadius * RIM_SCALE;
        double nearest = Double.POSITIVE_INFINITY;
        Direction nearestFace = null;
        for (int i = 0; i < RAYS; i++) {
            double ox = origin.x + (RIM_U[i] * ux + RIM_V[i] * vx) * rim;
            double oy = origin.y + (RIM_U[i] * uy + RIM_V[i] * vy) * rim;
            double oz = origin.z + (RIM_U[i] * uz + RIM_V[i] * vz) * rim;
            Vec3 start = new Vec3(ox, oy, oz);
            Vec3 end = new Vec3(ox + dx * length, oy + dy * length, oz + dz * length);
            BlockHitResult result = world.clip(new ClipContext(start, end,
                    ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, CollisionContext.empty()));
            // A rim ray that starts inside a block (a neighbour of the nozzle) says nothing about the plume.
            if (result.getType() == HitResult.Type.MISS || (i > 0 && result.isInside())) {
                continue;
            }
            double distance = result.getLocation().distanceTo(start);
            if (distance < nearest) {
                nearest = distance;
                nearestFace = result.getDirection();
            }
        }

        if (nearestFace == null) {
            c.hit = false;
            c.cutTarget = (float) length;
        } else {
            c.hit = true;
            // Rays start ORIGIN_OFFSET out from the centroid, where the plume geometry begins.
            c.cutTarget = (float) (nearest + ORIGIN_OFFSET);
            SubLevel subLevel = Sable.HELPER.getContaining(level, pos);
            Vec3 worldNormal = new Vec3(nearestFace.getStepX(), nearestFace.getStepY(), nearestFace.getStepZ());
            Vec3 localNormal = toLocalNormal(subLevel == null ? null : subLevel.logicalPose(), worldNormal);
            // Frame-local to plume-local: undo the renderer's axis rotation.
            PlumeFrame.axisRotation(c.ax, c.ay, c.az, ROTATION).conjugate();
            PLUME_NORMAL.set((float) localNormal.x, (float) localNormal.y, (float) localNormal.z);
            ROTATION.transform(PLUME_NORMAL);
            c.hnx = PLUME_NORMAL.x;
            c.hny = PLUME_NORMAL.y;
            c.hnz = PLUME_NORMAL.z;
        }
        c.hasResult = true;
    }

    /**
     * Converts a world-space normal into the frame of {@code pose} (a sublevel's pose). Identity when
     * {@code pose} is null (the emitter is not on a sublevel).
     */
    public static Vec3 toLocalNormal(@Nullable Pose3dc pose, Vec3 worldNormal) {
        return pose == null ? worldNormal : pose.transformNormalInverse(worldNormal);
    }
}
