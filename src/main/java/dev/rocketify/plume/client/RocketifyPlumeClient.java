package dev.rocketify.plume.client;

import dev.rocketify.plume.RocketifyPlume;
import dev.rocketify.plume.client.cluster.PlumeRegistries;
import dev.rocketify.plume.client.cluster.PlumeTracking;
import dev.rocketify.plume.client.collision.RayBudget;
import dev.rocketify.plume.config.ClientConfig;
import dev.rocketify.plume.config.SyncedServerValues;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.event.config.ModConfigEvent;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.LevelEvent;

/** Client bootstrap: plume tracking, the collision ray budget, and the cluster registry's tick and reset events. */
public final class RocketifyPlumeClient {
    private RocketifyPlumeClient() {
    }

    public static void init(IEventBus modBus) {
        RocketifyPlume.clientThrusterTick = PlumeTracking::track;
        NeoForge.EVENT_BUS.addListener(RocketifyPlumeClient::onClientTickPre);
        NeoForge.EVENT_BUS.addListener(RocketifyPlumeClient::onClientTick);
        NeoForge.EVENT_BUS.addListener(RocketifyPlumeClient::onLevelUnload);
        NeoForge.EVENT_BUS.addListener(RocketifyPlumeClient::onLoggingOut);
        modBus.addListener(RocketifyPlumeClient::onConfigReload);
        // Server values pushed mid-session (override toggled, lengths changed) rebuild the plumes like a reload.
        SyncedServerValues.setChangeListener(RocketifyPlumeClient::clearRegistryOnClientThread);
    }

    /** Refills the global collision ray budget before this tick's cluster hooks spend it. */
    private static void onClientTickPre(ClientTickEvent.Pre event) {
        RayBudget.INSTANCE.reset(ClientConfig.MAX_RAYS_PER_TICK.get());
    }

    private static void onClientTick(ClientTickEvent.Post event) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level != null) {
            PlumeRegistries.instance().tick(level.getGameTime());
        }
    }

    private static void onLevelUnload(LevelEvent.Unload event) {
        if (event.getLevel().isClientSide()) {
            PlumeRegistries.instance().clear();
        }
    }

    /** The mirrored server values belong to the session that sent them. */
    private static void onLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        SyncedServerValues.clear();
    }

    /** Reloads can arrive on the config watcher or network thread, so the clear is handed to the client thread. */
    private static void onConfigReload(ModConfigEvent.Reloading event) {
        if (RocketifyPlume.MOD_ID.equals(event.getConfig().getModId())) {
            clearRegistryOnClientThread();
        }
    }

    private static void clearRegistryOnClientThread() {
        Minecraft.getInstance().execute(() -> PlumeRegistries.instance().clear());
    }
}
