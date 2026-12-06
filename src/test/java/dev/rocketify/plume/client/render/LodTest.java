package dev.rocketify.plume.client.render;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class LodTest {
    private static final double NEAR = 48;
    private static final double FAR = 128;

    private static Lod pick(double d, double length, double radius, int previous) {
        Lod byDistance = Lod.forDistance(d, NEAR, FAR);
        return Lod.coarser(Lod.select(Lod.effectiveDistance(d, length, radius), NEAR, FAR, previous), byDistance);
    }

    @Test
    void singleEnginePlumeUnchanged() {
        assertEquals(100, Lod.effectiveDistance(100, 20, 1), 1e-9);
        assertEquals(Lod.forDistance(100, NEAR, FAR), pick(100, 20, 1, -1));
    }

    @Test
    void longPlumeNeverFinerThanDistance() {
        assertEquals(Lod.MID, Lod.forDistance(128, NEAR, FAR));
        assertEquals(Lod.MID, pick(128, 100, 1, -1));
    }

    @Test
    void rcsGoesFarSooner() {
        assertEquals(Lod.FAR, pick(40, 4, 0.5, -1));
    }

    @Test
    void tinySizeIsClampedToRefMin() {
        assertEquals(10, Lod.effectiveDistance(1, 0.5, 0.1), 1e-9);
    }

    @Test
    void hysteresis() {
        assertEquals(Lod.NEAR, Lod.select(50, NEAR, FAR, Lod.NEAR.ordinal()));
        assertEquals(Lod.MID, Lod.select(53, NEAR, FAR, Lod.NEAR.ordinal()));
        assertEquals(Lod.MID, Lod.select(45, NEAR, FAR, Lod.MID.ordinal()));
        assertEquals(Lod.NEAR, Lod.select(43, NEAR, FAR, Lod.MID.ordinal()));
        assertEquals(Lod.MID, Lod.select(130, NEAR, FAR, Lod.NEAR.ordinal()));
        assertEquals(Lod.MID, Lod.select(50, NEAR, FAR, Lod.FAR.ordinal()));
        assertEquals(Lod.NEAR, Lod.select(40, NEAR, FAR, Lod.FAR.ordinal()));
    }

    @Test
    void swappedThresholds() {
        assertEquals(Lod.select(50, NEAR, FAR, Lod.NEAR.ordinal()), Lod.select(50, FAR, NEAR, Lod.NEAR.ordinal()));
        assertEquals(Lod.select(200, NEAR, FAR, Lod.MID.ordinal()), Lod.select(200, FAR, NEAR, Lod.MID.ordinal()));
    }

    @Test
    void noPreviousIsForDistance() {
        for (double d : new double[] {0, 48, 49, 128, 129, 500}) {
            assertEquals(Lod.forDistance(d, NEAR, FAR), Lod.select(d, NEAR, FAR, -1));
        }
    }

    @Test
    void coarserPicksHigherOrdinal() {
        assertEquals(Lod.FAR, Lod.coarser(Lod.NEAR, Lod.FAR));
        assertEquals(Lod.FAR, Lod.coarser(Lod.FAR, Lod.MID));
        assertEquals(Lod.NEAR, Lod.coarser(Lod.NEAR, Lod.NEAR));
    }
}
