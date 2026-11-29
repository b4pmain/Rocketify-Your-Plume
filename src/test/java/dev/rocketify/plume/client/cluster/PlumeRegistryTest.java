package dev.rocketify.plume.client.cluster;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.rocketify.plume.style.PlumeStyle;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class PlumeRegistryTest {
    private static final double RADIUS = 1.0;
    private static final double ANGLE = 10.0;
    private static final int REBUILD_TICKS = 10;
    private static final double WIDTH_SCALE = 1.5;
    private static final Object FRAME = new Object();

    /** A mutable test source; tests flip {@code alive} and {@code active}. */
    private static final class FakeSource implements PlumeSource {
        final Object frame;
        final long key;
        final double x;
        final double z;
        final PlumeStyle style;
        boolean alive = true;
        boolean active = true;

        FakeSource(Object frame, long key, double x, double z, PlumeStyle style) {
            this.frame = frame;
            this.key = key;
            this.x = x;
            this.z = z;
            this.style = style;
        }

        FakeSource(long key, double x, double z) {
            this(FRAME, key, x, z, PlumeStyle.PLASMA);
        }

        @Override public boolean alive() { return alive; }
        @Override public boolean active() { return active; }
        @Override public Object frame() { return frame; }
        @Override public long sortKey() { return key; }
        @Override public double nx() { return x; }
        @Override public double ny() { return 0; }
        @Override public double nz() { return z; }
        @Override public double dx() { return 0; }
        @Override public double dy() { return -1; }
        @Override public double dz() { return 0; }
        @Override public int width() { return 1; }
        @Override public float power() { return 1f; }
        @Override public PlumeStyle style() { return style; }
    }

    private static PlumeRegistry registry() {
        return new PlumeRegistry(() -> RADIUS, () -> ANGLE, () -> REBUILD_TICKS, () -> WIDTH_SCALE, (c, t) -> { });
    }

    /** Sources at x/z (0,0), (1,0), (0,1), (1,1) with keys 4, 3, 2, 1. */
    private static FakeSource[] twoByTwo(PlumeRegistry registry, PlumeStyle... styles) {
        double[][] xz = {{0, 0}, {1, 0}, {0, 1}, {1, 1}};
        FakeSource[] sources = new FakeSource[4];
        for (int i = 0; i < 4; i++) {
            PlumeStyle style = styles.length > i ? styles[i] : PlumeStyle.PLASMA;
            sources[i] = new FakeSource(FRAME, 4 - i, xz[i][0], xz[i][1], style);
            registry.add(sources[i]);
        }
        return sources;
    }

    @Test
    void prunesDeadSources() {
        PlumeRegistry registry = registry();
        FakeSource s = new FakeSource(1, 0, 0);
        registry.add(s);
        registry.tick(1);
        assertEquals(1, registry.trackedCount());
        s.alive = false;
        registry.tick(2);
        assertEquals(0, registry.trackedCount());
        assertNull(registry.clusterFor(s));
    }

    @Test
    void inactiveSourceNotClustered() {
        PlumeRegistry registry = registry();
        FakeSource s = new FakeSource(1, 0, 0);
        s.active = false;
        registry.add(s);
        registry.tick(1);
        assertNull(registry.clusterFor(s));
        assertEquals(0, registry.trackedCount());
    }

    @Test
    void leaderReassignedWhenLeaderDies() {
        PlumeRegistry registry = registry();
        FakeSource[] s = twoByTwo(registry);
        registry.tick(1);
        FakeSource lowest = s[3];
        assertTrue(registry.isLeader(lowest));
        assertFalse(registry.isLeader(s[2]));

        lowest.alive = false;
        registry.tick(2);
        assertTrue(registry.isLeader(s[2]));
        assertSame(s[2], registry.clusterFor(s[0]).leader);
        assertEquals(3, registry.clusterFor(s[0]).count);
    }

    @Test
    void separateFramesNeverMerge() {
        PlumeRegistry registry = registry();
        FakeSource a = new FakeSource(new Object(), 1, 0, 0, PlumeStyle.PLASMA);
        FakeSource b = new FakeSource(new Object(), 2, 1, 0, PlumeStyle.PLASMA);
        registry.add(a);
        registry.add(b);
        registry.tick(1);
        assertNotNull(registry.clusterFor(a));
        assertNotNull(registry.clusterFor(b));
        assertNotSame(registry.clusterFor(a), registry.clusterFor(b));
        assertTrue(registry.isLeader(a));
        assertTrue(registry.isLeader(b));
    }

    @Test
    void clusterParams() {
        PlumeRegistry registry = registry();
        FakeSource[] s = twoByTwo(registry, PlumeStyle.RCS, PlumeStyle.PLASMA, PlumeStyle.PLASMA, PlumeStyle.PLASMA);
        registry.tick(1);
        PlumeCluster c = registry.clusterFor(s[0]);
        assertNotNull(c);
        for (FakeSource source : s) {
            assertSame(c, registry.clusterFor(source));
        }
        assertEquals(4, c.count);
        assertEquals(4.0, c.engineEquivalent, 1e-9);
        assertEquals(PlumeStyle.PLASMA, c.style);
        assertEquals(1f, c.power, 1e-6f);
        assertEquals((Math.sqrt(0.5) + 0.4) * WIDTH_SCALE, c.baseRadius, 1e-9);
        assertEquals(0.5, c.cx, 1e-9);
        assertEquals(0.0, c.cy, 1e-9);
        assertEquals(0.5, c.cz, 1e-9);
        assertEquals(0.0, c.ax, 1e-9);
        assertEquals(-1.0, c.ay, 1e-9);
        assertEquals(0.0, c.az, 1e-9);
    }

    @Test
    void singleMemberRadiusIgnoresScale() {
        PlumeRegistry registry = registry();
        FakeSource s = new FakeSource(1, 0, 0);
        registry.add(s);
        registry.tick(1);
        assertEquals(0.4, registry.clusterFor(s).baseRadius, 1e-9);
        assertEquals(1, registry.clusterFor(s).count);
    }

    @Test
    void styleTieGoesToLeader() {
        PlumeRegistry registry = registry();
        // Keys 4, 3, 2, 1: the leader (key 1) is the fourth source, styled RCS; two RCS against two PLASMA.
        FakeSource[] s = twoByTwo(registry, PlumeStyle.PLASMA, PlumeStyle.PLASMA, PlumeStyle.RCS, PlumeStyle.RCS);
        registry.tick(1);
        assertEquals(PlumeStyle.RCS, registry.clusterFor(s[0]).style);
    }

    @Test
    void hookRunsForEveryClusterEachTick() {
        List<PlumeCluster> seen = new ArrayList<>();
        PlumeRegistry registry = new PlumeRegistry(() -> RADIUS, () -> ANGLE, () -> REBUILD_TICKS, () -> WIDTH_SCALE,
                (c, t) -> seen.add(c));
        registry.add(new FakeSource(1, 0, 0));
        registry.add(new FakeSource(2, 5, 0));
        registry.tick(1);
        assertEquals(2, seen.size());
        seen.clear();
        registry.tick(2);
        assertEquals(2, seen.size());
    }

    @Test
    void newSourceHasNoClusterUntilTick() {
        PlumeRegistry registry = registry();
        FakeSource s = new FakeSource(1, 0, 0);
        registry.add(s);
        assertNull(registry.clusterFor(s));
        assertFalse(registry.isLeader(s));
        registry.tick(3);
        assertNotNull(registry.clusterFor(s));
    }

    @Test
    void clearEmptiesEverything() {
        PlumeRegistry registry = registry();
        FakeSource[] s = twoByTwo(registry);
        registry.tick(1);
        registry.clear();
        assertEquals(0, registry.trackedCount());
        assertNull(registry.clusterFor(s[0]));
        assertFalse(registry.isLeader(s[3]));
    }
}
