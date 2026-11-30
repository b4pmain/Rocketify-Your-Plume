package dev.rocketify.plume.network;

import dev.rocketify.plume.RocketifyPlume;
import dev.rocketify.plume.style.PlumeStyle;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** C2S: the style the player picked for the tool in their main hand. Common code. */
public record SelectStylePayload(PlumeStyle style) implements CustomPacketPayload {
    public static final Type<SelectStylePayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(RocketifyPlume.MOD_ID, "select_style"));

    public static final StreamCodec<ByteBuf, SelectStylePayload> STREAM_CODEC =
            PlumeStyle.STREAM_CODEC.map(SelectStylePayload::new, SelectStylePayload::style);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
