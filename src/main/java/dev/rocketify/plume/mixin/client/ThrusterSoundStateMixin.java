package dev.rocketify.plume.mixin.client;

import dev.createpropulsionsimulated.client.sound.ThrusterSoundProfile;
import java.util.function.Supplier;
import net.minecraft.sounds.SoundEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Allows custom {@link ThrusterSoundProfile}s to omit a startup sound ({@code startup == null}): CPS natively handles
 * {@code shutdown == null}, and this mixin lets startup-less variants jump directly into the firing loop.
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
}
