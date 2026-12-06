package dev.rocketify.plume.client.collision;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class CollisionStatsTest {
    @Test
    void windowClosesOncePerSecond() {
        CollisionStats stats = new CollisionStats();
        for (long t = 100; t < 120; t++) {
            assertFalse(stats.beginTick(t), "tick " + t);
            // A second cluster on the same tick never closes the window.
            assertFalse(stats.beginTick(t), "repeat tick " + t);
        }
        assertTrue(stats.beginTick(120));
        stats.startWindow(120);
        assertFalse(stats.beginTick(121));
    }

    @Test
    void countsCastsRefusalsAndCandidates() {
        CollisionStats stats = new CollisionStats();
        stats.beginTick(1);
        stats.cast(0);
        stats.cast(4);
        stats.cast(2);
        stats.refused();
        stats.refused();
        assertEquals(3, stats.casts());
        assertEquals(2, stats.refusals());
        assertEquals(2.0, stats.meanCandidates(), 1e-9);
        assertEquals(4, stats.maxCandidates());
        stats.startWindow(1);
        assertEquals(0, stats.casts());
        assertEquals(0, stats.refusals());
        assertEquals(0.0, stats.meanCandidates(), 0.0);
        assertEquals(0, stats.maxCandidates());
    }

    @Test
    void pendingIsTheLastCompleteTick() {
        CollisionStats stats = new CollisionStats();
        stats.beginTick(1);
        stats.pending();
        stats.pending();
        stats.beginTick(1);
        stats.pending();
        assertEquals(0, stats.pendingClusters(), "tick 1 is still running");
        stats.beginTick(2);
        assertEquals(3, stats.pendingClusters());
        stats.beginTick(3);
        assertEquals(0, stats.pendingClusters());
    }

    @Test
    void timeGoingBackRestartsTheWindow() {
        CollisionStats stats = new CollisionStats();
        stats.beginTick(1000);
        assertFalse(stats.beginTick(5));
        for (long t = 6; t < 25; t++) {
            assertFalse(stats.beginTick(t), "tick " + t);
        }
        assertTrue(stats.beginTick(25));
    }
}
