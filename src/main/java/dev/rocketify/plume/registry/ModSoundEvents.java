package dev.rocketify.plume.registry;

import dev.rocketify.plume.RocketifyPlume;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Registered custom thruster sound events (startup, loop, shutdown per engine category/variant). */
public final class ModSoundEvents {
    private static final DeferredRegister<SoundEvent> SOUNDS =
            DeferredRegister.create(Registries.SOUND_EVENT, RocketifyPlume.MOD_ID);

    public static final DeferredHolder<SoundEvent, SoundEvent> METHALOX_START = register("thruster.methalox.start");
    public static final DeferredHolder<SoundEvent, SoundEvent> METHALOX_FIRE = register("thruster.methalox.fire");
    public static final DeferredHolder<SoundEvent, SoundEvent> METHALOX_SHUTDOWN = register("thruster.methalox.shutdown");
    public static final DeferredHolder<SoundEvent, SoundEvent> RCS_START = register("thruster.rcs.start");
    public static final DeferredHolder<SoundEvent, SoundEvent> RCS_FIRE = register("thruster.rcs.fire");
    public static final DeferredHolder<SoundEvent, SoundEvent> RCS_SHUTDOWN = register("thruster.rcs.shutdown");
    public static final DeferredHolder<SoundEvent, SoundEvent> TRADITIONAL_START = register("thruster.traditional.start");
    public static final DeferredHolder<SoundEvent, SoundEvent> TRADITIONAL_FIRE = register("thruster.traditional.fire");
    public static final DeferredHolder<SoundEvent, SoundEvent> TRADITIONAL_SHUTDOWN = register("thruster.traditional.shutdown");

    private ModSoundEvents() {
    }

    private static DeferredHolder<SoundEvent, SoundEvent> register(String path) {
        ResourceLocation id = ResourceLocation.fromNamespaceAndPath(RocketifyPlume.MOD_ID, path);
        return SOUNDS.register(path, () -> SoundEvent.createVariableRangeEvent(id));
    }

    public static void register(IEventBus modBus) {
        SOUNDS.register(modBus);
    }
}
