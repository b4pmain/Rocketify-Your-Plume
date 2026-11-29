package dev.rocketify.plume.mixin.client;

import com.simibubi.create.foundation.blockEntity.renderer.SafeBlockEntityRenderer;
import dev.propulsionteam.propulsionsimulated.content.thruster.AbstractThrusterBlockEntity;
import dev.rocketify.plume.config.ClientConfig;
import dev.rocketify.plume.config.ServerConfig;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.AABB;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Widens the render bounding box of thrusters so long plumes are not culled with the thruster block. */
@Mixin(value = SafeBlockEntityRenderer.class, remap = false)
public abstract class SafeBlockEntityRendererMixin {
    @Inject(method = "getRenderBoundingBox(Lnet/minecraft/world/level/block/entity/BlockEntity;)Lnet/minecraft/world/phys/AABB;",
            at = @At("RETURN"), cancellable = true)
    private void rocketify$widenThrusterBox(BlockEntity be, CallbackInfoReturnable<AABB> cir) {
        if (be instanceof AbstractThrusterBlockEntity thruster && ServerConfig.OVERRIDE_CPS_PLUMES.get()) {
            double clusterBlocks = Math.max(1.0, (double) thruster.width * thruster.width * 4.0);
            double log2 = Math.log(clusterBlocks) / Math.log(2.0);
            double reach = ServerConfig.MAX_PLUME_LENGTH.get() * (1.0 + ServerConfig.CLUSTER_LENGTH_GAIN.get() * log2)
                    + ClientConfig.SPLASH_MAX_RADIUS.get() + 2.0;
            cir.setReturnValue(cir.getReturnValue().inflate(reach));
        }
    }
}
