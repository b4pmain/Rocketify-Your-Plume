package dev.rocketify.plume.client.picker;

import java.util.function.BiFunction;
import org.jetbrains.annotations.Nullable;

/**
 * The selection half of an Alt+scroll picker, free of Minecraft types so it is unit-tested directly.
 *
 * <p>The tool's stack is the truth, but the server only echoes a pick back a few ticks later. Until then the picker
 * shows, and keeps cycling from, the value just picked:
 * <pre>
 *   SYNCED --pick--> AWAITING_ECHO --stack catches up, or PENDING_MS passes--> SYNCED
 *                    AWAITING_ECHO --pick--> AWAITING_ECHO (newer pick, timer restarts)
 * </pre>
 * The timeout keeps a dropped packet or refused pick from freezing the display.
 */
public final class PickerSession<T> {
    public enum Echo {
        /** Showing the stack's value. */
        SYNCED,
        /** Showing a pick the server has not echoed yet. */
        AWAITING_ECHO
    }

    @Nullable
    private T pending;
    private long pendingSetMs;

    /** The value to show and cycle from: the pending pick while it is fresh and unechoed, else {@code stored}. */
    public T shown(T stored, long nowMs) {
        if (pending != null && !PickerInput.pendingActive(stored, pending, nowMs - pendingSetMs)) {
            pending = null;
        }
        return pending != null ? pending : stored;
    }

    public Echo echo(T stored, long nowMs) {
        shown(stored, nowMs);
        return pending == null ? Echo.SYNCED : Echo.AWAITING_ECHO;
    }

    /** Moves {@code steps} from what is shown, records the result as pending and returns it. */
    public T pick(T stored, int steps, long nowMs, BiFunction<T, Integer, T> cycle) {
        T next = cycle.apply(shown(stored, nowMs), steps);
        pending = next;
        pendingSetMs = nowMs;
        return next;
    }

    /** Drops any pending pick (e.g. when the picker hides or the player switches hotbar slots). */
    public void clear() {
        pending = null;
    }
}
