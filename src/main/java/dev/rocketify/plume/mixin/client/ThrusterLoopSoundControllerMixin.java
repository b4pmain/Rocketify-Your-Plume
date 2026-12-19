package dev.rocketify.plume.mixin.client;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.createpropulsionsimulated.client.sound.ThrusterLoopSoundController;
import dev.createpropulsionsimulated.client.sound.ThrusterSoundProfile;
import dev.propulsionteam.propulsionsimulated.content.thruster.AbstractThrusterBlockEntity;
import dev.propulsionteam.propulsionsimulated.content.thruster.ThrusterPlumeSpec;
import dev.rocketify.plume.client.audio.ThrusterAudioProfiles;
import dev.rocketify.plume.client.audio.ThrusterSoundTiming;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Intercepts CPS's per-thruster sound tick:
 * <ul>
 *   <li>the profile lookup, so Rocketify can substitute plume-matched or manually selected engine SFX (startup, loop,
 *       shutdown) while reusing CPS's full distance/multiblock/fade controller, and</li>
 *   <li>the "firing" check, so the None sound silences the thruster and ignition/cutoff reach the listener after the
 *       sound's travel time ({@link ThrusterSoundTiming}).</li>
 * </ul>
 */
@Mixin(value = ThrusterLoopSoundController.class, remap = false)
public abstract class ThrusterLoopSoundControllerMixin {
    @WrapOperation(
            method = "tick",
            at = @At(value = "INVOKE",
                    target = "Ldev/createpropulsionsimulated/client/sound/ThrusterSoundProfile;forStyle(Ldev/propulsionteam/propulsionsimulated/content/thruster/ThrusterPlumeSpec$Style;)Ldev/createpropulsionsimulated/client/sound/ThrusterSoundProfile;"))
    private static ThrusterSoundProfile rocketify$overrideSoundProfile(
            ThrusterPlumeSpec.Style style,
            Operation<ThrusterSoundProfile> original,
            AbstractThrusterBlockEntity thruster) {
        return ThrusterAudioProfiles.resolveProfile(thruster, original.call(style));
    }

    @WrapOperation(
            method = "tick",
            at = @At(value = "INVOKE",
                    target = "Ldev/propulsionteam/propulsionsimulated/content/thruster/ThrusterPlumeSpec;active()Z"))
    private static boolean rocketify$audiblyFiring(
            ThrusterPlumeSpec plume,
            Operation<Boolean> original,
            AbstractThrusterBlockEntity thruster) {
        return ThrusterSoundTiming.audiblyFiring(thruster, original.call(plume));
    }
}
