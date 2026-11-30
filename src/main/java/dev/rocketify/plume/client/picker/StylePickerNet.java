package dev.rocketify.plume.client.picker;

import dev.rocketify.plume.network.SelectStylePayload;
import dev.rocketify.plume.style.PlumeStyle;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.neoforged.neoforge.network.PacketDistributor;

/** Client-side sender for the style picker. Lives here because it needs client classes. */
public final class StylePickerNet {
    private StylePickerNet() {
    }

    /** Sends the selection only when connected and the server has the channel (the payload is optional). */
    public static void sendSelectStyle(PlumeStyle style) {
        ClientPacketListener connection = Minecraft.getInstance().getConnection();
        if (connection != null && connection.hasChannel(SelectStylePayload.TYPE)) {
            PacketDistributor.sendToServer(new SelectStylePayload(style));
        }
    }
}
