package dev.rocketify.plume.mixin.client;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.simibubi.create.foundation.blockEntity.renderer.SafeBlockEntityRenderer;
import dev.propulsionteam.propulsionsimulated.content.thruster.AbstractThrusterBlockEntity;
import dev.rocketify.plume.client.PlumeActivity;
import dev.rocketify.plume.config.ClientConfig;
import dev.rocketify.plume.config.SyncedServerValues;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.AABB;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Widens the render bounding box of active thrusters so long plumes are not culled with the thruster block.
 * A {@code @ModifyReturnValue} rather than a cancellable inject, so the per-frame query allocates nothing for
 * the many Create block entities that are not firing thrusters.
 */
@Mixin(value = SafeBlockEntityRenderer.class, remap = false)
public abstract class SafeBlockEntityRendererMixin {
    @ModifyReturnValue(method = "getRenderBoundingBox(Lnet/minecraft/world/level/block/entity/BlockEntity;)Lnet/minecraft/world/phys/AABB;",
            at = @At("RETURN"))
    private AABB rocketify$widenThrusterBox(AABB original, BlockEntity be) {
        if (!(be instanceof AbstractThrusterBlockEntity thruster) || !SyncedServerValues.overrideActive()
                || !PlumeActivity.isActive(thruster)) {
            return original;
        }
        double clusterBlocks = Math.max(1.0, (double) thruster.width * thruster.width * 4.0);
        double log2 = Math.log(clusterBlocks) / Math.log(2.0);
        double reach = SyncedServerValues.maxPlumeLength() * (1.0 + SyncedServerValues.clusterLengthGain() * log2)
                + ClientConfig.SPLASH_MAX_RADIUS.get() + 2.0;
        return original.inflate(reach);
    }
}
