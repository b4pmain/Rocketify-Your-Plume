package dev.rocketify.plume.client;

import dev.rocketify.plume.RocketifyPlume;
import dev.rocketify.plume.client.audio.LoopStartOffsets;
import dev.rocketify.plume.client.cluster.PlumeRegistries;
import dev.rocketify.plume.client.cluster.PlumeTracking;
import dev.rocketify.plume.client.collision.RayBudget;
import dev.rocketify.plume.client.picker.PickerKeys;
import dev.rocketify.plume.client.picker.Pickers;
import dev.rocketify.plume.client.render.RocketifyPlumeRenderer;
import dev.rocketify.plume.compat.IrisCompat;
import dev.rocketify.plume.config.ClientConfig;
import dev.rocketify.plume.config.SyncedServerValues;
import dev.rocketify.plume.newton.client.DebugConeRenderer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.event.config.ModConfigEvent;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.LevelEvent;

/**
 * Client bootstrap: plume tracking, the collision ray budget, the cluster registry's tick and reset events, and the
 * shaderpack depth pass.
 */
public final class RocketifyPlumeClient {
    /**
     * Where shaderpack-deferred plumes are drawn: after Iris's deferred sky pass, translucent blocks and particles,
     * so additive plumes never get overwritten by the sky in packs with {@code separateEntityDraws=false}.
     */
    private static final RenderLevelStageEvent.Stage PLUME_STAGE = RenderLevelStageEvent.Stage.AFTER_PARTICLES;
    /**
     * Where queued plume hulls are drawn depth-only. Not AFTER_LEVEL: NeoForge fires it from GameRenderer after
     * LevelRenderer.renderLevel returns, and Iris runs its composite passes at that method's RETURN, so depth
     * written there is too late. AFTER_WEATHER is the last stage inside renderLevel.
     */
    private static final RenderLevelStageEvent.Stage DEPTH_STAGE = RenderLevelStageEvent.Stage.AFTER_WEATHER;

    private RocketifyPlumeClient() {
    }

    public static void init(IEventBus modBus) {
        RocketifyPlume.clientThrusterTick = be -> {
            PlumeTracking.track(be);
            DebugConeRenderer.onThrusterTick(be);
        };
        NeoForge.EVENT_BUS.addListener(RocketifyPlumeClient::onClientTickPre);
        NeoForge.EVENT_BUS.addListener(RocketifyPlumeClient::onClientTick);
        NeoForge.EVENT_BUS.addListener(RocketifyPlumeClient::onLevelUnload);
        NeoForge.EVENT_BUS.addListener(RocketifyPlumeClient::onLoggingOut);
        NeoForge.EVENT_BUS.addListener(RocketifyPlumeClient::onRenderLevelStage);
        NeoForge.EVENT_BUS.addListener(DebugConeRenderer::onRenderLevelStage);
        NeoForge.EVENT_BUS.addListener(LoopStartOffsets::onPlaySoundSource);
        NeoForge.EVENT_BUS.addListener(Pickers.STYLE::onScroll);
        NeoForge.EVENT_BUS.addListener(Pickers.AUDIO::onScroll);
        modBus.addListener(RocketifyPlumeClient::onRegisterGuiLayers);
        modBus.addListener(PickerKeys::register);
        modBus.addListener(RocketifyPlumeClient::onConfigReload);
        // Server values pushed mid-session (override toggled, lengths changed) rebuild the plumes like a reload.
        SyncedServerValues.setChangeListener(RocketifyPlumeClient::clearRegistryOnClientThread);
    }

    private static void onRegisterGuiLayers(RegisterGuiLayersEvent event) {
        event.registerAbove(VanillaGuiLayers.HOTBAR, Pickers.STYLE.layerId(), Pickers.STYLE::render);
        event.registerAbove(VanillaGuiLayers.HOTBAR, Pickers.AUDIO.layerId(), Pickers.AUDIO::render);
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

    /** Clears queues at frame start (AFTER_SKY), flushes shaderpack plumes at AFTER_PARTICLES, and depth hulls late. */
    private static void onRenderLevelStage(RenderLevelStageEvent event) {
        if (IrisCompat.isShadowPass()) {
            return;
        }
        RenderLevelStageEvent.Stage stage = event.getStage();
        if (stage == RenderLevelStageEvent.Stage.AFTER_SKY) {
            RocketifyPlumeRenderer.beginFrame();
        } else if (stage == PLUME_STAGE) {
            RocketifyPlumeRenderer.flushDeferredPlumes(event.getModelViewMatrix(), event.getProjectionMatrix());
        } else if (stage == DEPTH_STAGE) {
            RocketifyPlumeRenderer.flushDepthHulls(event.getModelViewMatrix(), event.getProjectionMatrix());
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
