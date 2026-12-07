package dev.rocketify.plume.registry;

import dev.rocketify.plume.RocketifyPlume;
import dev.rocketify.plume.item.RocketifyPlumeItem;
import dev.rocketify.plume.item.RocketifyThrusterItem;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ModItems {
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(RocketifyPlume.MOD_ID);
    private static final DeferredRegister<CreativeModeTab> TABS =
            DeferredRegister.create(Registries.CREATIVE_MODE_TAB, RocketifyPlume.MOD_ID);

    public static final DeferredItem<RocketifyPlumeItem> ROCKETIFY_PLUME =
            ITEMS.register("rocketify_plume", () -> new RocketifyPlumeItem(new Item.Properties().stacksTo(1)));
    public static final DeferredItem<RocketifyThrusterItem> ROCKETIFY_THRUSTER =
            ITEMS.register("rocketify_thruster", () -> new RocketifyThrusterItem(new Item.Properties().stacksTo(1)));

    static {
        TABS.register("main", () -> CreativeModeTab.builder()
                .title(Component.translatable("itemGroup.rocketify_plume.main"))
                .icon(() -> ROCKETIFY_PLUME.get().getDefaultInstance())
                .displayItems((params, output) -> {
                    output.accept(ROCKETIFY_PLUME.get());
                    output.accept(ROCKETIFY_THRUSTER.get());
                })
                .build());
    }

    private ModItems() {
    }

    public static void register(IEventBus modBus) {
        ITEMS.register(modBus);
        TABS.register(modBus);
    }
}
