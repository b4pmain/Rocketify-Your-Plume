package dev.rocketify.plume.client.render;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.rocketify.plume.math.PlumeMath;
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
    void forPlumeMatchesTheComposedSelection() {
        for (double d : new double[] {5, 30, 60, 140, 400}) {
            for (int prev = -1; prev <= 2; prev++) {
                assertEquals(pick(d, 6, 0.5, prev), Lod.forPlume(d, 6, 0.5, NEAR, FAR, prev));
            }
        }
    }

    /**
     * A single engine at default lengths (min 4, max 20). The renderer sizes the LOD by the full-power length
     * (power 1), so a throttled or igniting plume gets the same level as the same cluster at full throttle: here
     * NEAR at 10, 26 and 40 blocks, keeping the sheath and diamonds. Sizing by the drawn length instead would drop a
     * redstone-1 plume (length 4) to FAR at 26 blocks.
     */
    @Test
    void throttleNeverChangesLevel() {
        double radius = 0.5;
        double fullPower = PlumeMath.plumeLength(1, 4, 20, 1);
        assertEquals(20, fullPower, 1e-9);
        for (double d : new double[] {10, 26, 40}) {
            Lod atFull = Lod.forPlume(d, fullPower, radius, NEAR, FAR, -1);
            assertEquals(Lod.NEAR, atFull, "full throttle at " + d);
            int prev = atFull.ordinal();
            for (int redstone = 0; redstone <= 15; redstone++) {
                // The drawn length changes with throttle, but the size argument does not.
                double drawn = PlumeMath.plumeLength(redstone / 15.0, 4, 20, 1);
                assertTrue(drawn <= fullPower);
                Lod lod = Lod.forPlume(d, fullPower, radius, NEAR, FAR, prev);
                assertEquals(atFull, lod, "redstone " + redstone + " at " + d);
                prev = lod.ordinal();
            }
        }
        // The pre-fix behaviour, for reference: sized by the redstone-1 drawn length, 26 blocks is FAR.
        assertEquals(Lod.FAR, Lod.forPlume(26, PlumeMath.plumeLength(1 / 15.0, 4, 20, 1), radius, NEAR, FAR, -1));
    }

    @Test
    void coarserPicksHigherOrdinal() {
        assertEquals(Lod.FAR, Lod.coarser(Lod.NEAR, Lod.FAR));
        assertEquals(Lod.FAR, Lod.coarser(Lod.FAR, Lod.MID));
        assertEquals(Lod.NEAR, Lod.coarser(Lod.NEAR, Lod.NEAR));
    }

    @Test
    void crowdLodDropsDetailWithManyUnmergedPlumes() {
        // Up to 8 individual plumes: full NEAR detail up close.
        assertEquals(Lod.NEAR, Lod.forPlume(10, 20, 0.5, NEAR, FAR, -1, 1));
        assertEquals(Lod.NEAR, Lod.forPlume(10, 20, 0.5, NEAR, FAR, -1, 8));
        // 15 unmerged plumes: drops to MID even up close.
        assertEquals(Lod.MID, Lod.forPlume(10, 20, 0.5, NEAR, FAR, -1, 15));
        // 42 unmerged plumes: drops to FAR to cap vertex load.
        assertEquals(Lod.FAR, Lod.forPlume(10, 20, 0.5, NEAR, FAR, -1, 42));
        // Hysteresis prevents popping around thresholds.
        assertEquals(Lod.MID, Lod.crowdMinLod(11, Lod.MID.ordinal()));
        assertEquals(Lod.NEAR, Lod.crowdMinLod(10, Lod.MID.ordinal()));
        assertEquals(Lod.FAR, Lod.crowdMinLod(21, Lod.FAR.ordinal()));
        assertEquals(Lod.MID, Lod.crowdMinLod(20, Lod.FAR.ordinal()));
    }
}
