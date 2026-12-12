package dev.rocketify.plume.client.picker;

import dev.rocketify.plume.style.PlumeStyle;
import dev.rocketify.plume.style.StyleTable;

/** Pure decisions and colours for the pickers. No Minecraft types, so it is unit-tested directly. */
public final class PickerInput {
    /** Lowest relative luminance a label colour may have, so it stays readable on any background. */
    public static final double MIN_LUMINANCE = 0.35;
    /** Label colour for {@link PlumeStyle#NONE}, whose body colour is transparent. */
    public static final int NONE_COLOR = 0xFFAAAAAA;

    private static final int LIFT_STEPS = 64;

    private PickerInput() {
    }

    /** How long a just-picked style overrides the (not yet echoed) stack value. */
    public static final long PENDING_MS = 1000;

    /** The scroll delta that counts: the larger of |dx| and |dy|, keeping its sign (some platforms swap axes with Alt). */
    public static double dominantDelta(double dx, double dy) {
        return Math.abs(dx) > Math.abs(dy) ? dx : dy;
    }

    /**
     * True when the scroll belongs to the picker (tool in the main hand, expand key held, a real delta) and must not
     * reach the hotbar.
     */
    public static boolean applies(boolean holdingTool, boolean expandHeld, double dx, double dy) {
        return holdingTool && expandHeld && dominantDelta(dx, dy) != 0;
    }

    /**
     * Whether a just-picked value still overrides the stack's: set, different from the stack's, and younger than
     * {@link #PENDING_MS}. Once the stack's component equals it (or it is old), the stack is the truth again.
     */
    public static <T> boolean pendingActive(T stored, T pending, long ageMs) {
        return pending != null && pending != stored && ageMs >= 0 && ageMs < PENDING_MS;
    }

    /**
     * Collects fractional scroll deltas (trackpads, smooth wheels) and releases whole steps, like vanilla's
     * accumulated scroll. Pure state; one instance per picker. Scrolling down (negative delta) moves to the next style.
     */
    public static final class Scroll {
        private double accumulated;

        /** Steps to move the selection (0 while a notch is incomplete). Resets when the picker does not apply. */
        public int consume(boolean holdingTool, boolean expandHeld, double dx, double dy) {
            double delta = dominantDelta(dx, dy);
            if (!holdingTool || !expandHeld || !(delta != 0) || Double.isNaN(delta)) {
                accumulated = 0;
                return 0;
            }
            if (accumulated != 0 && Math.signum(delta) != Math.signum(accumulated)) {
                accumulated = 0;
            }
            accumulated += delta;
            int whole = (int) accumulated;
            if (whole == 0) {
                return 0;
            }
            accumulated -= whole;
            return -whole;
        }
    }

    /** The picker colour for a style: its body colour lifted to be readable; None is a fixed grey. */
    public static int styleColor(PlumeStyle style) {
        return style == PlumeStyle.NONE ? NONE_COLOR : labelColor(StyleTable.of(style).bodyArgb());
    }

    /** Opaque RGB of {@code argb}, blended toward white until its relative luminance reaches {@link #MIN_LUMINANCE}. */
    public static int labelColor(int argb) {
        int r = argb >> 16 & 0xFF;
        int g = argb >> 8 & 0xFF;
        int b = argb & 0xFF;
        for (int i = 0; i <= LIFT_STEPS; i++) {
            float t = (float) i / LIFT_STEPS;
            int lr = Math.round(r + (255 - r) * t);
            int lg = Math.round(g + (255 - g) * t);
            int lb = Math.round(b + (255 - b) * t);
            int out = 0xFF000000 | lr << 16 | lg << 8 | lb;
            if (luminance(out) >= MIN_LUMINANCE) {
                return out;
            }
        }
        return 0xFFFFFFFF;
    }

    /** {@code argb} with its alpha scaled by {@code alpha} (clamped to 0..1). */
    public static int fade(int argb, float alpha) {
        int a = Math.round((argb >>> 24) * Math.max(0f, Math.min(1f, alpha)));
        return a << 24 | argb & 0xFFFFFF;
    }

    /** Opaque blend of two colours' RGB, {@code t} of the way toward {@code b}. */
    public static int mix(int a, int b, float t) {
        int r = Math.round((a >> 16 & 0xFF) + ((b >> 16 & 0xFF) - (a >> 16 & 0xFF)) * t);
        int g = Math.round((a >> 8 & 0xFF) + ((b >> 8 & 0xFF) - (a >> 8 & 0xFF)) * t);
        int bl = Math.round((a & 0xFF) + ((b & 0xFF) - (a & 0xFF)) * t);
        return 0xFF000000 | r << 16 | g << 8 | bl;
    }

    /** Relative luminance (sRGB weights on linearised channels) of an RGB colour, 0..1. */
    public static double luminance(int rgb) {
        return 0.2126 * linear(rgb >> 16 & 0xFF) + 0.7152 * linear(rgb >> 8 & 0xFF) + 0.0722 * linear(rgb & 0xFF);
    }

    private static double linear(int channel) {
        double c = channel / 255.0;
        return c <= 0.04045 ? c / 12.92 : Math.pow((c + 0.055) / 1.055, 2.4);
    }
}
