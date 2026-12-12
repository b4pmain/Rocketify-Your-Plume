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
    private static final double LENGTH = 20.0;

    /**
     * A test frame: local coordinates are world coordinates minus {@code (ox, oy, oz)}, then rotated by
     * {@code -angleDeg} about Z. Stands in for a sublevel's pose.
     */
    private record FakeFrame(double ox, double oy, double oz, double angleDeg) {
        static final FakeFrame IDENTITY = new FakeFrame(0, 0, 0, 0);

        double localX(double x, double y) {
            double a = Math.toRadians(angleDeg);
            return x * Math.cos(a) + y * Math.sin(a);
        }

        double localY(double x, double y) {
            double a = Math.toRadians(angleDeg);
            return -x * Math.sin(a) + y * Math.cos(a);
        }
    }

    /**
     * A mutable test source with world-space values; its frame-local values are derived from its {@link FakeFrame}.
     * Tests flip {@code alive} and {@code active} and move it by writing the world fields.
     */
    private static final class FakeSource implements PlumeSource {
        final FakeFrame frame;
        long key;
        PlumeStyle style;
        double wx;
        double wy;
        double wz;
        double wdx;
        double wdy = -1;
        double wdz;
        boolean alive = true;
        boolean active = true;
        float power = 1f;

        FakeSource(FakeFrame frame, long key, double wx, double wz, PlumeStyle style) {
            this.frame = frame;
            this.key = key;
            this.wx = wx;
            this.wz = wz;
            this.style = style;
        }

        FakeSource(long key, double x, double z) {
            this(FakeFrame.IDENTITY, key, x, z, PlumeStyle.PLASMA);
        }

        /** Points the world exhaust direction {@code deg} from straight down, tilted toward +X. */
        FakeSource tilt(double deg) {
            double a = Math.toRadians(deg);
            wdx = Math.sin(a);
            wdy = -Math.cos(a);
            wdz = 0;
            return this;
        }

        @Override public boolean alive() { return alive; }
        @Override public boolean active() { return active; }
        @Override public Object frame() { return frame; }
        @Override public long sortKey() { return key; }
        @Override public double nx() { return frame.localX(wx - frame.ox(), wy - frame.oy()); }
        @Override public double ny() { return frame.localY(wx - frame.ox(), wy - frame.oy()); }
        @Override public double nz() { return wz - frame.oz(); }
        @Override public double dx() { return frame.localX(wdx, wdy); }
        @Override public double dy() { return frame.localY(wdx, wdy); }
        @Override public double dz() { return wdz; }
        @Override public double wx() { return wx; }
        @Override public double wy() { return wy; }
        @Override public double wz() { return wz; }
        @Override public double wdx() { return wdx; }
        @Override public double wdy() { return wdy; }
        @Override public double wdz() { return wdz; }
        @Override public int width() { return 1; }
        @Override public float power() { return power; }
        @Override public PlumeStyle style() { return style; }
    }

    private static final int FADE_TICKS = 10;

    private static PlumeRegistry registry() {
        return registry(FADE_TICKS);
    }

    private static PlumeRegistry registry(int fadeTicks) {
        return new PlumeRegistry(() -> RADIUS, () -> ANGLE, () -> REBUILD_TICKS, () -> WIDTH_SCALE, c -> LENGTH,
                () -> fadeTicks, (c, t) -> { });
    }

    /**
     * Two sources on different frames, 0.5 m apart in world space and {@code angleDeg} apart in direction. Frame B
     * is far away and rotated by {@code angleDeg}, so both sources share the same local direction and their local
     * positions are thousands of metres apart: only world-space grouping can merge them.
     */
    private static FakeSource[] acrossFrames(PlumeRegistry registry, double angleDeg) {
        FakeFrame frameA = new FakeFrame(10_000, 64, 0, 0);
        FakeFrame frameB = new FakeFrame(-20_000, 0, 5_000, angleDeg);
        FakeSource a = new FakeSource(frameA, 1, 0, 0, PlumeStyle.PLASMA);
        FakeSource b = new FakeSource(frameB, 2, 0.5, 0, PlumeStyle.PLASMA).tilt(angleDeg);
        registry.add(a);
        registry.add(b);
        return new FakeSource[] {a, b};
    }

    /** Sources at x/z (0,0), (1,0), (0,1), (1,1) with keys 4, 3, 2, 1. */
    private static FakeSource[] twoByTwo(PlumeRegistry registry, PlumeStyle... styles) {
        double[][] xz = {{0, 0}, {1, 0}, {0, 1}, {1, 1}};
        FakeSource[] sources = new FakeSource[4];
        for (int i = 0; i < 4; i++) {
            PlumeStyle style = styles.length > i ? styles[i] : PlumeStyle.PLASMA;
            sources[i] = new FakeSource(FakeFrame.IDENTITY, 4 - i, xz[i][0], xz[i][1], style);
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
    void highestPriorityWinsOverLeader() {
        PlumeRegistry registry = registry();
        // Keys 4, 3, 2, 1: the leader (key 1) is RCS, but PLASMA has higher merge priority.
        FakeSource[] s = twoByTwo(registry, PlumeStyle.PLASMA, PlumeStyle.PLASMA, PlumeStyle.RCS, PlumeStyle.RCS);
        registry.tick(1);
        assertEquals(PlumeStyle.PLASMA, registry.clusterFor(s[0]).style);
    }

    @Test
    void hookRunsForEveryClusterEachTick() {
        List<PlumeCluster> seen = new ArrayList<>();
        PlumeRegistry registry = new PlumeRegistry(() -> RADIUS, () -> ANGLE, () -> REBUILD_TICKS, () -> WIDTH_SCALE,
                c -> LENGTH, () -> FADE_TICKS, (c, t) -> seen.add(c));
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

    @Test
    void mergesAcrossFrames() {
        PlumeRegistry registry = registry();
        FakeSource[] s = acrossFrames(registry, 9);
        registry.tick(1);
        PlumeCluster c = registry.clusterFor(s[0]);
        assertNotNull(c);
        assertSame(c, registry.clusterFor(s[1]));
        assertEquals(2, c.count);
        assertTrue(registry.isLeader(s[0]));
    }

    @Test
    void angleLimit() {
        PlumeRegistry registry = registry();
        FakeSource[] s = acrossFrames(registry, 11);
        registry.tick(1);
        assertNotNull(registry.clusterFor(s[0]));
        assertNotNull(registry.clusterFor(s[1]));
        assertNotSame(registry.clusterFor(s[0]), registry.clusterFor(s[1]));
        assertTrue(registry.isLeader(s[0]));
        assertTrue(registry.isLeader(s[1]));
    }

    @Test
    void centroidIsWorldSpace() {
        PlumeRegistry registry = registry();
        FakeSource[] s = acrossFrames(registry, 9);
        registry.tick(1);
        PlumeCluster c = registry.clusterFor(s[0]);
        assertEquals((s[0].wx + s[1].wx) / 2, c.cx, 1e-9);
        assertEquals(0.0, c.cy, 1e-9);
        assertEquals(0.0, c.cz, 1e-9);
        // The axis is the normalized mean of the world directions: halfway between 0 and 9 degrees.
        double half = Math.toRadians(4.5);
        assertEquals(Math.sin(half), c.ax, 1e-9);
        assertEquals(-Math.cos(half), c.ay, 1e-9);
        assertEquals(0.0, c.az, 1e-9);
    }

    @Test
    void clusterSplitsWhenFramesSeparate() {
        PlumeRegistry registry = registry();
        FakeSource[] s = acrossFrames(registry, 9);
        registry.tick(1);
        PlumeCluster c = registry.clusterFor(s[0]);
        assertSame(c, registry.clusterFor(s[1]));

        // Tick 2 is not a rebuild tick: membership holds, but the centroid follows the moved source at once.
        s[1].wx += 10;
        registry.tick(2);
        assertSame(c, registry.clusterFor(s[1]));
        assertEquals((0 + 10.5) / 2, c.cx, 1e-9);

        registry.tick(REBUILD_TICKS);
        assertNotSame(registry.clusterFor(s[0]), registry.clusterFor(s[1]));
        assertEquals(0.0, registry.clusterFor(s[0]).cx, 1e-9);
        assertEquals(10.5, registry.clusterFor(s[1]).cx, 1e-9);
    }

    @Test
    void clusterListsItsMembers() {
        PlumeRegistry registry = registry();
        FakeSource[] s = twoByTwo(registry);
        FakeSource far = new FakeSource(9, 50, 50);
        registry.add(far);
        registry.tick(1);

        PlumeCluster c = registry.clusterFor(s[0]);
        assertEquals(4, c.count);
        List<PlumeSource> members = new ArrayList<>();
        for (int i = 0; i < c.count; i++) {
            members.add(c.member(i));
        }
        assertTrue(members.containsAll(List.of(s)));
        assertFalse(members.contains(far));

        // Membership is refilled every tick: a dead member leaves the list.
        s[2].alive = false;
        registry.tick(2);
        c = registry.clusterFor(s[0]);
        assertEquals(3, c.count);
        for (int i = 0; i < c.count; i++) {
            assertNotSame(s[2], c.member(i));
        }
    }

    @Test
    void deadMemberDropsFromCluster() {
        PlumeRegistry registry = registry();
        FakeSource leader = new FakeSource(new FakeFrame(100, 0, 0, 0), 1, 0, 0, PlumeStyle.PLASMA);
        FakeSource middle = new FakeSource(new FakeFrame(-300, 0, 0, 0), 2, 0.5, 0, PlumeStyle.PLASMA);
        FakeSource last = new FakeSource(new FakeFrame(0, 0, 900, 0), 3, 0, 0.5, PlumeStyle.PLASMA);
        registry.add(leader);
        registry.add(middle);
        registry.add(last);
        registry.tick(1);
        assertEquals(3, registry.clusterFor(leader).count);

        middle.alive = false;
        registry.tick(2);
        assertNull(registry.clusterFor(middle));
        assertEquals(2, registry.clusterFor(leader).count);
        assertSame(registry.clusterFor(leader), registry.clusterFor(last));
        assertTrue(registry.isLeader(leader));

        leader.alive = false;
        registry.tick(3);
        assertNull(registry.clusterFor(leader));
        assertEquals(1, registry.clusterFor(last).count);
        assertTrue(registry.isLeader(last));
        assertEquals(0.0, registry.clusterFor(last).cx, 1e-9);
        assertEquals(0.5, registry.clusterFor(last).cz, 1e-9);
    }

    @Test
    void reachIsLeaderOffsetPlusLength() {
        PlumeRegistry registry = registry();
        FakeSource[] s = acrossFrames(registry, 9);
        registry.tick(1);
        // The leader sits at x = 0, the centroid at x = 0.25.
        assertEquals(0.25 + LENGTH, registry.clusterFor(s[0]).reach, 1e-9);
    }

    @Test
    void previousCentroidAndAxisLagOneTick() {
        PlumeRegistry registry = registry();
        FakeSource[] s = acrossFrames(registry, 9);
        registry.tick(1);
        PlumeCluster c = registry.clusterFor(s[0]);
        // A source's first sample has no history, so the previous values equal the current ones.
        assertEquals(c.cx, c.prevCx, 1e-9);
        assertEquals(c.ax, c.prevAx, 1e-9);

        double cx = c.cx;
        double ax = c.ax;
        double ay = c.ay;
        s[1].wx += 1;
        s[1].tilt(0);
        registry.tick(2);
        assertEquals(cx + 0.5, c.cx, 1e-9);
        assertEquals(cx, c.prevCx, 1e-9);
        assertEquals(0.0, c.ax, 1e-9);
        assertEquals(ax, c.prevAx, 1e-9);
        assertEquals(ay, c.prevAy, 1e-9);
    }

    @Test
    void fadeHoldsThenDrops() {
        PlumeRegistry registry = registry();
        FakeSource s = new FakeSource(1, 0, 0);
        registry.add(s);
        registry.tick(1);
        s.active = false;
        // Tick 2 is the first tick the source is seen inactive: the fade starts at full power.
        registry.tick(2);
        assertEquals(1f, registry.clusterFor(s).power, 1e-6f);
        s.power = 0f; // a real thruster reports nothing once off; the held power is used instead
        for (int k = 1; k <= 9; k++) {
            registry.tick(2 + k);
            PlumeCluster c = registry.clusterFor(s);
            assertNotNull(c, "cluster at fade tick " + k);
            assertEquals((FADE_TICKS - k) / (float) FADE_TICKS, c.power, 1e-6f);
            assertEquals(c.power, c.fade, 1e-6f);
        }
        registry.tick(12);
        assertNull(registry.clusterFor(s));
        assertEquals(0, registry.trackedCount());
    }

    @Test
    void lifecycleWalksWaitingActiveFadingGone() {
        PlumeRegistry registry = registry();
        FakeSource s = new FakeSource(1, 0, 0);
        s.active = false;
        registry.add(s);
        assertEquals(PlumeRegistry.Lifecycle.WAITING, registry.lifecycleOf(s));
        s.active = true;
        registry.tick(1);
        assertEquals(PlumeRegistry.Lifecycle.ACTIVE, registry.lifecycleOf(s));
        s.active = false;
        registry.tick(2);
        assertEquals(PlumeRegistry.Lifecycle.FADING, registry.lifecycleOf(s));
        s.active = true;
        registry.tick(3);
        assertEquals(PlumeRegistry.Lifecycle.ACTIVE, registry.lifecycleOf(s));
        s.active = false;
        for (long t = 4; t < 4 + FADE_TICKS + 1; t++) {
            registry.tick(t);
        }
        assertNull(registry.lifecycleOf(s));
    }

    @Test
    void waitingSourceThatStaysInactiveIsDroppedWithoutFade() {
        PlumeRegistry registry = registry();
        FakeSource s = new FakeSource(1, 0, 0);
        s.active = false;
        registry.add(s);
        registry.tick(1);
        assertNull(registry.lifecycleOf(s));
        assertEquals(0, registry.trackedCount());
    }

    @Test
    void fadeResumesWithoutJump() {
        PlumeRegistry registry = registry();
        FakeSource s = new FakeSource(1, 0, 0);
        registry.add(s);
        registry.tick(1);
        s.active = false;
        float previous = 1f;
        for (int t = 2; t <= 5; t++) {
            registry.tick(t);
            previous = registry.clusterFor(s).power;
        }
        assertTrue(previous < 1f);
        s.active = true;
        registry.tick(6);
        assertTrue(registry.clusterFor(s).power >= previous);
        assertEquals(1f, registry.clusterFor(s).fade, 1e-6f);
        // A later outage fades from the start again rather than from the stale remaining count.
        s.active = false;
        registry.tick(7);
        assertEquals(1f, registry.clusterFor(s).power, 1e-6f);
    }

    @Test
    void styleNoneDropsWithoutHold() {
        PlumeRegistry registry = registry();
        FakeSource s = new FakeSource(1, 0, 0);
        registry.add(s);
        registry.tick(1);
        s.style = PlumeStyle.NONE;
        s.active = false;
        registry.tick(2);
        assertNull(registry.clusterFor(s));
        assertEquals(0, registry.trackedCount());
    }

    @Test
    void styleNoneDropsEvenWhileStillActive() {
        PlumeRegistry registry = registry();
        FakeSource s = new FakeSource(1, 0, 0);
        registry.add(s);
        registry.tick(1);
        s.style = PlumeStyle.NONE;
        registry.tick(2);
        assertEquals(0, registry.trackedCount());
    }

    @Test
    void zeroFadeTicksPrunesImmediately() {
        PlumeRegistry registry = registry(0);
        FakeSource s = new FakeSource(1, 0, 0);
        registry.add(s);
        registry.tick(1);
        s.active = false;
        registry.tick(2);
        assertNull(registry.clusterFor(s));
        assertEquals(0, registry.trackedCount());
    }

    @Test
    void deadFadingSourceIsPruned() {
        PlumeRegistry registry = registry();
        FakeSource s = new FakeSource(1, 0, 0);
        registry.add(s);
        registry.tick(1);
        s.active = false;
        registry.tick(2);
        s.alive = false;
        registry.tick(3);
        assertEquals(0, registry.trackedCount());
    }

    @Test
    void nanPowerFadesAsZero() {
        PlumeRegistry registry = registry();
        FakeSource s = new FakeSource(1, 0, 0);
        s.power = Float.NaN;
        registry.add(s);
        registry.tick(1);
        assertEquals(0f, registry.clusterFor(s).power, 0f);
        s.active = false;
        registry.tick(2);
        assertEquals(0f, registry.clusterFor(s).power, 0f);
    }

    @Test
    void fadingLeaderKeepsActiveMemberAlive() {
        PlumeRegistry registry = registry();
        FakeSource[] s = twoByTwo(registry);
        registry.tick(1);
        FakeSource leader = s[3];
        leader.active = false;
        registry.tick(2);
        registry.tick(3);
        PlumeCluster c = registry.clusterFor(s[0]);
        assertEquals(4, c.count);
        assertSame(leader, c.leader);
        assertEquals((3 + 0.9f) / 4, c.power, 1e-6f);
        assertEquals((3 + 0.9f) / 4, c.fade, 1e-6f);
    }

    @Test
    void leaderChangeInheritsDrawnState() {
        PlumeRegistry registry = registry();
        FakeSource[] s = twoByTwo(registry);
        registry.tick(1);
        PlumeCluster c = registry.clusterFor(s[0]);
        assertSame(s[3], c.leader);
        c.drawnLength = 15f;
        c.drawnBrightness = 0.7f;
        c.lastFrameNanos = 123L;

        // Make s[0] the lowest key; the next rebuild tick regroups with a different leader.
        s[0].key = 0;
        registry.tick(REBUILD_TICKS);
        PlumeCluster after = registry.clusterFor(s[0]);
        assertSame(s[0], after.leader);
        assertEquals(15f, after.drawnLength, 0f);
        assertEquals(0.7f, after.drawnBrightness, 0f);
        assertEquals(123L, after.lastFrameNanos);
    }

    @Test
    void drawnStateSurvivesTicksWithSameLeader() {
        PlumeRegistry registry = registry();
        FakeSource s = new FakeSource(1, 0, 0);
        registry.add(s);
        registry.tick(1);
        registry.clusterFor(s).drawnLength = 6f;
        registry.tick(2);
        registry.tick(REBUILD_TICKS);
        assertEquals(6f, registry.clusterFor(s).drawnLength, 0f);
    }

    @Test
    void lastLodSurvivesTicksAndRebuild() {
        PlumeRegistry registry = registry();
        FakeSource[] s = twoByTwo(registry);
        registry.tick(1);
        PlumeCluster c = registry.clusterFor(s[0]);
        assertEquals(-1, c.lastLod);
        c.lastLod = 1;
        registry.tick(2);
        registry.tick(3);
        assertEquals(1, registry.clusterFor(s[0]).lastLod);
        // A rebuild with the same leader keeps it too.
        registry.tick(REBUILD_TICKS);
        assertSame(s[3], registry.clusterFor(s[0]).leader);
        assertEquals(1, registry.clusterFor(s[0]).lastLod);
    }

    @Test
    void splitInheritsFromLeadersPreviousCluster() {
        PlumeRegistry registry = registry();
        FakeSource[] s = acrossFrames(registry, 9);
        registry.tick(1);
        registry.clusterFor(s[0]).drawnLength = 12f;
        s[1].wx += 10;
        registry.tick(REBUILD_TICKS);
        assertEquals(12f, registry.clusterFor(s[0]).drawnLength, 0f);
        // s[1] leads its own new cluster, but was a member of the old one, so it starts from that state.
        assertEquals(12f, registry.clusterFor(s[1]).drawnLength, 0f);
    }

    @Test
    void newClusterStartsAtZero() {
        PlumeRegistry registry = registry();
        FakeSource a = new FakeSource(1, 0, 0);
        registry.add(a);
        registry.tick(1);
        registry.clusterFor(a).drawnLength = 9f;
        FakeSource b = new FakeSource(2, 50, 0);
        registry.add(b);
        registry.tick(2);
        assertEquals(9f, registry.clusterFor(a).drawnLength, 0f);
        assertEquals(0f, registry.clusterFor(b).drawnLength, 0f);
        assertEquals(0f, registry.clusterFor(b).drawnBrightness, 0f);
    }

    private static double bendMagnitude(PlumeCluster c) {
        return Math.sqrt(c.bendTx * c.bendTx + c.bendTy * c.bendTy + c.bendTz * c.bendTz);
    }

    @Test
    void sidewaysMotionBends() {
        PlumeRegistry registry = registry();
        FakeSource s = new FakeSource(1, 0, 0);
        registry.add(s);
        registry.tick(1);
        s.wx += 5;
        registry.tick(2);
        PlumeCluster c = registry.clusterFor(s);
        assertEquals(-1.0, c.bendTx, 1e-9);
        assertEquals(0.0, c.bendTy, 1e-9);
        assertEquals(0.0, c.bendTz, 1e-9);
    }

    @Test
    void axialMotionDoesNotBend() {
        PlumeRegistry registry = registry();
        FakeSource s = new FakeSource(1, 0, 0);
        registry.add(s);
        registry.tick(1);
        s.wy -= 5;
        registry.tick(2);
        assertTrue(bendMagnitude(registry.clusterFor(s)) < 1e-9);
    }

    @Test
    void slowMotionDoesNotBend() {
        PlumeRegistry registry = registry();
        FakeSource s = new FakeSource(1, 0, 0);
        registry.add(s);
        registry.tick(1);
        s.wx += 0.25; // 5 blocks/s, below BEND_SPEED_MIN (8)
        registry.tick(2);
        assertEquals(0.0, bendMagnitude(registry.clusterFor(s)), 0.0);
    }

    @Test
    void freshClusterHasNoBend() {
        PlumeRegistry registry = registry();
        FakeSource s = new FakeSource(1, 500, 0);
        registry.add(s);
        registry.tick(1);
        assertEquals(0.0, bendMagnitude(registry.clusterFor(s)), 0.0);
    }

    @Test
    void teleportIgnored() {
        PlumeRegistry registry = registry();
        FakeSource s = new FakeSource(1, 0, 0);
        registry.add(s);
        registry.tick(1);
        s.wx += 100;
        registry.tick(2);
        assertEquals(0.0, bendMagnitude(registry.clusterFor(s)), 0.0);
    }

    @Test
    void clusterBendsLess() {
        PlumeRegistry registry = registry();
        FakeSource[] s = twoByTwo(registry);
        registry.tick(1);
        for (FakeSource source : s) {
            source.wx += 5;
        }
        registry.tick(2);
        PlumeCluster c = registry.clusterFor(s[0]);
        assertEquals(4, c.count);
        double expected = 1 / Math.pow(4, 0.75);
        assertEquals(expected, bendMagnitude(c), 1e-9);
        assertEquals(-expected, c.bendTx, 1e-9);
    }

    @Test
    void mergeUsesStylePriorityOrder() {
        PlumeRegistry registry = registry();
        FakeSource a = new FakeSource(FakeFrame.IDENTITY, 1, 0, 0, PlumeStyle.TRADITIONAL);
        FakeSource b = new FakeSource(FakeFrame.IDENTITY, 2, 0.5, 0, PlumeStyle.TRADITIONAL);
        FakeSource c = new FakeSource(FakeFrame.IDENTITY, 3, 0, 0.5, PlumeStyle.METHALOX);
        registry.add(a);
        registry.add(b);
        registry.add(c);
        registry.tick(1);
        assertEquals(PlumeStyle.METHALOX, registry.clusterFor(a).style, "Methalox outranks Traditional");
        b.style = PlumeStyle.SOLID;
        registry.tick(2);
        assertEquals(PlumeStyle.SOLID, registry.clusterFor(a).style, "Solid outranks Methalox");
        a.style = PlumeStyle.PLASMA;
        registry.tick(3);
        assertEquals(PlumeStyle.PLASMA, registry.clusterFor(a).style, "Plasma outranks Solid");
    }

    @Test
    void rcsFadesThreeTimesFaster() {
        PlumeRegistry registry = registry();
        FakeSource rcs = new FakeSource(FakeFrame.IDENTITY, 1, 0, 0, PlumeStyle.RCS);
        registry.add(rcs);
        registry.tick(1);
        rcs.active = false;
        // FADE_TICKS = 10 -> RCS holds for round(10/3) = 3 ticks, dropping on the 4th inactive tick.
        for (int k = 0; k < 3; k++) {
            registry.tick(2 + k);
            assertNotNull(registry.clusterFor(rcs), "RCS still fading at tick " + k);
        }
        registry.tick(5);
        assertNull(registry.clusterFor(rcs), "RCS finishes fading 3x faster than main engines");
    }

    @Test
    void mergeInheritsRadiusAndSeedsCentroidOffset() {
        PlumeRegistry registry = registry();
        FakeSource a = new FakeSource(1, 0, 0);
        registry.add(a);
        registry.tick(1);
        PlumeCluster before = registry.clusterFor(a);
        assertEquals(1, before.count);
        assertEquals(0.4, before.baseRadius, 1e-9);
        before.drawnBaseRadius = 0.4f;

        // Add a second engine 1 block away on +X so they merge into a 2-engine cluster centred at x = 0.5.
        FakeSource b = new FakeSource(2, 1.0, 0);
        registry.add(b);
        registry.tick(2);
        PlumeCluster merged = registry.clusterFor(a);
        assertEquals(2, merged.count);
        assertEquals(0.5, merged.cx, 1e-9);
        assertTrue(merged.baseRadius > 0.4, "merged target radius grows");
        assertEquals(0.4f, merged.drawnBaseRadius, 1e-6f, "drawn radius starts from pre-merge radius");
        assertEquals(-0.5f, merged.mergeOffX, 1e-5f, "centroid offset starts at old centroid (0 - 0.5)");
        assertEquals(0f, merged.mergeOffY, 1e-5f);
        assertEquals(0f, merged.mergeOffZ, 1e-5f);
    }

    @Test
    void memberChangeDoesNotBend() {
        PlumeRegistry registry = registry();
        FakeSource a = new FakeSource(1, 0, 0);
        registry.add(a);
        registry.tick(1);
        registry.tick(2);
        FakeSource b = new FakeSource(2, 0.5, 0);
        registry.add(b);
        for (int t = 3; t <= 5; t++) {
            registry.tick(t);
            PlumeCluster c = registry.clusterFor(a);
            assertEquals(2, c.count);
            assertTrue(bendMagnitude(c) < 1e-9, "after join, tick " + t);
        }
        b.alive = false;
        for (int t = 6; t <= 8; t++) {
            registry.tick(t);
            PlumeCluster c = registry.clusterFor(a);
            assertEquals(1, c.count);
            assertTrue(bendMagnitude(c) < 1e-9, "after leave, tick " + t);
        }
    }

    @Test
    void hookStartRotates() {
        assertEquals(0, PlumeRegistry.hookStart(0, 0));
        assertEquals(0, PlumeRegistry.hookStart(12345, 0));
        assertEquals(1, PlumeRegistry.hookStart(7, 3));
        assertEquals(2, PlumeRegistry.hookStart(-1, 3));
        assertEquals(0, PlumeRegistry.hookStart(9, 1));
    }

    @Test
    void everyClusterHookedOncePerTick() {
        List<PlumeCluster> seen = new ArrayList<>();
        PlumeRegistry registry = new PlumeRegistry(() -> RADIUS, () -> ANGLE, () -> REBUILD_TICKS, () -> WIDTH_SCALE,
                c -> LENGTH, () -> FADE_TICKS, (c, t) -> seen.add(c));
        for (int i = 0; i < 5; i++) {
            registry.add(new FakeSource(i + 1, 10 * i, 0));
        }
        PlumeCluster previousFirst = null;
        for (long t = 1; t <= 7; t++) {
            seen.clear();
            registry.tick(t);
            assertEquals(5, seen.size(), "tick " + t);
            assertEquals(5, new java.util.HashSet<>(seen).size(), "each cluster once, tick " + t);
            assertNotSame(previousFirst, seen.get(0), "first hooked cluster rotates, tick " + t);
            previousFirst = seen.get(0);
        }
    }

    @Test
    void collisionStateSurvivesSlotMove() {
        // The hook binds the collision state to the leader, as the real collision hook does.
        PlumeRegistry registry = new PlumeRegistry(() -> RADIUS, () -> ANGLE, () -> REBUILD_TICKS, () -> WIDTH_SCALE,
                c -> LENGTH, () -> FADE_TICKS, (c, t) -> c.syncCollisionLeader());
        FakeSource a = new FakeSource(1, 0, 0);
        FakeSource b = new FakeSource(2, 50, 0);
        registry.add(a);
        registry.add(b);
        registry.tick(1);
        PlumeCluster before = registry.clusterFor(b);
        assertSame(b, before.collisionLeader);
        before.hasResult = true;
        before.hit = true;
        before.cutTarget = 7.5f;
        before.cutRendered = 8.25f;
        before.cutInitialized = true;
        before.hnx = 0.6f;
        before.hny = 0.8f;
        before.hnz = 0f;
        before.lastRayTime = 1;
        before.rayPending = false;
        Object ship = new Object();
        before.lastHitTarget = ship;

        // a's removal swaps b into entry 0, so the rebuild puts b's cluster in pool slot 0.
        a.alive = false;
        registry.tick(2);
        PlumeCluster after = registry.clusterFor(b);
        assertNotSame(before, after, "b's cluster moved to another pool slot");
        assertSame(b, after.leader);
        assertSame(b, after.collisionLeader);
        assertTrue(after.hasResult);
        assertTrue(after.hit);
        assertEquals(7.5f, after.cutTarget, 0f);
        assertEquals(8.25f, after.cutRendered, 0f);
        assertTrue(after.cutInitialized);
        assertEquals(0.6f, after.hnx, 0f);
        assertEquals(0.8f, after.hny, 0f);
        assertEquals(0f, after.hnz, 0f);
        assertEquals(1, after.lastRayTime);
        assertFalse(after.rayPending);
        assertSame(ship, after.lastHitTarget, "the previously hit ship stays first in the next cast");
    }

    @Test
    void newLeaderInSlotDropsCollisionState() {
        PlumeRegistry registry = new PlumeRegistry(() -> RADIUS, () -> ANGLE, () -> REBUILD_TICKS, () -> WIDTH_SCALE,
                c -> LENGTH, () -> FADE_TICKS, (c, t) -> c.syncCollisionLeader());
        FakeSource a = new FakeSource(1, 0, 0);
        registry.add(a);
        registry.tick(1);
        PlumeCluster c = registry.clusterFor(a);
        c.hasResult = true;
        c.hit = true;
        c.cutTarget = 3f;
        c.lastHitTarget = new Object();
        // a leaves; a brand-new source takes slot 0 and must not inherit a's cut.
        a.alive = false;
        FakeSource fresh = new FakeSource(5, 0, 0);
        registry.add(fresh);
        registry.tick(2);
        PlumeCluster after = registry.clusterFor(fresh);
        assertSame(fresh, after.collisionLeader);
        assertFalse(after.hasResult);
        assertFalse(after.hit);
        assertNull(after.lastHitTarget);
        assertTrue(after.rayPending);
    }

    @Test
    void drawnBendInherited() {
        PlumeRegistry registry = registry();
        FakeSource[] s = twoByTwo(registry);
        registry.tick(1);
        PlumeCluster c = registry.clusterFor(s[0]);
        c.bendX = 0.3f;
        c.bendY = 0.2f;
        c.bendZ = 0.1f;
        s[0].key = 0;
        registry.tick(REBUILD_TICKS);
        PlumeCluster after = registry.clusterFor(s[0]);
        assertSame(s[0], after.leader);
        assertEquals(0.3f, after.bendX, 0f);
        assertEquals(0.2f, after.bendY, 0f);
        assertEquals(0.1f, after.bendZ, 0f);
    }
}
