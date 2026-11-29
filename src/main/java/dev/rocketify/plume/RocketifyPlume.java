package dev.rocketify.plume;

import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import dev.rocketify.plume.config.ClientConfig;
import dev.rocketify.plume.config.ServerConfig;
import dev.rocketify.plume.registry.ModItems;

@Mod(RocketifyPlume.MOD_ID)
public class RocketifyPlume {
    public static final String MOD_ID = "rocketify_plume";

    public RocketifyPlume(IEventBus modBus, ModContainer container) {
        container.registerConfig(ModConfig.Type.SERVER, ServerConfig.SPEC);
        container.registerConfig(ModConfig.Type.CLIENT, ClientConfig.SPEC);
        ModItems.register(modBus);
    }
}
