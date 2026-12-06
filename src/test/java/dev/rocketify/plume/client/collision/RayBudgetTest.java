package dev.rocketify.plume.client.collision;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.Test;

class RayBudgetTest {
    @Test
    void consumesUntilEmpty() {
        RayBudget budget = new RayBudget();
        budget.reset(10);
        assertTrue(budget.tryConsume(5));
        assertTrue(budget.tryConsume(5));
        assertFalse(budget.tryConsume(5));
    }

    @Test
    void zeroBudgetRefuses() {
        RayBudget budget = new RayBudget();
        budget.reset(0);
        assertFalse(budget.tryConsume(1));
        assertFalse(budget.tryConsume(5));
    }

    @Test
    void exactCountPerSecond() {
        for (int r = 1; r <= 20; r++) {
            for (int phase : new int[] {0, 7, 19}) {
                int count = 0;
                for (long t = 100; t < 120; t++) {
                    if (RayBudget.isDue(t, phase, r)) {
                        count++;
                    }
                }
                assertEquals(r, count, "rate " + r + " phase " + phase);
            }
        }
    }

    @Test
    void eightHzGapsAreTwoOrThree() {
        long last = -1;
        for (long t = 0; t < 200; t++) {
            if (RayBudget.isDue(t, 5, 8)) {
                if (last >= 0) {
                    long gap = t - last;
                    assertTrue(gap == 2 || gap == 3, "gap " + gap);
                }
                last = t;
            }
        }
        assertTrue(last >= 0);
    }

    @Test
    void zeroNeverDue() {
        for (long t = 0; t < 100; t++) {
            assertFalse(RayBudget.isDue(t, 3, 0));
            assertFalse(RayBudget.isDue(t, 3, -4));
        }
    }

    @Test
    void rateAboveTwentyIsClamped() {
        for (long t = 0; t < 40; t++) {
            assertTrue(RayBudget.isDue(t, 0, 50));
        }
    }

    @Test
    void phaseInRange() {
        for (long seed = -500; seed < 500; seed++) {
            int p = RayBudget.phase(seed);
            assertTrue(p >= 0 && p < 20, "phase " + p);
        }
        assertTrue(RayBudget.phase(Long.MIN_VALUE) < 20 && RayBudget.phase(Long.MIN_VALUE) >= 0);
        assertTrue(RayBudget.phase(Long.MAX_VALUE) < 20 && RayBudget.phase(Long.MAX_VALUE) >= 0);
    }

    @Test
    void isDueSpreadsPhases() {
        Set<Long> firstTicks = new HashSet<>();
        for (int phase = 0; phase < 4; phase++) {
            for (long t = 0; t < 20; t++) {
                if (RayBudget.isDue(t, phase, 4)) {
                    firstTicks.add(t);
                    break;
                }
            }
        }
        assertTrue(firstTicks.size() > 1);
    }

    @Test
    void shouldCastWhenPendingEvenIfNotDue() {
        int rate = 5;
        int phase = 0;
        long notDue = 1;
        assertFalse(RayBudget.isDue(notDue, phase, rate));
        assertFalse(RayBudget.shouldCast(false, notDue, Long.MIN_VALUE, phase, rate));
        assertTrue(RayBudget.shouldCast(true, notDue, Long.MIN_VALUE, phase, rate));
    }

    @Test
    void shouldCastWhenDue() {
        assertTrue(RayBudget.shouldCast(false, 8, Long.MIN_VALUE, 0, 5));
    }

    @Test
    void shouldCastNeverTwiceForOneGameTime() {
        assertFalse(RayBudget.shouldCast(true, 8, 8, 0, 5));
        assertFalse(RayBudget.shouldCast(false, 8, 8, 0, 5));
    }

    @Test
    void remainingTracksConsumption() {
        RayBudget budget = new RayBudget();
        budget.reset(12);
        assertEquals(12, budget.remaining());
        assertTrue(budget.tryConsume(5));
        assertEquals(7, budget.remaining());
        assertFalse(budget.tryConsume(8));
        assertEquals(7, budget.remaining());
        budget.reset(-3);
        assertEquals(0, budget.remaining());
    }
}
