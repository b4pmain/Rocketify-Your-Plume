package dev.rocketify.plume.client.cluster;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.rocketify.plume.style.PlumeStyle;
import org.junit.jupiter.api.Test;

class PlumeTrackingTest {
    @Test
    void noneNeverTracked() {
        assertFalse(PlumeTracking.shouldTrack(true, true, PlumeStyle.NONE));
        assertTrue(PlumeTracking.shouldTrack(true, true, PlumeStyle.PLASMA));
        assertFalse(PlumeTracking.shouldTrack(false, true, PlumeStyle.PLASMA));
        assertFalse(PlumeTracking.shouldTrack(true, false, PlumeStyle.PLASMA));
    }
}
