package dev.rocketify.plume.client.audio;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class ThrusterDopplerTest {
    @Test
    void steadyApproachRaisesPitchAndSettles() {
        ThrusterDoppler.State s = new ThrusterDoppler.State();
        float pitch = 1f;
        double d = 500;
        for (long t = 0; t < 60; t++) {
            pitch = s.update(d, t);
            d -= 2.5; // 50 blocks/s closing
        }
        assertEquals(343.0 / 293.0, pitch, 1e-3);
    }

    @Test
    void recedingLowersPitch() {
        ThrusterDoppler.State s = new ThrusterDoppler.State();
        float pitch = 1f;
        for (long t = 0; t < 60; t++) {
            pitch = s.update(100 + t * 2.5, t);
        }
        assertTrue(pitch < 1f);
    }

    @Test
    void sameTickReturnsSamePitch() {
        ThrusterDoppler.State s = new ThrusterDoppler.State();
        s.update(100, 0);
        float a = s.update(95, 1);
        float b = s.update(10, 1); // second sound instance on the same tick must not double-count
        assertEquals(a, b);
    }

    @Test
    void teleportsAndTickGapsDoNotSpikePitch() {
        ThrusterDoppler.State s = new ThrusterDoppler.State();
        s.update(100, 0);
        assertEquals(1f, s.update(1000, 1), 1e-6); // jump > MAX_STEP_BLOCKS
        assertEquals(1f, s.update(900, 50), 1e-6); // sound was silent for a while
    }

    @Test
    void firstSampleIsNeutral() {
        assertEquals(1f, new ThrusterDoppler.State().update(300, 7), 1e-6);
    }
}
