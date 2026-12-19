package dev.rocketify.plume.client.picker;

import com.mojang.blaze3d.platform.InputConstants;
import java.util.Locale;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.settings.KeyConflictContext;
import org.lwjgl.glfw.GLFW;

/** The picker's "hold to expand" key: rebindable in Controls, Left Alt by default (like Create's tool menus). */
public final class PickerKeys {
    public static final KeyMapping EXPAND = new KeyMapping(
            "key.rocketify_plume.expand_picker",
            KeyConflictContext.IN_GAME,
            InputConstants.Type.KEYSYM,
            GLFW.GLFW_KEY_LEFT_ALT,
            "key.categories.rocketify_plume");

    private PickerKeys() {
    }

    public static void register(RegisterKeyMappingsEvent event) {
        event.register(EXPAND);
    }

    /**
     * Whether the expand key is physically held. Read straight from GLFW rather than {@link KeyMapping#isDown()}, so
     * another mod bound to the same key (Create also defaults to Left Alt) cannot steal it.
     */
    public static boolean expandHeld(Minecraft mc) {
        InputConstants.Key key = EXPAND.getKey();
        if (key.equals(InputConstants.UNKNOWN)) {
            return false;
        }
        long window = mc.getWindow().getWindow();
        return switch (key.getType()) {
            case KEYSYM -> InputConstants.isKeyDown(window, key.getValue());
            case MOUSE -> GLFW.glfwGetMouseButton(window, key.getValue()) == GLFW.GLFW_PRESS;
            default -> false;
        };
    }

    /** The bound key as Create prints it, e.g. {@code LEFT ALT}. */
    public static String expandKeyName() {
        return EXPAND.getTranslatedKeyMessage().getString().toUpperCase(Locale.ROOT);
    }
}
