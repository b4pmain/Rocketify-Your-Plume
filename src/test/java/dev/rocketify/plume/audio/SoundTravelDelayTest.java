package dev.rocketify.plume.audio;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

class SoundTravelDelayTest {
    /** Runs {@code ticks} updates with a constant input and distance, returning the last output. */
    private static boolean run(SoundTravelDelay d, boolean firing, double distance, int ticks) {
        boolean out = d.output();
        for (int i = 0; i < ticks; i++) {
            out = d.update(firing, () -> distance);
        }
        return out;
    }

    @Test
    void delayTicksIsDistanceOverSpeedOfSound() {
        assertEquals(0, SoundTravelDelay.delayTicks(0));
        assertEquals(0, SoundTravelDelay.delayTicks(-5));
        assertEquals(0, SoundTravelDelay.delayTicks(Double.NaN));
        assertEquals(0, SoundTravelDelay.delayTicks(8));
        assertEquals(20, SoundTravelDelay.delayTicks(343));
        assertEquals(58, SoundTravelDelay.delayTicks(1000)); // 2.92 s
        assertEquals(210, SoundTravelDelay.delayTicks(3600)); // 10.5 s
    }

    @Test
    void burnAlreadyRunningOnFirstSightIsHeardAtOnce() {
        SoundTravelDelay d = new SoundTravelDelay();
        assertTrue(d.update(true, () -> 3000));
    }

    @Test
    void ignitionArrivesAfterTravelTime() {
        SoundTravelDelay d = new SoundTravelDelay();
        run(d, false, 343, 1);
        assertFalse(run(d, true, 343, 20)); // queued at tick 2, due at tick 22
        assertTrue(run(d, true, 343, 1));
    }

    @Test
    void cutoffUsesTheDistanceAtCutoff() {
        SoundTravelDelay d = new SoundTravelDelay();
        run(d, false, 0, 1);
        run(d, true, 0, 5);
        assertTrue(d.output());
        // Flew away during the burn: the cutoff is measured at 686 blocks, so it lands 40 ticks later.
        assertTrue(run(d, false, 686, 40));
        assertFalse(run(d, false, 686, 1));
    }

    @Test
    void distanceIsMeasuredOnlyOnTransitions() {
        SoundTravelDelay d = new SoundTravelDelay();
        AtomicInteger calls = new AtomicInteger();
        d.update(false, () -> { calls.incrementAndGet(); return 100; });
        for (int i = 0; i < 100; i++) {
            boolean firing = i >= 10 && i < 60;
            d.update(firing, () -> { calls.incrementAndGet(); return 100; });
        }
        assertEquals(2, calls.get());
    }

    @Test
    void cutoffNeverOvertakesIgnition() {
        SoundTravelDelay d = new SoundTravelDelay();
        run(d, false, 0, 1);
        d.update(true, () -> 3430); // due in 200 ticks
        d.update(false, () -> 0);   // closer now; would be due at once, but must follow ignition
        assertEquals(2, d.inFlight());
        boolean heard = false;
        for (int i = 0; i < 220; i++) {
            heard |= d.update(false, () -> 0);
        }
        assertTrue(heard, "the short burn is still heard, for at least one tick");
        assertFalse(d.output());
        assertEquals(0, d.inFlight());
    }

    @Test
    void rapidPulsesAreQueuedInOrder() {
        SoundTravelDelay d = new SoundTravelDelay();
        run(d, false, 0, 1);
        StringBuilder in = new StringBuilder();
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < 200; i++) {
            boolean firing = i < 100 && (i / 5) % 2 == 0;
            in.append(firing ? '1' : '0');
            out.append(d.update(firing, () -> 343) ? '1' : '0');
        }
        // At 343 blocks the output is the input shifted by exactly 20 ticks (1 s).
        assertEquals(in.substring(0, 180), out.substring(20, 200));
        assertEquals("00000000000000000000", out.substring(0, 20));
    }

    @Test
    void overloadFoldsInsteadOfGrowing() {
        SoundTravelDelay d = new SoundTravelDelay();
        run(d, false, 0, 1);
        for (int i = 0; i < SoundTravelDelay.MAX_EVENTS * 3; i++) {
            d.update(i % 2 == 0, () -> 100_000);
        }
        assertEquals(SoundTravelDelay.MAX_EVENTS, d.inFlight());
    }

    @Test
    void resetFollowsInputDirectly() {
        SoundTravelDelay d = new SoundTravelDelay();
        run(d, false, 0, 1);
        d.update(true, () -> 3000);
        d.reset(true);
        assertTrue(d.output());
        assertEquals(0, d.inFlight());
        assertTrue(d.update(true, () -> 3000));
    }
}
