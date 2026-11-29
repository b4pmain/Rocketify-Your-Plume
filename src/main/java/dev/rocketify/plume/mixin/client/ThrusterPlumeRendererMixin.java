package dev.rocketify.plume.mixin.client;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.propulsionteam.propulsionsimulated.client.render.plume.ThrusterPlumeRenderer;
import dev.propulsionteam.propulsionsimulated.content.thruster.AbstractThrusterBlockEntity;
import dev.rocketify.plume.client.render.RocketifyPlumeRenderer;
import dev.rocketify.plume.config.ServerConfig;
import net.minecraft.client.renderer.MultiBufferSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Replaces the CPS mesh plume with the Rocketify renderer. */
@Mixin(value = ThrusterPlumeRenderer.class, remap = false)
public abstract class ThrusterPlumeRendererMixin {
    @Inject(method = "render", at = @At("HEAD"), cancellable = true)
    private static void rocketify$replaceRender(AbstractThrusterBlockEntity be, float partialTicks, PoseStack ms,
                                                MultiBufferSource buffer, CallbackInfo ci) {
        if (ServerConfig.OVERRIDE_CPS_PLUMES.get()) {
            RocketifyPlumeRenderer.render(be, partialTicks, ms, buffer);
            ci.cancel();
        }
    }
}
