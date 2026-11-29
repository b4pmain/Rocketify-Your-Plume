package dev.rocketify.plume.network;

import dev.rocketify.plume.RocketifyPlume;
import dev.rocketify.plume.config.ServerConfig;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** S2C: the server config values clients mirror (see {@code SyncedServerValues}). Common code. */
public record ServerValuesPayload(boolean override, double minLength, double maxLength, double clusterLengthGain)
        implements CustomPacketPayload {
    public static final Type<ServerValuesPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(RocketifyPlume.MOD_ID, "server_values"));

    public static final StreamCodec<ByteBuf, ServerValuesPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.BOOL, ServerValuesPayload::override,
            ByteBufCodecs.DOUBLE, ServerValuesPayload::minLength,
            ByteBufCodecs.DOUBLE, ServerValuesPayload::maxLength,
            ByteBufCodecs.DOUBLE, ServerValuesPayload::clusterLengthGain,
            ServerValuesPayload::new);

    /** Snapshot of the loaded server config. Server side only. */
    public static ServerValuesPayload fromServerConfig() {
        return new ServerValuesPayload(ServerConfig.OVERRIDE_CPS_PLUMES.get(), ServerConfig.MIN_PLUME_LENGTH.get(),
                ServerConfig.MAX_PLUME_LENGTH.get(), ServerConfig.CLUSTER_LENGTH_GAIN.get());
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
