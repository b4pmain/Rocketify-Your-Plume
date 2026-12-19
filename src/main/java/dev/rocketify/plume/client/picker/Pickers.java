package dev.rocketify.plume.client.picker;

import dev.rocketify.plume.RocketifyPlume;
import dev.rocketify.plume.audio.ThrusterSoundVariant;
import dev.rocketify.plume.item.RocketifyPlumeItem;
import dev.rocketify.plume.item.RocketifyThrusterItem;
import dev.rocketify.plume.style.PlumeStyle;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

/**
 * The two pickers. Both list engines in the same order, slot for slot (Plasma first, None eighth), so a column means
 * the same engine in either picker; the sound picker adds Auto as a ninth slot.
 */
public final class Pickers {
    /** Label colour for the sound picker's Auto entry. */
    public static final int AUTO_COLOR = 0xFFE8E8E8;

    /** Plume style picker for the "Thruster Plume Tweaker" tool. */
    public static final PickerOverlay<PlumeStyle> STYLE = new PickerOverlay<>(new PickerOverlay.Spec<>(
            id("style_picker"),
            Component.translatable("rocketify_plume.picker.style.cycle"),
            PlumeStyle.pickerOrder(),
            PlumeStyle::pickerIndex,
            PlumeStyle::cycle,
            s -> Component.translatable(s.langKey()),
            s -> Component.translatable(s.langKey() + ".desc"),
            PickerInput::styleColor,
            item -> item instanceof RocketifyPlumeItem,
            RocketifyPlumeItem::selectedStyle,
            StylePickerNet::canSend,
            StylePickerNet::sendSelectStyle));

    /** Engine sound picker for the "Thruster Sound Tuner" tool. */
    public static final PickerOverlay<ThrusterSoundVariant> AUDIO = new PickerOverlay<>(new PickerOverlay.Spec<>(
            id("audio_picker"),
            Component.translatable("rocketify_plume.picker.audio.cycle"),
            ThrusterSoundVariant.pickerOrder(),
            ThrusterSoundVariant::pickerIndex,
            ThrusterSoundVariant::cycle,
            v -> Component.translatable(v.langKey() + ".short"),
            v -> Component.translatable(v.langKey() + ".desc"),
            v -> v.category() == null ? AUTO_COLOR : PickerInput.styleColor(v.category()),
            item -> item instanceof RocketifyThrusterItem,
            RocketifyThrusterItem::selectedAudio,
            StylePickerNet::canSendAudio,
            StylePickerNet::sendSelectAudio));

    private Pickers() {
    }

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(RocketifyPlume.MOD_ID, path);
    }
}
