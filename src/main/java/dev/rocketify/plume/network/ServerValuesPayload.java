package dev.rocketify.plume.network;

import dev.rocketify.plume.RocketifyPlume;
import dev.rocketify.plume.config.ServerConfig;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** S2C: the server config values clients mirror (see {@code SyncedServerValues}). Common code. */
public record ServerValuesPayload(boolean override, double minLength, double singleMax, double multiMax,
                                  double clusterMax)
        implements CustomPacketPayload {
    // Rename this ID whenever the payload shape changes, and do not bump the registrar version in PlumeNetwork: a
    // peer without the channel just has it dropped (it is optional), but a version mismatch disconnects the player.
    public static final Type<ServerValuesPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(RocketifyPlume.MOD_ID, "server_values_v2"));

    public static final StreamCodec<ByteBuf, ServerValuesPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.BOOL, ServerValuesPayload::override,
            ByteBufCodecs.DOUBLE, ServerValuesPayload::minLength,
            ByteBufCodecs.DOUBLE, ServerValuesPayload::singleMax,
            ByteBufCodecs.DOUBLE, ServerValuesPayload::multiMax,
            ByteBufCodecs.DOUBLE, ServerValuesPayload::clusterMax,
            ServerValuesPayload::new);

    /** Snapshot of the loaded server config. Server side only. */
    public static ServerValuesPayload fromServerConfig() {
        return new ServerValuesPayload(ServerConfig.OVERRIDE_CPS_PLUMES.get(), ServerConfig.MIN_PLUME_LENGTH.get(),
                ServerConfig.SINGLE_ENGINE_MAX_LENGTH.get(), ServerConfig.MULTIBLOCK_MAX_LENGTH.get(),
                ServerConfig.CLUSTER_MAX_LENGTH.get());
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
