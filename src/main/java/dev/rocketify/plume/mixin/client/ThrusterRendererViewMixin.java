package dev.rocketify.plume.mixin.client;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.propulsionteam.propulsionsimulated.content.thruster.ion_thruster.IonThrusterRenderer;
import dev.propulsionteam.propulsionsimulated.content.thruster.solid_fuel_thruster.SolidFuelThrusterRenderer;
import dev.propulsionteam.propulsionsimulated.content.thruster.thruster.ThrusterRenderer;
import dev.propulsionteam.propulsionsimulated.content.thruster.thruster.creative_thruster.CreativeThrusterRenderer;
import dev.rocketify.plume.config.RenderDistance;
import dev.rocketify.plume.config.SyncedServerValues;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * These CPS thruster renderers each define {@code getViewDistance()} as 256, which cuts plumes off there. While the
 * override is on, the configured max render distance replaces it (it may be smaller or larger than 256).
 * {@code @ModifyReturnValue} needs no callback allocation.
 */
@Mixin(value = {ThrusterRenderer.class, CreativeThrusterRenderer.class, IonThrusterRenderer.class,
        SolidFuelThrusterRenderer.class}, remap = false)
public abstract class ThrusterRendererViewMixin {
    @ModifyReturnValue(method = "getViewDistance", at = @At("RETURN"))
    private int rocketify$viewDistance(int original) {
        return SyncedServerValues.overrideActive() ? RenderDistance.viewDistance() : original;
    }
}
