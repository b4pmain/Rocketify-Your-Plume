package dev.rocketify.plume;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class ThrusterPowerTest {
    @Test void passesThroughInRange() { assertEquals(0.4f, ThrusterPower.clamp(0.4f), 0f); }
    @Test void clampsAboveOne()       { assertEquals(1f, ThrusterPower.clamp(1.7f), 0f); }
    @Test void negativeIsZero()       { assertEquals(0f, ThrusterPower.clamp(-0.2f), 0f); }
    @Test void nanIsZero()            { assertEquals(0f, ThrusterPower.clamp(Float.NaN), 0f); }
    @Test void infinityIsOne()        { assertEquals(1f, ThrusterPower.clamp(Float.POSITIVE_INFINITY), 0f); }
    @Test void negativeInfinityIsZero() { assertEquals(0f, ThrusterPower.clamp(Float.NEGATIVE_INFINITY), 0f); }
}
