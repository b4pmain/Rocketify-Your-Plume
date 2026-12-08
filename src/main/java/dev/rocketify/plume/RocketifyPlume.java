package dev.rocketify.plume;

import dev.propulsionteam.propulsionsimulated.content.thruster.AbstractThrusterBlockEntity;
import java.util.function.Consumer;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.loading.FMLEnvironment;
import dev.rocketify.plume.client.RocketifyPlumeClient;
import dev.rocketify.plume.config.ClientConfig;
import dev.rocketify.plume.config.ServerConfig;
import dev.rocketify.plume.network.PlumeNetwork;
import dev.rocketify.plume.newton.NewtonConfig;
import dev.rocketify.plume.newton.plume.SampleScheduler;
import dev.rocketify.plume.registry.ModDataComponents;
import dev.rocketify.plume.registry.ModItems;
import dev.rocketify.plume.registry.ModSoundEvents;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

@Mod(RocketifyPlume.MOD_ID)
public class RocketifyPlume {
    public static final String MOD_ID = "rocketify_plume";

    /**
     * Called after every client-side thruster tick. A no-op until the client bootstrap replaces it, so common
     * code (the thruster mixin) never touches client classes.
     */
    public static volatile Consumer<AbstractThrusterBlockEntity> clientThrusterTick = be -> { };

    public RocketifyPlume(IEventBus modBus, ModContainer container) {
        container.registerConfig(ModConfig.Type.SERVER, ServerConfig.SPEC);
        container.registerConfig(ModConfig.Type.CLIENT, ClientConfig.SPEC);
        container.registerConfig(ModConfig.Type.COMMON, NewtonConfig.SPEC, "rocketify_plume-newton.toml");
        ModDataComponents.register(modBus);
        ModItems.register(modBus);
        ModSoundEvents.register(modBus);
        PlumeNetwork.init(modBus);
        NeoForge.EVENT_BUS.addListener(RocketifyPlume::onServerTickPre);
        // RocketifyPlumeClient is only resolved when this line runs, which never happens on a dedicated server.
        if (FMLEnvironment.dist.isClient()) {
            RocketifyPlumeClient.init(modBus);
        }
    }

    private static void onServerTickPre(ServerTickEvent.Pre event) {
        if (NewtonConfig.isActive()) {
            SampleScheduler.resetTickBudget(NewtonConfig.MAX_RAYS_PER_TICK.get());
        }
    }
}
