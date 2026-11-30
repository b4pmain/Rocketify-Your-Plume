package dev.rocketify.plume.mixin.client;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.simibubi.create.foundation.blockEntity.renderer.SafeBlockEntityRenderer;
import dev.propulsionteam.propulsionsimulated.content.thruster.AbstractThrusterBlockEntity;
import dev.rocketify.plume.client.PlumeActivity;
import dev.rocketify.plume.client.cluster.PlumeCluster;
import dev.rocketify.plume.client.cluster.PlumeRegistries;
import dev.rocketify.plume.client.cluster.PlumeSource;
import dev.rocketify.plume.client.cluster.PlumeTracking;
import dev.rocketify.plume.config.ClientConfig;
import dev.rocketify.plume.config.SyncedServerValues;
import dev.rocketify.plume.math.PlumeMath;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.AABB;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Widens the render bounding box of active (or still fading, hence tracked) thrusters so long plumes are not culled with the thruster block.
 * A cluster leader is widened by its cluster's {@link PlumeCluster#reach} (which covers a centroid that sits on
 * other ships) plus the splash; any other active thruster by the largest plume length the server allows.
 * A {@code @ModifyReturnValue} rather than a cancellable inject, so the per-frame query allocates nothing for
 * the many Create block entities that are not firing thrusters.
 */
@Mixin(value = SafeBlockEntityRenderer.class, remap = false)
public abstract class SafeBlockEntityRendererMixin {
    @ModifyReturnValue(method = "getRenderBoundingBox(Lnet/minecraft/world/level/block/entity/BlockEntity;)Lnet/minecraft/world/phys/AABB;",
            at = @At("RETURN"))
    private AABB rocketify$widenThrusterBox(AABB original, BlockEntity be) {
        if (!(be instanceof AbstractThrusterBlockEntity thruster) || !SyncedServerValues.overrideActive()
                || !(PlumeActivity.isActive(thruster) || PlumeTracking.sourceFor(thruster) != null)) {
            return original;
        }
        PlumeCluster leading = rocketify$ledCluster(thruster);
        double reach = leading != null ? leading.reach : Double.NaN;
        if (!(reach >= 0 && reach < Double.POSITIVE_INFINITY)) {
            reach = Math.min(PlumeMath.HARD_MAX_LENGTH, Math.max(SyncedServerValues.singleEngineMaxLength(),
                    Math.max(SyncedServerValues.multiblockMaxLength(), SyncedServerValues.clusterMaxLength())));
        } else {
            reach += rocketify$bendReach(leading, reach);
        }
        return original.inflate(reach + ClientConfig.SPLASH_MAX_RADIUS.get() + 2.0);
    }

    /** The cluster {@code thruster} leads, or null (so the fallback bound applies). */
    @Unique
    private static PlumeCluster rocketify$ledCluster(AbstractThrusterBlockEntity thruster) {
        PlumeSource source = PlumeTracking.sourceFor(thruster);
        if (source == null) {
            return null;
        }
        PlumeCluster cluster = PlumeRegistries.instance().clusterFor(source);
        return cluster != null && cluster.leader == source ? cluster : null;
    }

    /**
     * Extra sideways room for a bent tail: the largest lateral offset the mesh can apply for a plume of length
     * {@code reach}, while the cluster's drawn bend is visible (and bending is on), otherwise 0.
     */
    @Unique
    private static double rocketify$bendReach(PlumeCluster cluster, double reach) {
        float bx = cluster.bendX;
        float by = cluster.bendY;
        float bz = cluster.bendZ;
        double maxDeg = ClientConfig.BEND_MAX_ANGLE_DEG.get();
        if (!(bx * bx + by * by + bz * bz > 1e-8) || !ClientConfig.PLUME_BEND.get() || !(maxDeg > 0)) {
            return 0;
        }
        double extra = PlumeMath.bendTipOffset(reach, PlumeMath.BEND_TAIL_START, Math.toRadians(maxDeg));
        return extra >= 0 && extra < Double.POSITIVE_INFINITY ? extra : 0;
    }
}
