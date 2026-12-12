package dev.rocketify.plume.audio;

import java.util.function.DoubleSupplier;

/**
 * Delays one thruster's "audibly firing" signal by the time its sound takes to reach the listener: t = d / 343 m/s.
 * Light is instant, so you see ignition and cutoff at once and hear them later, like a real launch.
 *
 * <p>The delay is applied to the on/off signal CPS's sound controller reads, not to individual clips, so startup,
 * loop and shutdown play exactly as CPS sequences them, only shifted in time. The distance is measured once per
 * transition (ignition, cutoff, going silent), never per tick: two measurements per burn.
 *
 * <pre>
 *   first sight: output = input, no delay (a burn already running when the thruster loads is already arriving)
 *   input flips: measure d, queue (now + round(d / 343 * 20) ticks, new state), kept in order (>= 1 tick apart)
 *   each tick:   events whose time has come set the output
 * </pre>
 * One instance per thruster (see {@link Holder}); ticks are counted by {@link #update} calls, which CPS makes once per
 * client tick, so pauses and time-sync packets never skew it. Pure Java: unit-tested directly.
 */
public final class SoundTravelDelay {
    /** Speed of sound used for the delay, in blocks (metres) per second. */
    public static final double SPEED_OF_SOUND = ThrusterSoundReach.SPEED_OF_SOUND;
    /** Events kept in flight; a faster pulse train than this collapses its newest pulses (rare: RCS at extreme range). */
    static final int MAX_EVENTS = 256;

    /** Implemented on CPS thruster block entities by a mixin, so each thruster carries its own delay line. */
    public interface Holder {
        SoundTravelDelay rocketify$soundDelay();

        /** Existing delay line without allocating one, or null when never created. */
        default SoundTravelDelay rocketify$existingSoundDelay() {
            return rocketify$soundDelay();
        }
    }

    private boolean initialized;
    private boolean input;
    private boolean output;
    private long tick;

    private long[] due = new long[4];
    private boolean[] state = new boolean[4];
    private int head;
    private int count;

    /** Whole ticks sound takes to travel {@code distance} blocks (0 at or below about 8.6 blocks). */
    public static int delayTicks(double distance) {
        if (!(distance > 0)) {
            return 0;
        }
        return (int) Math.round(distance / SPEED_OF_SOUND * 20.0);
    }

    /**
     * Advances one tick and returns the delayed signal.
     *
     * @param firing   whether the thruster is audibly firing right now, at the source
     * @param distance listener distance in blocks; only called when {@code firing} changed
     */
    public boolean update(boolean firing, DoubleSupplier distance) {
        tick++;
        if (!initialized) {
            initialized = true;
            input = firing;
            output = firing;
            return output;
        }
        if (firing != input) {
            input = firing;
            long at = tick + delayTicks(distance.getAsDouble());
            if (count > 0) {
                at = Math.max(at, lastDue() + 1);
            }
            enqueue(at, firing);
        }
        while (count > 0 && due[head] <= tick) {
            output = state[head];
            head = (head + 1) % due.length;
            count--;
        }
        return output;
    }

    /** Drops anything in flight and follows {@code firing} directly (the delay is switched off). */
    public void reset(boolean firing) {
        initialized = true;
        input = firing;
        output = firing;
        head = 0;
        count = 0;
    }

    /** The delayed signal as of the last update. */
    public boolean output() {
        return output;
    }

    /** Transitions still travelling to the listener. */
    public int inFlight() {
        return count;
    }

    private long lastDue() {
        return due[(head + count - 1) % due.length];
    }

    private void enqueue(long at, boolean on) {
        if (count == MAX_EVENTS) {
            // Overloaded: fold the new state into the newest event instead of growing without bound.
            state[(head + count - 1) % due.length] = on;
            return;
        }
        if (count == due.length) {
            long[] d = new long[due.length * 2];
            boolean[] s = new boolean[due.length * 2];
            for (int i = 0; i < count; i++) {
                d[i] = due[(head + i) % due.length];
                s[i] = state[(head + i) % due.length];
            }
            due = d;
            state = s;
            head = 0;
        }
        int tail = (head + count) % due.length;
        due[tail] = at;
        state[tail] = on;
        count++;
    }
}
