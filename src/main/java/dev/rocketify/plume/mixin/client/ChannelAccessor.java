package dev.rocketify.plume.mixin.client;

import com.mojang.blaze3d.audio.Channel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Exposes a channel's OpenAL source id so the distance low-pass can attach a filter to it. */
@Mixin(value = Channel.class, remap = false)
public interface ChannelAccessor {
    @Accessor("source")
    int rocketify$source();
}
