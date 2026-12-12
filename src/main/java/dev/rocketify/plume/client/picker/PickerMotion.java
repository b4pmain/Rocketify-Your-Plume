package dev.rocketify.plume.client.picker;

/**
 * The presentation half of a picker: which view it is in and how far its animations have got. Pure, so it is
 * unit-tested directly.
 *
 * <pre>
 *   HIDDEN  (tool not in the main hand, a screen open, F1, or spectator)
 *   COMPACT (tool held)            --expand key down--> EXPANDED (carousel panel)
 *   EXPANDED                       --expand key up----> COMPACT
 * </pre>
 * COMPACT and EXPANDED cross-fade through {@link #openness()}, which moves with an exponential ease-out over about
 * one second: {@code 1 - 2^(-10t)}, fast at first, then settling (half-way after 0.1 s, 99.9% after 1 s). Because it
 * is an exponential approach rather than a fixed curve, letting go half-way reverses smoothly from where it is. The
 * carousel eases each pick in from the side it came from through {@link #slide()}.
 */
public final class PickerMotion {
    public enum View { HIDDEN, COMPACT, EXPANDED }

    /** Approach rate per second: {@code 10 ln 2}, so the remaining distance halves every 0.1 s (easeOutExpo, 1 s). */
    static final float EASE_RATE = (float) (10 * Math.log(2));
    /** Close enough to snap: what easeOutExpo leaves after 1 s. */
    static final float SNAP = 0.001f;
    /** Exponential rate (per second) at which the carousel settles after a pick. */
    static final float SLIDE_RATE = 16f;
    /** Largest displacement kept, in slots, so a fast spin never drags far. */
    static final float MAX_SLIDE = 2f;

    private float openness;
    private float slide;

    public static View view(boolean toolUsable, boolean altDown) {
        if (!toolUsable) {
            return View.HIDDEN;
        }
        return altDown ? View.EXPANDED : View.COMPACT;
    }

    /** Records a pick of {@code steps}: the carousel starts that many slots away and slides into place. */
    public void nudge(int steps) {
        slide = Math.max(-MAX_SLIDE, Math.min(MAX_SLIDE, slide + steps));
    }

    /** Advances the animations by {@code dtSeconds} toward {@code view}. HIDDEN snaps everything closed. */
    public void advance(View view, float dtSeconds) {
        if (view == View.HIDDEN) {
            openness = 0f;
            slide = 0f;
            return;
        }
        float dt = Math.max(0f, Math.min(dtSeconds, 0.25f));
        float target = view == View.EXPANDED ? 1f : 0f;
        openness += (target - openness) * (1f - (float) Math.exp(-EASE_RATE * dt));
        if (Math.abs(target - openness) < SNAP) {
            openness = target;
        }
        slide *= (float) Math.exp(-SLIDE_RATE * dt);
        if (Math.abs(slide) < 1e-3f) {
            slide = 0f;
        }
    }

    /** 0 = compact only, 1 = panel fully open; already eased. */
    public float openness() {
        return openness;
    }

    /** Slots the carousel is still displaced by; positive while a forward pick slides in from the right. */
    public float slide() {
        return slide;
    }
}
