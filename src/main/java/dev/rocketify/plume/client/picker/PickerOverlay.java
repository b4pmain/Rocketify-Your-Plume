package dev.rocketify.plume.client.picker;

import java.util.function.BiFunction;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.ToIntFunction;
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
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.event.InputEvent;

/**
 * One picker HUD for a tool, styled after Create's schematic tool. Works only while the tool is in the MAIN hand,
 * because the server handlers only update the main-hand stack.
 *
 * <pre>
 *   COMPACT                              EXPANDED (hold the expand key, Left Alt by default)
 *     Hold [LEFT ALT] to Expand            [SCROLL] to Cycle Plume Style                  1/8
 *        [# Plasma]                       +--------------------------------------------------+
 *                                         | # Ion  # Vent  # None [# Plasma] # Methalox ...  |
 *                                         +--------------------------------------------------+
 *                                         | Superheated violet plasma jet ...                |
 *                                         | Right-click a thruster to apply.                 |
 *                                         +--------------------------------------------------+
 * </pre>
 * State lives in two pure classes: {@link PickerSession} (which value is shown while a pick awaits the server's
 * echo) and {@link PickerMotion} (HIDDEN / COMPACT / EXPANDED and their easing). This class only reads input and
 * draws. {@link Pickers} defines the instances.
 *
 * @param <T> the selectable value (a plume style or a sound variant)
 */
public final class PickerOverlay<T> {
    /** Everything that differs between pickers. Values come in picker order. */
    public record Spec<T>(
            ResourceLocation layerId,
            Component cycleHint,
            T[] order,
            ToIntFunction<T> index,
            BiFunction<T, Integer, T> cycle,
            Function<T, Component> label,
            Function<T, Component> description,
            ToIntFunction<T> color,
            Predicate<Item> isTool,
            Function<ItemStack, T> stored,
            BooleanSupplier canSend,
            Consumer<T> send) {
    }

    // Layout, in GUI pixels.
    /** Top of the compact instruction line, from the bottom of the screen (clear of the action bar at ~68). */
    private static final int COMPACT_TOP_FROM_BOTTOM = 102;
    /** Bottom of the expanded panel, from the bottom of the screen. */
    private static final int PANEL_BOTTOM_FROM_BOTTOM = 74;
    private static final int ROW_H = 22;
    private static final int SWATCH = 6;
    private static final int SWATCH_GAP = 4;
    private static final int SLOT_MARGIN = 9;
    private static final int TEXT_INSET = 7;
    private static final int MAX_VISIBLE = 7;
    private static final int SCREEN_MARGIN = 10;
    /** How far the panel rises into place as it opens. */
    private static final int RISE = 10;

    // Palette (ARGB), after the reference: translucent navy, a darker strip for the text, steel-blue frame.
    private static final int NAVY = 0xC81B2740;
    private static final int NAVY_DARK = 0xD810172A;
    private static final int FRAME = 0x664F6690;
    private static final int BRACKET = 0xFF8095C2;
    private static final int SELECT_FILL = 0xE02A3B62;
    private static final int SELECT_EDGE = 0xFFA9BAE0;
    private static final int TEXT = 0xFFEDF1F8;
    private static final int TEXT_DIM = 0xFFA3ADC2;
    private static final int TEXT_SOFT = 0xFFC9D1E0;
    private static final int WARN = 0xFFF08A78;

    private static final Component APPLY_HINT = Component.translatable("rocketify_plume.picker.apply");
    private static final Component UNSUPPORTED = Component.translatable("rocketify_plume.picker.unsupported");

    private final Spec<T> spec;
    private final int n;
    private final Component[] labels;
    private final Component[] descriptions;
    private final int[] colors;
    private final int[] widths;
    private Language widthsLanguage;
    private int maxLabelWidth;
    private int maxDescriptionWidth;

    private String expandKeyName;
    private Component expandHint;

    private final PickerInput.Scroll scroll = new PickerInput.Scroll();
    private final PickerSession<T> session = new PickerSession<>();
    private final PickerMotion motion = new PickerMotion();
    private long lastFrameMs = Long.MIN_VALUE;
    private int lastSelectedSlot = -1;

    public PickerOverlay(Spec<T> spec) {
        this.spec = spec;
        this.n = spec.order().length;
        this.labels = new Component[n];
        this.descriptions = new Component[n];
        this.colors = new int[n];
        this.widths = new int[n];
        for (int i = 0; i < n; i++) {
            T value = spec.order()[i];
            labels[i] = spec.label().apply(value);
            descriptions[i] = spec.description().apply(value);
            colors[i] = 0xFF000000 | spec.color().applyAsInt(value);
        }
    }

    public ResourceLocation layerId() {
        return spec.layerId();
    }

    /** The local player when the picker can be used: tool in the main hand, no screen open, not a spectator. */
    private LocalPlayer usablePlayer(Minecraft mc) {
        LocalPlayer player = mc.player;
        if (player == null || mc.screen != null || player.isSpectator()
                || !spec.isTool().test(player.getMainHandItem().getItem())) {
            return null;
        }
        return player;
    }

    public void onScroll(InputEvent.MouseScrollingEvent event) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = usablePlayer(mc);
        boolean holding = player != null;
        boolean expand = holding && PickerKeys.expandHeld(mc);
        double dx = event.getScrollDeltaX();
        double dy = event.getScrollDeltaY();
        int steps = scroll.consume(holding, expand, dx, dy);
        if (!PickerInput.applies(holding, expand, dx, dy)) {
            return;
        }
        event.setCanceled(true);
        if (steps == 0 || !spec.canSend().getAsBoolean()) {
            return;
        }
        T stored = spec.stored().apply(player.getMainHandItem());
        T next = session.pick(stored, steps, Util.getMillis(), spec.cycle());
        motion.nudge(steps);
        mc.getSoundManager().play(SimpleSoundInstance.forUI(
                SoundEvents.UI_BUTTON_CLICK.value(), 0.95f + 0.04f * spec.index().applyAsInt(next), 0.35f));
        spec.send().accept(next);
    }

    public void render(GuiGraphics g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.options.hideGui ? null : usablePlayer(mc);
        boolean expand = player != null && PickerKeys.expandHeld(mc);
        PickerMotion.View view = PickerMotion.view(player != null, expand);

        long now = Util.getMillis();
        float dt = lastFrameMs == Long.MIN_VALUE ? 0f : (now - lastFrameMs) / 1000f;
        lastFrameMs = now;
        motion.advance(view, dt);
        if (view == PickerMotion.View.HIDDEN) {
            session.clear();
            lastSelectedSlot = -1;
            return;
        }
        int slot = player.getInventory().selected;
        if (slot != lastSelectedSlot) {
            session.clear();
            lastSelectedSlot = slot;
        }

        Font font = mc.font;
        measure(font);
        T stored = spec.stored().apply(player.getMainHandItem());
        T shown = session.shown(stored, now);
        int sel = spec.index().applyAsInt(shown);
        boolean awaiting = session.echo(stored, now) == PickerSession.Echo.AWAITING_ECHO;

        float open = motion.openness();
        if (open < 1f) {
            drawCompact(g, font, sel, 1f - open);
        }
        if (open > 0f) {
            drawPanel(g, font, sel, awaiting, open);
        }
    }

    private void measure(Font font) {
        String keyName = PickerKeys.expandKeyName();
        if (!keyName.equals(expandKeyName)) {
            expandKeyName = keyName;
            expandHint = Component.translatable("rocketify_plume.picker.expand", keyName);
        }
        Language lang = Language.getInstance();
        if (lang == widthsLanguage) {
            return;
        }
        maxLabelWidth = 0;
        maxDescriptionWidth = Math.max(font.width(APPLY_HINT), font.width(UNSUPPORTED));
        for (int i = 0; i < n; i++) {
            widths[i] = font.width(labels[i]);
            maxLabelWidth = Math.max(maxLabelWidth, widths[i]);
            maxDescriptionWidth = Math.max(maxDescriptionWidth, font.width(descriptions[i]));
        }
        widthsLanguage = lang;
    }

    /** Line 1: "Hold [KEY] to Expand". Line 2: the selected mode in a small navy plate. */
    private void drawCompact(GuiGraphics g, Font font, int sel, float alpha) {
        int cx = g.guiWidth() / 2;
        int y = g.guiHeight() - COMPACT_TOP_FROM_BOTTOM;
        text(g, font, expandHint, cx - font.width(expandHint) / 2, y, TEXT_SOFT, alpha);

        int contentW = SWATCH + SWATCH_GAP + widths[sel];
        int x0 = cx - contentW / 2 - 6;
        int x1 = x0 + contentW + 12;
        int y0 = y + font.lineHeight + 3;
        int y1 = y0 + font.lineHeight + 6;
        g.fill(x0, y0, x1, y1, PickerInput.fade(NAVY, alpha));
        frame(g, x0, y0, x1, y1, PickerInput.fade(FRAME, alpha));
        brackets(g, x0, y0, x1, y1, 2, PickerInput.fade(BRACKET, alpha));
        int tx = x0 + 6;
        swatch(g, tx, y0 + 4, colors[sel], alpha);
        text(g, font, labels[sel], tx + SWATCH + SWATCH_GAP, y0 + 4, TEXT, alpha);
    }

    /** Header line, a carousel row centred on the selection, then the description strip. */
    private void drawPanel(GuiGraphics g, Font font, int sel, boolean awaiting, float alpha) {
        int screenW = g.guiWidth();
        int lh = font.lineHeight;
        int slotW = maxLabelWidth + SWATCH + SWATCH_GAP + 2 * SLOT_MARGIN;
        int maxInner = screenW - 2 * SCREEN_MARGIN;
        int fit = Math.max(1, (maxInner - 6) / slotW);
        int visible = Math.min(Math.min(MAX_VISIBLE, n % 2 == 0 ? n - 1 : n), fit % 2 == 0 ? fit - 1 : fit);
        visible = Math.max(1, visible);
        int radius = visible / 2;

        String counter = (sel + 1) + "/" + n;
        int innerW = Math.max(visible * slotW + 6, maxDescriptionWidth + 2 * TEXT_INSET);
        innerW = Math.max(innerW, font.width(spec.cycleHint()) + 2 * font.width(counter) + 24);
        innerW = Math.min(innerW, maxInner);

        int cx = screenW / 2;
        int x0 = cx - innerW / 2;
        int x1 = x0 + innerW;
        int lift = Math.round((1f - alpha) * RISE);
        int y1 = g.guiHeight() - PANEL_BOTTOM_FROM_BOTTOM + lift;
        int lowerTop = y1 - (2 * lh + 9);
        int y0 = lowerTop - ROW_H;

        // Header above the panel.
        int hy = y0 - lh - 3;
        text(g, font, spec.cycleHint(), cx - font.width(spec.cycleHint()) / 2, hy, TEXT_SOFT, alpha);
        text(g, font, Component.literal(counter), x1 - font.width(counter) - 2, hy, TEXT_DIM, alpha);

        // Body: carousel section and the darker description strip.
        g.fill(x0, y0, x1, lowerTop, PickerInput.fade(NAVY, alpha));
        g.fill(x0, lowerTop, x1, y1, PickerInput.fade(NAVY_DARK, alpha));
        frame(g, x0 + 2, y0 + 2, x1 - 2, lowerTop - 1, PickerInput.fade(FRAME, alpha));
        brackets(g, x0 + 2, y0 + 2, x1 - 2, lowerTop - 1, 5, PickerInput.fade(BRACKET, alpha));

        // Selection plate, fixed at the centre; its edge stays dim until the server confirms the pick.
        int bx0 = cx - slotW / 2 + 2;
        int bx1 = cx + (slotW + 1) / 2 - 2;
        g.fill(bx0, y0 + 4, bx1, lowerTop - 3, PickerInput.fade(SELECT_FILL, alpha));
        frame(g, bx0, y0 + 4, bx1, lowerTop - 3, PickerInput.fade(SELECT_EDGE, alpha * (awaiting ? 0.45f : 1f)));

        int ty = y0 + (ROW_H - lh) / 2 + 1;
        g.enableScissor(x0 + 3, y0 + 3, x1 - 3, lowerTop - 2);
        float slide = motion.slide();
        for (int k = -(radius + 2); k <= radius + 2; k++) {
            float pos = k + slide;
            float dist = Math.abs(pos);
            // Inner slots are fully drawn; only a slot sliding past the edge fades.
            float a = alpha * Math.max(0f, Math.min(1f, radius + 1f - dist));
            if (a <= 0.02f) {
                continue;
            }
            int i = Math.floorMod(sel + k, n);
            int slotX = Math.round(cx + pos * slotW - slotW / 2f);
            int contentW = SWATCH + SWATCH_GAP + widths[i];
            int tx = slotX + (slotW - contentW) / 2;
            swatch(g, tx, ty + 1, colors[i], a);
            text(g, font, labels[i], tx + SWATCH + SWATCH_GAP, ty, dist < 0.5f ? TEXT : TEXT_DIM, a);
        }
        g.disableScissor();

        // Description strip (scissored inside the dark frame so long lines never overflow on narrow GUI widths).
        boolean canSend = spec.canSend().getAsBoolean();
        int dy = lowerTop + 4;
        g.enableScissor(x0 + 2, lowerTop, x1 - 2, y1);
        text(g, font, descriptions[sel], x0 + TEXT_INSET, dy, TEXT, alpha);
        text(g, font, canSend ? APPLY_HINT : UNSUPPORTED, x0 + TEXT_INSET, dy + lh + 2,
                canSend ? TEXT_DIM : WARN, alpha);
        g.disableScissor();
    }

    // Drawing helpers.

    private static void text(GuiGraphics g, Font font, Component text, int x, int y, int argb, float alpha) {
        int c = PickerInput.fade(argb, alpha);
        if ((c >>> 24) < 8) {
            return; // the font treats near-zero alpha as opaque
        }
        g.drawString(font, text, x, y, c);
    }

    /** The colour box that stands in for each mode's icon until there are icon assets. */
    private static void swatch(GuiGraphics g, int x, int y, int argb, float alpha) {
        g.fill(x - 1, y - 1, x + SWATCH + 1, y + SWATCH + 1, PickerInput.fade(0xB0000000, alpha));
        g.fill(x, y, x + SWATCH, y + SWATCH, PickerInput.fade(argb, alpha));
        g.fill(x, y, x + SWATCH, y + 1, PickerInput.fade(0x40FFFFFF, alpha));
    }

    /** A 1-pixel rectangle outline inside {@code x0,y0 .. x1,y1}. */
    private static void frame(GuiGraphics g, int x0, int y0, int x1, int y1, int argb) {
        g.fill(x0, y0, x1, y0 + 1, argb);
        g.fill(x0, y1 - 1, x1, y1, argb);
        g.fill(x0, y0 + 1, x0 + 1, y1 - 1, argb);
        g.fill(x1 - 1, y0 + 1, x1, y1 - 1, argb);
    }

    /** Bright L-shaped corner brackets {@code len} pixels long, like the reference panel's ornaments. */
    private static void brackets(GuiGraphics g, int x0, int y0, int x1, int y1, int len, int argb) {
        g.fill(x0, y0, x0 + len, y0 + 1, argb);
        g.fill(x0, y0, x0 + 1, y0 + len, argb);
        g.fill(x1 - len, y0, x1, y0 + 1, argb);
        g.fill(x1 - 1, y0, x1, y0 + len, argb);
        g.fill(x0, y1 - 1, x0 + len, y1, argb);
        g.fill(x0, y1 - len, x0 + 1, y1, argb);
        g.fill(x1 - len, y1 - 1, x1, y1, argb);
        g.fill(x1 - 1, y1 - len, x1, y1, argb);
    }
}
