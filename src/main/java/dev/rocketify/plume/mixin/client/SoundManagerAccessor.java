package dev.rocketify.plume.mixin.client;

import net.minecraft.client.sounds.SoundEngine;
import net.minecraft.client.sounds.SoundManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Exposes the sound engine so the distance low-pass can reach a sound's OpenAL channel. */
@Mixin(value = SoundManager.class, remap = false)
public interface SoundManagerAccessor {
    @Accessor("soundEngine")
    SoundEngine rocketify$soundEngine();
}
