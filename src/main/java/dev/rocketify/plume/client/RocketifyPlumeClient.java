package dev.rocketify.plume.client;

import dev.rocketify.plume.RocketifyPlume;
import dev.rocketify.plume.client.cluster.PlumeRegistry;
import dev.rocketify.plume.client.cluster.PlumeTracking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.event.config.ModConfigEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.LevelEvent;

/** Client bootstrap: plume tracking and the cluster registry's tick and reset events. */
public final class RocketifyPlumeClient {
    private RocketifyPlumeClient() {
    }

    public static void init(IEventBus modBus) {
        RocketifyPlume.clientThrusterTick = PlumeTracking::track;
        NeoForge.EVENT_BUS.addListener(RocketifyPlumeClient::onClientTick);
        NeoForge.EVENT_BUS.addListener(RocketifyPlumeClient::onLevelUnload);
        modBus.addListener(RocketifyPlumeClient::onConfigReload);
    }

    private static void onClientTick(ClientTickEvent.Post event) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level != null) {
            PlumeRegistry.instance().tick(level.getGameTime());
        }
    }

    private static void onLevelUnload(LevelEvent.Unload event) {
        if (event.getLevel().isClientSide()) {
            PlumeRegistry.instance().clear();
        }
    }

    /** Reloads can arrive on the config watcher or network thread, so the clear is handed to the client thread. */
    private static void onConfigReload(ModConfigEvent.Reloading event) {
        if (RocketifyPlume.MOD_ID.equals(event.getConfig().getModId())) {
            Minecraft.getInstance().execute(() -> PlumeRegistry.instance().clear());
        }
    }
}
