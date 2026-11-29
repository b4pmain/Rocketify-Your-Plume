package dev.rocketify.plume.mixin.client;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.propulsionteam.propulsionsimulated.client.render.plume.ThrusterPlumeRenderer;
import dev.propulsionteam.propulsionsimulated.content.thruster.AbstractThrusterBlockEntity;
import dev.rocketify.plume.client.render.RocketifyPlumeRenderer;
import dev.rocketify.plume.config.SyncedServerValues;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Replaces the CPS mesh plume with the Rocketify renderer, but only for thrusters in the client world while the
 * override is on. Ponder scenes (their own level, never tracked by Rocketify) and anything rendered without a
 * loaded server config keep the CPS plume.
 */
@Mixin(value = ThrusterPlumeRenderer.class, remap = false)
public abstract class ThrusterPlumeRendererMixin {
    @Inject(method = "render", at = @At("HEAD"), cancellable = true)
    private static void rocketify$replaceRender(AbstractThrusterBlockEntity be, float partialTicks, PoseStack ms,
                                                MultiBufferSource buffer, CallbackInfo ci) {
        if (SyncedServerValues.overrideActive() && be.getLevel() == Minecraft.getInstance().level) {
            RocketifyPlumeRenderer.render(be, partialTicks, ms, buffer);
            ci.cancel();
        }
    }
}
