package dev.rocketify.plume.client.cluster;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.rocketify.plume.style.PlumeStyle;
import org.junit.jupiter.api.Test;

class PlumeClusterCollisionTest {
    private static final class StubSource implements PlumeSource {
        private final long key;

        StubSource(long key) {
            this.key = key;
        }

        @Override public boolean alive() { return true; }
        @Override public boolean active() { return true; }
        @Override public Object frame() { return this; }
        @Override public long sortKey() { return key; }
        @Override public double nx() { return 0; }
        @Override public double ny() { return 0; }
        @Override public double nz() { return 0; }
        @Override public double dx() { return 0; }
        @Override public double dy() { return -1; }
        @Override public double dz() { return 0; }
        @Override public double wx() { return 0; }
        @Override public double wy() { return 0; }
        @Override public double wz() { return 0; }
        @Override public double wdx() { return 0; }
        @Override public double wdy() { return -1; }
        @Override public double wdz() { return 0; }
        @Override public int width() { return 1; }
        @Override public float power() { return 1; }
        @Override public PlumeStyle style() { return PlumeStyle.PLASMA; }
    }

    @Test
    void leaderChangeResetsAndArmsImmediateRecast() {
        PlumeCluster c = new PlumeCluster();
        StubSource first = new StubSource(1);
        c.leader = first;
        assertTrue(c.syncCollisionLeader());
        c.hasResult = true;
        c.hit = true;
        c.cutTarget = 6;
        c.lastRayTime = 40;
        c.rayPending = false;
        c.lastHitTarget = new Object();

        StubSource second = new StubSource(2);
        c.leader = second;
        assertTrue(c.syncCollisionLeader());
        assertSame(second, c.collisionLeader);
        assertFalse(c.hasResult);
        assertFalse(c.hit);
        assertEquals(Long.MIN_VALUE, c.lastRayTime);
        assertNull(c.lastHitTarget);
        assertTrue(c.rayPending, "a reset must request a cast on the next budget-permitting tick");
    }

    @Test
    void sameLeaderKeepsState() {
        PlumeCluster c = new PlumeCluster();
        c.leader = new StubSource(1);
        c.syncCollisionLeader();
        c.hasResult = true;
        c.hit = true;
        c.rayPending = false;

        assertFalse(c.syncCollisionLeader());
        assertTrue(c.hasResult);
        assertTrue(c.hit);
        assertFalse(c.rayPending);
    }
}
