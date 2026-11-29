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
    @Test void multiblockLength()     { assertEquals(29.5098, 20 * PlumeMath.clusterLengthFactor(PlumeMath.engineEquivalent(3), 0.15), 1e-3); }
    @Test void singleEngineNoGain()   { assertEquals(1, PlumeMath.clusterLengthFactor(1, 0.15), 1e-9); }
    @Test void profileEndpoints()     { assertEquals(1, PlumeMath.diamondProfile(0), 1e-9); assertEquals(2, PlumeMath.diamondProfile(1.0/3), 1e-9); assertEquals(1, PlumeMath.diamondProfile(1), 1e-9); }
    @Test void wideningEnds()         { assertEquals(1, PlumeMath.wideningProfile(0, 2), 1e-9); assertEquals(2, PlumeMath.wideningProfile(1, 2), 1e-9); }
    @Test void splashClamped()        { assertEquals(12, PlumeMath.splashRadius(0.8, 100, 0.35, 12), 1e-9); assertEquals(0.8 + 3.5, PlumeMath.splashRadius(0.8, 10, 0.35, 12), 1e-9); }
    @Test void splashZeroMaxMeansNoSplash() { assertEquals(0, PlumeMath.splashRadius(0.8, 10, 0.35, 0), 1e-9); assertEquals(0, PlumeMath.splashRadius(0.8, 10, 0.35, -1), 1e-9); }
    @Test void diamondsMonotonicAndCapped() {
        double[] t = new double[16], s = new double[16];
        int n = PlumeMath.diamonds(20, 0.4, 8, t, s);
        assertTrue(n >= 3 && n <= 8);
        assertEquals(0.12, t[0], 1e-9); assertEquals(1, s[0], 1e-9);
        for (int i = 1; i < n; i++) { assertTrue(t[i] > t[i-1]); assertTrue(s[i] < s[i-1]); assertTrue(t[i] <= 0.92); }
        assertEquals(2, PlumeMath.diamonds(200, 0.4, 2, t, s));
    }
    @Test void coneAngle() { assertEquals(45, PlumeMath.coneHalfAngleDeg(10, 10), 1e-9); }
}
