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
    void intervalFor() {
        assertEquals(4, RayBudget.intervalFor(5));
        assertEquals(1, RayBudget.intervalFor(20));
        assertEquals(-1, RayBudget.intervalFor(0));
        assertEquals(7, RayBudget.intervalFor(3));
    }

    @Test
    void isDueSpreadsPhases() {
        int interval = 4;
        Set<Long> firstTicks = new HashSet<>();
        for (int phase = 0; phase < 4; phase++) {
            long first = -1;
            for (long t = 0; t < interval; t++) {
                if (RayBudget.isDue(t, phase, interval)) {
                    first = t;
                    break;
                }
            }
            assertTrue(first >= 0, "phase " + phase + " never fired");
            firstTicks.add(first);
        }
        assertEquals(4, firstTicks.size());
    }

    @Test
    void phaseIsNonNegative() {
        for (long key = -1000; key < 1000; key++) {
            assertTrue(RayBudget.phase(key) >= 0);
        }
        assertTrue(RayBudget.phase(Long.MIN_VALUE) >= 0);
        assertTrue(RayBudget.phase(Long.MAX_VALUE) >= 0);
    }

    @Test
    void shouldCastWhenPendingEvenIfNotDue() {
        int interval = 4;
        int phase = 0;
        long notDue = 1;
        assertFalse(RayBudget.isDue(notDue, phase, interval));
        assertFalse(RayBudget.shouldCast(false, notDue, Long.MIN_VALUE, phase, interval));
        assertTrue(RayBudget.shouldCast(true, notDue, Long.MIN_VALUE, phase, interval));
    }

    @Test
    void shouldCastWhenDue() {
        assertTrue(RayBudget.shouldCast(false, 8, Long.MIN_VALUE, 0, 4));
    }

    @Test
    void shouldCastNeverTwiceForOneGameTime() {
        assertFalse(RayBudget.shouldCast(true, 8, 8, 0, 4));
        assertFalse(RayBudget.shouldCast(false, 8, 8, 0, 4));
    }
}
