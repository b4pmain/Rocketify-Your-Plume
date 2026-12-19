package dev.rocketify.plume.math;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PlumeMathTest {
    @Test void levelOneIsMin()        { assertEquals(4,  PlumeMath.lengthFor(1.0/15, 4, 20), 1e-9); }
    @Test void levelFifteenIsMax()    { assertEquals(20, PlumeMath.lengthFor(1.0, 4, 20), 1e-9); }
    @Test void levelEightIsMid()      { assertEquals(12, PlumeMath.lengthFor(8.0/15, 4, 20), 1e-9); }
    @Test void lengthShrinksBelowLevelOne() { assertEquals(2, PlumeMath.lengthFor(0.5/15, 4, 20), 1e-9); }
    @Test void zeroPowerZeroLength()  { assertEquals(0, PlumeMath.lengthFor(0, 4, 20), 1e-9); }
    @Test void swapsMinMax()          { assertEquals(20, PlumeMath.lengthFor(1.0, 20, 4), 1e-9); assertEquals(4, PlumeMath.lengthFor(1.0/15, 20, 4), 1e-9); }
    @Test void maxLength200()         { assertEquals(200, PlumeMath.lengthFor(1.0, 4, 500), 1e-9); }
    @Test void singleEngineFullPower() { assertEquals(20, PlumeMath.plumeLength(1, 4, PlumeMath.clusterMax(20, 100, 1, 1, 33), 1), 1e-9); }
    @Test void multiblockAlone()      { assertEquals(40, PlumeMath.clusterMax(40, 100, 9, 9, 33), 1e-9); }
    @Test void fullPadReachesClusterMax() { assertEquals(100, PlumeMath.clusterMax(20, 100, 33, 1, 33), 1e-9); }
    @Test void twoTripleBlocks()      { assertEquals(40 + 60 * (1 / (Math.log(33.0 / 9) / Math.log(2))), PlumeMath.clusterMax(40, 100, 18, 9, 33), 1e-6); }
    @Test void clusterMaxBelowBaseClamps() { assertEquals(40, PlumeMath.clusterMax(40, 10, 33, 1, 33), 1e-9); }
    @Test void singleEngineClustersGrowSlower() {
        assertEquals(21.4, PlumeMath.clusterMax(20, 200, 2, 1, 33, 3), 0.5);
        assertEquals(31.2, PlumeMath.clusterMax(20, 200, 4, 1, 33, 3), 0.5);
        assertEquals(64.7, PlumeMath.clusterMax(20, 200, 9, 1, 33, 3), 0.5);
        assertEquals(109.8, PlumeMath.clusterMax(20, 200, 16, 1, 33, 3), 0.5);
        assertEquals(200, PlumeMath.clusterMax(20, 200, 33, 1, 33, 3), 0.5);
    }
    @Test void multiblockClustersUnchanged() {
        double[] ns = {1, 2, 4, 9, 16, 33};
        for (double n : ns) {
            assertEquals(PlumeMath.clusterMax(20, 200, n, 1, 33), PlumeMath.clusterMax(20, 200, n, 1, 33, 1), 0.0);
        }
    }
    @Test void twoByTwoSinglesShorterThanMultiblock() { assertTrue(PlumeMath.clusterMax(20, 200, 4, 1, 33, 3) < 40); }
    @Test void clusterMaxDegenerateSpan() { assertEquals(100, PlumeMath.clusterMax(40, 100, 50, 33, 33), 1e-9); }
    @Test void hardCap()              { assertEquals(200, PlumeMath.plumeLength(1, 4, 200, 1.5), 1e-9); }
    @Test void powerScales()          { assertEquals(4, PlumeMath.plumeLength(1 / 15.0, 4, 20, 1), 1e-9); }
    @Test void engineBaseMaxPicksByWidth() { assertEquals(20, PlumeMath.engineBaseMax(1, 20, 40), 1e-9); assertEquals(40, PlumeMath.engineBaseMax(2, 20, 40), 1e-9); assertEquals(40, PlumeMath.engineBaseMax(3, 20, 40), 1e-9); }
    @Test void diamondProfilePeak14() { assertEquals(1, PlumeMath.diamondProfile(0), 1e-9); assertEquals(1.4, PlumeMath.diamondProfile(1.0/3), 1e-9); assertEquals(1, PlumeMath.diamondProfile(1), 1e-9); }
    @Test void wideningEnds()         { assertEquals(1, PlumeMath.wideningProfile(0, 2), 1e-9); assertEquals(2, PlumeMath.wideningProfile(1, 2), 1e-9); }
    @Test void splashClamped()        { assertEquals(12, PlumeMath.splashRadius(0.8, 100, 0.35, 12), 1e-9); assertEquals(0.8 + 3.5, PlumeMath.splashRadius(0.8, 10, 0.35, 12), 1e-9); }
    @Test void splashZeroMaxMeansNoSplash() { assertEquals(0, PlumeMath.splashRadius(0.8, 10, 0.35, 0), 1e-9); assertEquals(0, PlumeMath.splashRadius(0.8, 10, 0.35, -1), 1e-9); }
    private static final double LEN = 20, BR = 0.4;
    private static double[][] cells(double cut, int max) {
        double[][] o = new double[5][32];
        o[4][0] = PlumeMath.diamondCells(LEN, BR, cut, max, o[0], o[1], o[2], o[3]);
        return o;
    }
    private static double localDiameter(double s) { return 2 * BR * PlumeMath.diamondProfile(s / LEN); }
    @Test void firstDiamondSetBack() {
        double[][] o = cells(LEN, 8);
        double cell0 = 2 * localDiameter(0);
        double start = (o[0][0] - o[1][0]) * LEN;
        assertTrue(start > 0);
        assertEquals(cell0 / 2, start, 1e-9);
    }
    @Test void diamondWidthThreeQuarters() {
        double[][] o = cells(LEN, 8);
        for (int i = 0; i < (int) o[4][0]; i++) {
            assertEquals(0.75 * BR * PlumeMath.diamondProfile(o[0][i]), o[2][i], 1e-9);
        }
    }
    @Test void cellsGrowEightPercent() {
        double[][] o = cells(LEN, 8);
        int n = (int) o[4][0];
        assertTrue(n >= 3);
        for (int i = 0; i + 1 < n; i++) {
            double li = 4 * o[1][i] * LEN, lj = 4 * o[1][i + 1] * LEN;
            double si = o[0][i] * LEN - 0.75 * li, sj = o[0][i + 1] * LEN - 0.75 * lj;
            assertEquals(li, sj - si, 1e-9, "cells are contiguous");
            assertEquals(1.08 * localDiameter(sj) / localDiameter(si), lj / li, 1e-9);
        }
    }
    @Test void noDiamondPastZoneEnd() {
        double[][] o = cells(LEN, 32);
        int n = (int) o[4][0];
        assertTrue(n > 0);
        for (int i = 0; i < n; i++) {
            assertTrue(o[0][i] + o[1][i] <= PlumeMath.DIAMOND_ZONE_END + 1e-12,
                    "diamond " + i + " should end inside the supersonic core");
        }
    }
    @Test void noDiamondPastCut() {
        double[][] o = cells(10, 32);
        int n = (int) o[4][0];
        assertTrue(n > 0);
        for (int i = 0; i < n; i++) { assertTrue(o[0][i] + o[1][i] <= 10 / LEN + 1e-12); }
    }
    @Test void respectsMaxDiamonds() {
        assertEquals(2, cells(200, 2)[4][0]);
        assertEquals(0, cells(200, 0)[4][0]);
    }
    @Test void alphaFalls() {
        double[][] o = cells(LEN, 8);
        int n = (int) o[4][0];
        assertTrue(n >= 3);
        assertEquals(1, o[3][0], 1e-9);
        for (int i = 1; i < n; i++) {
            assertTrue(o[3][i] > 0 && o[3][i] < o[3][i - 1], "alpha should strictly decay downstream");
        }
        assertTrue(o[3][n - 1] < 0.35, "last diamond should be visibly faded before the tail");
    }
    @Test void coneAngle() { assertEquals(45, PlumeMath.coneHalfAngleDeg(10, 10), 1e-9); }

    @Test void easeConverges() {
        assertEquals(10 * (1 - Math.exp(-1)), PlumeMath.ease(0, 10, 0.08, 0.08), 1e-9);
        assertEquals(10, PlumeMath.ease(0, 10, 1, 0.08), 0);
        assertEquals(3, PlumeMath.ease(3, 10, 0, 0.08), 0);
    }

    @Test void easeEdgeCases() {
        assertEquals(10, PlumeMath.ease(3, 10, 0.01, 0), 0);
        assertEquals(3, PlumeMath.ease(3, 10, -1, 0.08), 0);
        assertEquals(10, PlumeMath.ease(3, 10, 0.8, 0.08), 0);
    }

    @Test void bendStrengthBand() {
        assertEquals(0, PlumeMath.bendStrength(8, 1), 1e-9);
        assertEquals(1, PlumeMath.bendStrength(45, 1), 1e-9);
        assertEquals(1, PlumeMath.bendStrength(200, 1), 1e-9);
        assertEquals(0.5, PlumeMath.bendStrength(26.5, 1), 1e-9);
        assertEquals(0, PlumeMath.bendStrength(5, 1), 1e-9);
    }

    @Test void bendStrengthClusterScale() {
        assertEquals(1 / Math.pow(4, 0.75), PlumeMath.bendStrength(45, 4), 1e-9);
        assertEquals(1, PlumeMath.bendStrength(45, 0.5), 1e-9);
    }

    @Test void bendStrengthNaN() { assertEquals(0, PlumeMath.bendStrength(Double.NaN, 1), 0); }

    @Test void bendWeightShape() {
        double s = PlumeMath.BEND_TAIL_START;
        assertEquals(0, PlumeMath.bendWeight(s, s), 0);
        assertEquals(0, PlumeMath.bendWeight(0.1, s), 0);
        assertEquals(1, PlumeMath.bendWeight(1, s), 1e-9);
        double prev = 0;
        for (int i = 0; i <= 100; i++) {
            double w = PlumeMath.bendWeight(i / 100.0, s);
            assertTrue(w >= prev, "weight must be monotonic");
            prev = w;
        }
        double h = 1e-6;
        assertTrue((PlumeMath.bendWeight(s + 2 * h, s) - PlumeMath.bendWeight(s + h, s)) / h < 1e-3, "zero slope at start");
    }

    @Test void bendTipAngle() {
        double len = 20, s = PlumeMath.BEND_TAIL_START, angle = Math.toRadians(70);
        double a = PlumeMath.bendTipOffset(len, s, angle);
        // Second-order backward difference of the production offset curve at t = 1; exact for a quadratic.
        double h = 1e-3;
        double f1 = a * PlumeMath.bendWeight(1, s);
        double f2 = a * PlumeMath.bendWeight(1 - h, s);
        double f3 = a * PlumeMath.bendWeight(1 - 2 * h, s);
        double slope = (3 * f1 - 4 * f2 + f3) / (2 * h * len);
        assertEquals(Math.tan(angle), slope, 1e-6);
    }

    @Test void bendStartTFloor() {
        assertEquals(0.25, PlumeMath.bendStartT(0.1), 1e-9);
        assertEquals(0.25, PlumeMath.bendStartT(0.6), 1e-9);
        assertEquals(0.25, PlumeMath.bendStartT(Double.NaN), 0);
    }

    @Test
    void drawnHitNeedsHitAndCutClearlyShort() {
        assertTrue(PlumeMath.isDrawnHit(true, 5, 10, 0.05));
        assertTrue(!PlumeMath.isDrawnHit(false, 5, 10, 0.05));
        // A hit at the drawn length (stale cast, grow-in, throttle-down) is not drawn as hit, so it must not straighten the bend.
        assertTrue(!PlumeMath.isDrawnHit(true, 10, 10, 0.05));
        assertTrue(!PlumeMath.isDrawnHit(true, 9.96, 10, 0.05));
        assertTrue(PlumeMath.isDrawnHit(true, 9.9, 10, 0.05));
    }

    @Test
    void altitudeExpansionLinearTo45DegBell() {
        assertEquals(0, PlumeMath.expansionFactor(5000, 5000, 85000), 1e-9);
        assertEquals(0, PlumeMath.expansionFactor(62, 5000, 85000), 1e-9);
        assertEquals(1, PlumeMath.expansionFactor(85000, 5000, 85000), 1e-9);
        assertEquals(1, PlumeMath.expansionFactor(100000, 5000, 85000), 1e-9);
        assertEquals(0.5, PlumeMath.expansionFactor(45000, 5000, 85000), 1e-9);
        assertEquals(0, PlumeMath.expansionFactor(Double.NaN, 5000, 85000), 0);
        assertEquals(0, PlumeMath.expansionFactor(10000, 85000, 5000), 0);
        assertEquals(0, PlumeMath.expansionTan(0), 1e-9);
        assertEquals(Math.tan(Math.toRadians(45)), PlumeMath.expansionTan(1), 1e-9);
        assertEquals(Math.tan(Math.toRadians(30)), PlumeMath.expansionTan(0, 30), 1e-9);
        assertEquals(Math.tan(Math.toRadians(37.5)), PlumeMath.expansionTan(0.5, 30), 1e-9);
        assertEquals(Math.tan(Math.toRadians(45)), PlumeMath.expansionTan(1, 30), 1e-9);
        assertEquals(0, PlumeMath.expansionBell(0), 1e-9);
        assertTrue(PlumeMath.expansionBell(0.5) > 0.5, "slightly bell-shaped expansion flares from nozzle");
        assertEquals(1, PlumeMath.expansionBell(1), 1e-9);
        assertEquals(1, PlumeMath.expansionDiamondFade(0), 1e-9);
        assertEquals(0, PlumeMath.expansionDiamondFade(1), 1e-9);
    }

    @Test
    void smoothNoiseEndpoints() {
        java.util.Random rnd = new java.util.Random(7);
        float[] edges = {0f, 0x1.fffffep-1f, 0.5f, 0.25f, 0.75f};
        for (int i = 0; i < 2000; i++) {
            float h0 = i < 25 ? edges[i % 5] : (rnd.nextInt(1 << 24)) * 0x1p-24f;
            float h1 = i < 25 ? edges[i / 5] : (rnd.nextInt(1 << 24)) * 0x1p-24f;
            assertEquals(h0, PlumeMath.smoothNoise(h0, h1, 0f), 0f, "frac 0 gives h0");
            assertEquals(h1, PlumeMath.smoothNoise(h0, h1, 1f), 0f, "frac 1 gives h1");
            for (int k = 0; k <= 20; k++) {
                float v = PlumeMath.smoothNoise(h0, h1, k / 20f);
                assertTrue(v >= 0f && v < 1f, "in [0, 1): " + v + " for " + h0 + ", " + h1 + " at " + k / 20f);
            }
        }
        // frac is clamped to [0, 1].
        assertEquals(0.3f, PlumeMath.smoothNoise(0.3f, 0.9f, -2f), 0f);
        assertEquals(0.9f, PlumeMath.smoothNoise(0.3f, 0.9f, 3f), 0f);
    }

    @Test
    void smoothNoiseWithPrecomputedWeightsIsBitIdentical() {
        java.util.Random rnd = new java.util.Random(13);
        float[] edges = {0f, 0x1.fffffep-1f, 0.5f, 0.25f, 0.75f};
        float[] fracs = {-2f, 0f, 1e-7f, 0.25f, 0.5f, 0.75f, 0.9999999f, 1f, 3f};
        for (int i = 0; i < 2000; i++) {
            float h0 = i < 25 ? edges[i % 5] : rnd.nextInt(1 << 24) * 0x1p-24f;
            float h1 = i < 25 ? edges[i / 5] : rnd.nextInt(1 << 24) * 0x1p-24f;
            float frac = i < 25 + fracs.length ? fracs[i % fracs.length] : rnd.nextFloat();
            double s = PlumeMath.smoothNoiseWeight(frac);
            double w0 = 1 - s;
            double norm = PlumeMath.smoothNoiseNorm(w0, s);
            assertEquals(Float.floatToRawIntBits(PlumeMath.smoothNoise(h0, h1, frac)),
                    Float.floatToRawIntBits(PlumeMath.smoothNoise(h0, h1, w0, s, norm)),
                    "same bits for " + h0 + ", " + h1 + " at " + frac);
        }
    }

    @Test
    void smoothNoiseKeepsSpread() {
        java.util.Random rnd = new java.util.Random(11);
        int n = 10_000;
        double sum0 = 0, sq0 = 0, sumHalf = 0, sqHalf = 0;
        for (int i = 0; i < n; i++) {
            float h0 = rnd.nextInt(1 << 24) * 0x1p-24f;
            float h1 = rnd.nextInt(1 << 24) * 0x1p-24f;
            double a = PlumeMath.smoothNoise(h0, h1, 0f);
            double b = PlumeMath.smoothNoise(h0, h1, 0.5f);
            sum0 += a;
            sq0 += a * a;
            sumHalf += b;
            sqHalf += b * b;
        }
        double sd0 = Math.sqrt(sq0 / n - (sum0 / n) * (sum0 / n));
        double sdHalf = Math.sqrt(sqHalf / n - (sumHalf / n) * (sumHalf / n));
        assertEquals(sd0, sdHalf, 0.1 * sd0, "spread at frac 0.5 vs frac 0");
    }

    @Test
    void clusterTurbulenceScalesFromBaselineToGiantCluster() {
        assertEquals(0.0, PlumeMath.clusterTurbulenceFactor(1, 1.0), 1e-9, "single 1x1 stays at baseline");
        double mb2 = PlumeMath.clusterTurbulenceFactor(1, 4.0);
        double mb3 = PlumeMath.clusterTurbulenceFactor(1, 9.0);
        double c4 = PlumeMath.clusterTurbulenceFactor(4, 4.0);
        double c20 = PlumeMath.clusterTurbulenceFactor(20, 20.0);
        assertTrue(mb2 > 0.1 && mb2 < mb3, "2x2 multiblock shifts slightly");
        assertTrue(mb3 < c4 && c4 < c20, "3x3 multiblock < 4-engine cluster < 20-engine cluster");
        assertEquals(1.0, c20, 1e-9, "20-engine cluster reaches full turbulence factor");
    }

    @Test
    void widerDiamondSpacingReducesCount() {
        double[] t = new double[16], h = new double[16], r = new double[16], a = new double[16];
        int base = PlumeMath.diamondCells(40, 1.0, 40, 16, PlumeMath.DIAMOND_ZONE_END, 1.0, t, h, r, a);
        int clustered = PlumeMath.diamondCells(40, 1.0, 40, 16, 0.32, 1.35, t, h, r, a);
        assertTrue(base > clustered && clustered >= 1, "clustered engines get fewer, sparser shock diamonds");
    }

    @Test
    void bendAeroFactorAndExpansionTaperWithAltitude() {
        assertEquals(0.0, PlumeMath.bendAeroFactor(0.0, 0.0), 1e-9, "zero bend has zero aero factor");
        assertEquals(0.0, PlumeMath.bendAeroFactor(Double.NaN, 0.0), 1e-9, "NaN bend safe");
        assertEquals(1.0, PlumeMath.bendAeroFactor(Math.toRadians(60), 0.0), 1e-9, "full 60 deg bend at sea level");
        assertEquals(0.5, PlumeMath.bendAeroFactor(Math.toRadians(30), 0.0), 1e-9, "half bend at sea level");
        assertEquals(0.5, PlumeMath.bendAeroFactor(Math.toRadians(60), 0.5), 1e-9, "mid altitude halves aero drag");
        assertEquals(0.0, PlumeMath.bendAeroFactor(Math.toRadians(60), 1.0), 1e-9, "vacuum tapers aero drag to 0");
        assertEquals(0.0, PlumeMath.bendExpansionTan(0.0), 1e-9);
        assertEquals(Math.tan(Math.toRadians(5.0)), PlumeMath.bendExpansionTan(1.0), 1e-9,
                "max bend cone half-angle is 5 degrees (10 deg full cone)");
        assertEquals(Math.tan(Math.toRadians(2.5)), PlumeMath.bendExpansionTan(0.5), 1e-9);
    }
}
