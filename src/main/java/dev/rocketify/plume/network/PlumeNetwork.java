package dev.rocketify.plume.network;

import dev.rocketify.plume.RocketifyPlume;
import dev.rocketify.plume.config.ServerConfig;
import dev.rocketify.plume.config.SyncedServerValues;
import dev.rocketify.plume.registry.ModDataComponents;
import dev.rocketify.plume.registry.ModItems;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.event.config.ModConfigEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.neoforged.neoforge.server.ServerLifecycleHooks;

/**
 * Pushes the server values clients mirror: to each player on login and to everyone when the SERVER config
 * reloads (NeoForge's own config sync runs only at login). Common code with no client references: the client
 * handler only writes {@link SyncedServerValues}, which has no client imports either.
 */
public final class PlumeNetwork {
    private static final String VERSION = "1";

    private PlumeNetwork() {
    }

    public static void init(IEventBus modBus) {
        modBus.addListener(PlumeNetwork::onRegisterPayloads);
        modBus.addListener(PlumeNetwork::onConfigReload);
        NeoForge.EVENT_BUS.addListener(PlumeNetwork::onPlayerLoggedIn);
    }

    private static void onRegisterPayloads(RegisterPayloadHandlersEvent event) {
        // Optional: the login config sync already carries these values, so a peer without the channel still works.
        event.registrar(VERSION).optional()
                .playToClient(ServerValuesPayload.TYPE, ServerValuesPayload.STREAM_CODEC, PlumeNetwork::handle)
                .playToServer(SelectStylePayload.TYPE, SelectStylePayload.STREAM_CODEC, PlumeNetwork::handleSelectStyle)
                .playToServer(SelectAudioPayload.TYPE, SelectAudioPayload.STREAM_CODEC, PlumeNetwork::handleSelectAudio);
    }

    /** Runs on the server main thread. Only a player holding the tool can change its selection. */
    private static void handleSelectStyle(SelectStylePayload payload, IPayloadContext context) {
        Player player = context.player();
        ItemStack stack = player.getMainHandItem();
        if (stack.is(ModItems.ROCKETIFY_PLUME.get())) {
            stack.set(ModDataComponents.SELECTED_STYLE.get(), payload.style());
        }
    }

    /** Runs on the server main thread. Only a player holding the thruster audio tool can change its selection. */
    private static void handleSelectAudio(SelectAudioPayload payload, IPayloadContext context) {
        Player player = context.player();
        ItemStack stack = player.getMainHandItem();
        if (stack.is(ModItems.ROCKETIFY_THRUSTER.get())) {
            stack.set(ModDataComponents.SELECTED_AUDIO.get(), payload.variant());
        }
    }

    /** Runs on the client main thread (the registrar's default). */
    private static void handle(ServerValuesPayload payload, IPayloadContext context) {
        SyncedServerValues.set(payload.override(), payload.minLength(), payload.singleMax(),
                payload.multiMax(), payload.clusterMax());
    }

    private static void onPlayerLoggedIn(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player && ServerConfig.SPEC.isLoaded()) {
            send(player, ServerValuesPayload.fromServerConfig());
        }
    }

    /**
     * Fires on whichever thread reloaded the file (or, on a remote client, when the login sync arrives, where
     * there is no server and nothing is sent). The broadcast is handed to the server thread.
     */
    private static void onConfigReload(ModConfigEvent.Reloading event) {
        ModConfig config = event.getConfig();
        if (config.getType() != ModConfig.Type.SERVER || !RocketifyPlume.MOD_ID.equals(config.getModId())) {
            return;
        }
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        if (server == null) {
            return;
        }
        server.execute(() -> {
            if (!ServerConfig.SPEC.isLoaded()) {
                return;
            }
            ServerValuesPayload payload = ServerValuesPayload.fromServerConfig();
            for (ServerPlayer player : server.getPlayerList().getPlayers()) {
                send(player, payload);
            }
        });
    }

    private static void send(ServerPlayer player, ServerValuesPayload payload) {
        if (player.connection.hasChannel(ServerValuesPayload.TYPE)) {
            PacketDistributor.sendToPlayer(player, payload);
        }
    }
}
