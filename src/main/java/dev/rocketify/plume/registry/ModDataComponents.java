package dev.rocketify.plume.registry;

import dev.rocketify.plume.RocketifyPlume;
import dev.rocketify.plume.audio.ThrusterSoundVariant;
import dev.rocketify.plume.style.PlumeStyle;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ModDataComponents {
    private static final DeferredRegister.DataComponents COMPONENTS =
            DeferredRegister.createDataComponents(Registries.DATA_COMPONENT_TYPE, RocketifyPlume.MOD_ID);

    /** The style the tool applies on right-click. Absent means {@link PlumeStyle#PLASMA}. */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<PlumeStyle>> SELECTED_STYLE =
            COMPONENTS.registerComponentType("selected_style",
                    builder -> builder.persistent(PlumeStyle.CODEC).networkSynchronized(PlumeStyle.STREAM_CODEC));

    /** The audio variant the thruster audio tool applies on right-click. Absent means {@link ThrusterSoundVariant#AUTO}. */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<ThrusterSoundVariant>> SELECTED_AUDIO =
            COMPONENTS.registerComponentType("selected_audio",
                    builder -> builder.persistent(ThrusterSoundVariant.CODEC)
                            .networkSynchronized(ThrusterSoundVariant.STREAM_CODEC));

    private ModDataComponents() {
    }

    public static void register(IEventBus modBus) {
        COMPONENTS.register(modBus);
    }
}
