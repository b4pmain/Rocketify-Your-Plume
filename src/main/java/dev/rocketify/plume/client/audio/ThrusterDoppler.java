package dev.rocketify.plume.client.audio;

import dev.rocketify.plume.audio.ThrusterSoundReach;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * Per-thruster Doppler state, shared by all of a thruster's sound instances (startup, loop, shutdown) so the pitch
 * does not jump back to 1.0 at each clip change. It is updated at most once per client tick: radial velocity comes
 * from the change in listener distance per tick and is smoothed so Sable position jitter does not warble the pitch.
 * The cost is one map lookup and a few multiplications per sound per tick.
 */
public final class ThrusterDoppler {
    /** Smoothing weight of the newest velocity sample (exponential moving average). */
    static final double SMOOTHING = 0.3;
    /** A distance change bigger than this in one tick is a teleport or chunk reload, not motion. */
    static final double MAX_STEP_BLOCKS = 40.0;

    private static final Map<Object, State> STATES = new WeakHashMap<>();

    private ThrusterDoppler() {
    }

    /** Pitch for {@code owner}'s sounds at {@code distance} blocks from the listener on client tick {@code tick}. */
    public static float pitch(Object owner, double distance, long tick) {
        return STATES.computeIfAbsent(owner, k -> new State()).update(distance, tick);
    }

    static final class State {
        private long tick = Long.MIN_VALUE;
        private double prevDistance;
        private double velocity;
        private float pitch = 1f;

        float update(double distance, long now) {
            if (now == tick) {
                return pitch;
            }
            if (now == tick + 1) {
                double step = distance - prevDistance;
                if (Math.abs(step) > MAX_STEP_BLOCKS) {
                    velocity = 0;
                } else {
                    velocity += (step * 20.0 - velocity) * SMOOTHING;
                }
            } else {
                velocity = 0;
            }
            tick = now;
            prevDistance = distance;
            pitch = ThrusterSoundReach.dopplerPitch(velocity);
            return pitch;
        }
    }
}
