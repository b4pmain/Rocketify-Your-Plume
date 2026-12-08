package dev.rocketify.plume.network;

import dev.rocketify.plume.RocketifyPlume;
import dev.rocketify.plume.audio.ThrusterSoundVariant;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** Client-to-server selection of the audio variant stored on the player's held "Rocket-tify your Thruster" tool. */
public record SelectAudioPayload(ThrusterSoundVariant variant) implements CustomPacketPayload {
    public static final Type<SelectAudioPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(RocketifyPlume.MOD_ID, "select_audio"));

    public static final StreamCodec<ByteBuf, SelectAudioPayload> STREAM_CODEC =
            ThrusterSoundVariant.STREAM_CODEC.map(SelectAudioPayload::new, SelectAudioPayload::variant);

    @Override
    public Type<SelectAudioPayload> type() {
        return TYPE;
    }
}
