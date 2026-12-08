package dev.rocketify.plume.mixin.client;

import dev.createpropulsionsimulated.client.sound.ThrusterSoundProfile;
import dev.rocketify.plume.client.audio.ThrusterAudioProfiles;
import java.util.function.Supplier;
import net.minecraft.sounds.SoundEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Extends CPS's {@code ThrusterSoundState} so custom {@link ThrusterSoundProfile}s can:
 * <ul>
 *   <li>omit a startup sound ({@code startup == null}) and jump straight into the firing loop, and</li>
 *   <li>use clip-matched startup, loop-transition, and shutdown tick lifetimes instead of CPS's hardcoded
 *       10 / 8 / 11-tick constants.</li>
 * </ul>
 */
@Mixin(targets = "dev.createpropulsionsimulated.client.sound.ThrusterLoopSoundController$ThrusterSoundState", remap = false)
public abstract class ThrusterSoundStateMixin {
    @Shadow
    private ThrusterSoundProfile profile;

    @Shadow
    protected abstract void fadeOutCurrentSound();

    @Shadow
    protected abstract void playLoop();

    @Inject(method = "beginStartup", at = @At("HEAD"), cancellable = true)
    private void rocketify$skipMissingStartup(CallbackInfo ci) {
        Supplier<SoundEvent> startup = profile == null ? null : profile.startup();
        if (startup == null || startup.get() == null) {
            fadeOutCurrentSound();
            playLoop();
            ci.cancel();
        }
    }

    @ModifyConstant(method = "beginStartup", constant = @Constant(intValue = 10))
    private int rocketify$startupLifetime(int original) {
        return ThrusterAudioProfiles.startupLifetimeTicks(profile, original);
    }

    @ModifyConstant(method = "tickActive", constant = @Constant(intValue = 8))
    private int rocketify$startupTransition(int original) {
        return ThrusterAudioProfiles.startupTransitionTicks(profile, original);
    }

    @ModifyConstant(method = "deactivate", constant = @Constant(intValue = 11))
    private int rocketify$shutdownLifetime(int original) {
        return ThrusterAudioProfiles.shutdownLifetimeTicks(profile, original);
    }
}
