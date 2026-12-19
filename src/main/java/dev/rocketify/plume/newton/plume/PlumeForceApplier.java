package dev.rocketify.plume.newton.plume;

import dev.rocketify.plume.newton.NewtonConfig;
import dev.ryanhcode.sable.api.physics.force.ForceGroup;
import dev.ryanhcode.sable.api.physics.force.ForceGroups;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import java.util.function.Predicate;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.joml.Vector3d;

/**
 * Applies a thruster's plume push (direct exhaust cone + radial collision-disk hits) to the sublevels in its
 * {@link PlumeCache}. Called once per thruster per Sable physics substep, allocation-free on the hot path.
 */
public final class PlumeForceApplier {
    private static final ResourceKey<Level> SPACE_DIMENSION =
            ResourceKey.create(Registries.DIMENSION, ResourceLocation.parse("astronautics:space"));
    private static final ResourceLocation SPACE_THRUST_GROUP = ResourceLocation.parse("astronautics:thrusters");

    private static final Predicate<ServerSubLevel> REMOVED = ServerSubLevel::isRemoved;
    private static final PlumeCache.HitConsumer<ServerSubLevel> APPLY_HIT = PlumeForceApplier::applyHit;

    private static ServerSubLevel curSource;
    private static double curJ;
    private static final Vector3d PUSH = new Vector3d();
    private static final Vector3d HIT_DIR = new Vector3d();
    private static final Vector3d IMP = new Vector3d();
    private static final Vector3d POINT = new Vector3d();

    private static ForceGroup propulsionGroup;
    private static ForceGroup spaceGroup;

    private PlumeForceApplier() {}

    public static void apply(ServerSubLevel source, Vector3d impulseLocal, BlockEntity thruster) {
        if (!(thruster instanceof PlumeCacheHolder holder)) return;
        PlumeCache<ServerSubLevel> cache = holder.rocketify$newtonCache();
        if (cache.count() == 0) return;
        if (thruster.isRemoved() || !NewtonConfig.isActive()) return;

        double j = impulseLocal.length() * NewtonConfig.PLUME_FORCE_MULTIPLIER.get();
        if (!(j > 0.0) || !Double.isFinite(j)) return;

        Vector3d push = source.logicalPose().transformNormal(PUSH.set(impulseLocal));
        double len = push.length();
        if (!(len > 0.0) || !Double.isFinite(len)) return;
        push.mul(-1.0 / len);

        curSource = source;
        curJ = j;
        try {
            cache.forEachLive(REMOVED, APPLY_HIT);
        } finally {
            curSource = null;
        }
    }

    private static void applyHit(ServerSubLevel target, double lx, double ly, double lz,
                                 double dirX, double dirY, double dirZ, double weight) {
        if (target == curSource) return;

        // Use the hit's explicit world-space push direction (axial for cone, radial for collision disk);
        // fall back to the exhaust axis PUSH when zero.
        Vector3d worldDir = (dirX != 0.0 || dirY != 0.0 || dirZ != 0.0)
                ? HIT_DIR.set(dirX, dirY, dirZ)
                : PUSH;
        Vector3d imp = target.logicalPose().transformNormalInverse(IMP.set(worldDir));
        double len = imp.length();
        if (!(len > 0.0) || !Double.isFinite(len)) return;
        imp.mul(curJ * weight / len);

        Vector3d point = POINT.set(lx, ly, lz);
        if (target.isTrackingIndividualQueuedForces()) {
            point = new Vector3d(point);
            imp = new Vector3d(imp);
        }
        target.getOrCreateQueuedForceGroup(groupFor(target)).applyAndRecordPointForce(point, imp);
    }

    private static ForceGroup groupFor(ServerSubLevel target) {
        if (target.getLevel().dimension() == SPACE_DIMENSION) {
            ForceGroup g = spaceGroup;
            if (g == null) {
                g = ForceGroups.REGISTRY.getOptional(SPACE_THRUST_GROUP).orElseGet(ForceGroups.PROPULSION::get);
                spaceGroup = g;
            }
            return g;
        }
        ForceGroup g = propulsionGroup;
        if (g == null) {
            g = ForceGroups.PROPULSION.get();
            propulsionGroup = g;
        }
        return g;
    }
}
