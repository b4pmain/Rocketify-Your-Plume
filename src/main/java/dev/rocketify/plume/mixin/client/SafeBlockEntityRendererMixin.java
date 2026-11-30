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
        double reach = rocketify$leaderReach(thruster);
        if (!(reach >= 0 && reach < Double.POSITIVE_INFINITY)) {
            reach = Math.min(PlumeMath.HARD_MAX_LENGTH, Math.max(SyncedServerValues.singleEngineMaxLength(),
                    Math.max(SyncedServerValues.multiblockMaxLength(), SyncedServerValues.clusterMaxLength())));
        }
        return original.inflate(reach + ClientConfig.SPLASH_MAX_RADIUS.get() + 2.0);
    }

    /** The cluster's reach when {@code thruster} leads a cluster, otherwise NaN (so the fallback bound applies). */
    @Unique
    private static double rocketify$leaderReach(AbstractThrusterBlockEntity thruster) {
        PlumeSource source = PlumeTracking.sourceFor(thruster);
        if (source == null) {
            return Double.NaN;
        }
        PlumeCluster cluster = PlumeRegistries.instance().clusterFor(source);
        return cluster != null && cluster.leader == source ? cluster.reach : Double.NaN;
    }
}
