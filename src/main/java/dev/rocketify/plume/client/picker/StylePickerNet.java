package dev.rocketify.plume.client.picker;

import dev.rocketify.plume.audio.ThrusterSoundVariant;
import dev.rocketify.plume.network.SelectAudioPayload;
import dev.rocketify.plume.network.SelectStylePayload;
import dev.rocketify.plume.style.PlumeStyle;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.neoforged.neoforge.network.PacketDistributor;

/** Client-side sender for the style and audio pickers. Lives here because it needs client classes. */
public final class StylePickerNet {
    private StylePickerNet() {
    }

    /** True when connected and the server has the channel (the payload is optional, so older servers lack it). */
    public static boolean canSend() {
        ClientPacketListener connection = Minecraft.getInstance().getConnection();
        return connection != null && connection.hasChannel(SelectStylePayload.TYPE);
    }

    /** Sends the selection when {@link #canSend()}. */
    public static void sendSelectStyle(PlumeStyle style) {
        if (canSend()) {
            PacketDistributor.sendToServer(new SelectStylePayload(style));
        }
    }

    /** True when connected and the server supports the audio-selection payload. */
    public static boolean canSendAudio() {
        ClientPacketListener connection = Minecraft.getInstance().getConnection();
        return connection != null && connection.hasChannel(SelectAudioPayload.TYPE);
    }

    /** Sends the thruster audio selection when {@link #canSendAudio()}. */
    public static void sendSelectAudio(ThrusterSoundVariant variant) {
        if (canSendAudio()) {
            PacketDistributor.sendToServer(new SelectAudioPayload(variant));
        }
    }
}
