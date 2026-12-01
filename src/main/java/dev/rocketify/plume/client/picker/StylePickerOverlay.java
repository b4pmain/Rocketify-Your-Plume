package dev.rocketify.plume.client.picker;

import com.mojang.blaze3d.platform.InputConstants;
import dev.rocketify.plume.RocketifyPlume;
import dev.rocketify.plume.item.RocketifyPlumeItem;
import dev.rocketify.plume.style.PlumeStyle;
import net.minecraft.Util;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.event.InputEvent;
import org.lwjgl.glfw.GLFW;

/**
 * Alt+scroll style picker for the style tool, in the spirit of Create's schematic tool. Works only while the tool is
 * in the MAIN hand, because the server handler only updates the main-hand stack.
 */
public final class StylePickerOverlay {
    public static final ResourceLocation LAYER_ID = ResourceLocation.fromNamespaceAndPath(RocketifyPlume.MOD_ID,
            "style_picker");

    private static final PlumeStyle[] STYLES = PlumeStyle.pickerOrder();
    private static final int N = STYLES.length;
    private static final int GAP = 10;
    private static final int PAD = 3;
    /** Above the vanilla action bar (about 63-72 px from the bottom) and held-item name (about 59 px). */
    private static final int LABEL_FROM_BOTTOM = 84;
    private static final int STRIP_FROM_BOTTOM = 98;

    private static final Component[] NAMES = new Component[N];
    private static final int[] BRIGHT = new int[N];
    private static final int[] DIM = new int[N];
    private static final int[] WIDTHS = new int[N];
    private static Language widthsLanguage;

    private static final PickerInput.Scroll SCROLL = new PickerInput.Scroll();
    /** The style just picked, shown and cycled from until the server's echo catches up; null when none. */
    private static PlumeStyle pending;
    private static long pendingSetMs;

    static {
        for (int i = 0; i < N; i++) {
            NAMES[i] = Component.translatable(STYLES[i].langKey());
            BRIGHT[i] = PickerInput.styleColor(STYLES[i]);
            DIM[i] = 0x99000000 | BRIGHT[i] & 0xFFFFFF;
        }
    }

    private StylePickerOverlay() {
    }

    /** The local player when the picker applies: tool in the main hand, no screen open, not a spectator. */
    private static LocalPlayer activePlayer(Minecraft mc) {
        LocalPlayer player = mc.player;
        if (player == null || mc.screen != null || player.isSpectator()
                || !(player.getMainHandItem().getItem() instanceof RocketifyPlumeItem)) {
            return null;
        }
        return player;
    }

    private static boolean altDown(Minecraft mc) {
        long window = mc.getWindow().getWindow();
        return InputConstants.isKeyDown(window, GLFW.GLFW_KEY_LEFT_ALT)
                || InputConstants.isKeyDown(window, GLFW.GLFW_KEY_RIGHT_ALT);
    }

    /** The style to show and cycle from: the pending pick while it is fresh and unechoed, else the stack's. */
    private static PlumeStyle currentStyle(ItemStack stack) {
        PlumeStyle stored = RocketifyPlumeItem.selectedStyle(stack);
        if (pending != null && !PickerInput.pendingActive(stored, pending, Util.getMillis() - pendingSetMs)) {
            pending = null;
        }
        return pending != null ? pending : stored;
    }

    public static void onScroll(InputEvent.MouseScrollingEvent event) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = activePlayer(mc);
        boolean holding = player != null;
        boolean alt = holding && altDown(mc);
        double dx = event.getScrollDeltaX();
        double dy = event.getScrollDeltaY();
        int steps = SCROLL.consume(holding, alt, dx, dy);
        if (!PickerInput.applies(holding, alt, dx, dy)) {
            return;
        }
        event.setCanceled(true);
        if (steps == 0 || !StylePickerNet.canSend()) {
            return;
        }
        PlumeStyle next = PlumeStyle.cycle(currentStyle(player.getMainHandItem()), steps);
        pending = next;
        pendingSetMs = Util.getMillis();
        mc.getSoundManager().play(SimpleSoundInstance.forUI(
                SoundEvents.UI_BUTTON_CLICK.value(), 0.95f + 0.04f * next.pickerIndex(), 0.35f));
        StylePickerNet.sendSelectStyle(next);
    }

    public static void render(GuiGraphics g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.options.hideGui) {
            return;
        }
        LocalPlayer player = activePlayer(mc);
        if (player == null) {
            return;
        }
        Font font = mc.font;
        int sel = currentStyle(player.getMainHandItem()).pickerIndex();
        int cx = g.guiWidth() / 2;
        int h = g.guiHeight();

        Language lang = Language.getInstance();
        if (lang != widthsLanguage) {
            for (int i = 0; i < N; i++) {
                WIDTHS[i] = font.width(NAMES[i]);
            }
            widthsLanguage = lang;
        }

        if (!altDown(mc)) {
            g.drawString(font, NAMES[sel], cx - WIDTHS[sel] / 2, h - LABEL_FROM_BOTTOM, BRIGHT[sel]);
            return;
        }

        int total = GAP * (N - 1);
        for (int i = 0; i < N; i++) {
            total += WIDTHS[i];
        }
        int x = cx - total / 2;
        int y = h - STRIP_FROM_BOTTOM;
        for (int i = 0; i < N; i++) {
            if (i == sel) {
                g.fill(x - PAD, y - PAD, x + WIDTHS[i] + PAD, y + font.lineHeight + PAD - 1, 0x90000000);
                g.renderOutline(x - PAD, y - PAD, WIDTHS[i] + 2 * PAD, font.lineHeight + 2 * PAD - 1, BRIGHT[i]);
            }
            g.drawString(font, NAMES[i], x, y, i == sel ? BRIGHT[i] : DIM[i]);
            x += WIDTHS[i] + GAP;
        }
    }
}
