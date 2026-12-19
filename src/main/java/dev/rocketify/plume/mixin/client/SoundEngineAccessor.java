package dev.rocketify.plume.mixin.client;

import java.util.Map;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.ChannelAccess;
import net.minecraft.client.sounds.SoundEngine;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Exposes the playing-sound to channel map so the distance low-pass can find a sound's OpenAL channel. */
@Mixin(value = SoundEngine.class, remap = false)
public interface SoundEngineAccessor {
    @Accessor("instanceToChannel")
    Map<SoundInstance, ChannelAccess.ChannelHandle> rocketify$instanceToChannel();
}
