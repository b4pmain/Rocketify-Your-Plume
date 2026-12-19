package dev.rocketify.plume.audio;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.rocketify.plume.style.PlumeStyle;
import org.junit.jupiter.api.Test;

class ThrusterSoundReachTest {
    @Test
    void mainEnginesReachOneHundredFortyFourTimes() {
        for (PlumeStyle s : new PlumeStyle[]{PlumeStyle.PLASMA, PlumeStyle.METHALOX, PlumeStyle.TRADITIONAL,
                PlumeStyle.SOLID}) {
            assertEquals(144f, ThrusterSoundReach.rangeMultiplier(s), s.name());
        }
    }

    @Test
    void rcsAndVentReachTwelveTimesIonUnchanged() {
        assertEquals(12f, ThrusterSoundReach.rangeMultiplier(PlumeStyle.RCS));
        assertEquals(12f, ThrusterSoundReach.rangeMultiplier(PlumeStyle.VENT));
        assertEquals(1f, ThrusterSoundReach.rangeMultiplier(PlumeStyle.ION));
        assertEquals(1f, ThrusterSoundReach.rangeMultiplier(null));
    }

    @Test
    void parsesSoundPaths() {
        assertEquals(PlumeStyle.METHALOX, ThrusterSoundReach.styleOfSoundPath("thruster.methalox.fire"));
        assertEquals(PlumeStyle.VENT, ThrusterSoundReach.styleOfSoundPath("thruster.vent.shutdown"));
        assertEquals(PlumeStyle.ION, ThrusterSoundReach.styleOfSoundPath("thruster.ion.start"));
        assertNull(ThrusterSoundReach.styleOfSoundPath("thruster.unknown.fire"));
        assertNull(ThrusterSoundReach.styleOfSoundPath("block.stone.break"));
        assertNull(ThrusterSoundReach.styleOfSoundPath("thruster.methalox"));
        assertNull(ThrusterSoundReach.styleOfSoundPath(null));
    }

    @Test
    void everyRegisteredVariantResolvesToItsCategory() {
        for (ThrusterSoundVariant v : ThrusterSoundVariant.values()) {
            if (v.category() == null) {
                continue;
            }
            String path = "thruster." + v.category().name().toLowerCase(java.util.Locale.ROOT) + ".fire";
            assertEquals(v.category(), ThrusterSoundReach.styleOfSoundPath(path), path);
        }
    }

    @Test
    void softFalloffIsSmoothAndMonotone() {
        assertEquals(1.0, ThrusterSoundReach.softFalloff(0), 1e-12);
        assertEquals(1.0, ThrusterSoundReach.softFalloff(-1), 1e-12);
        assertEquals(0.5, ThrusterSoundReach.softFalloff(0.5), 1e-12);
        assertEquals(0.0, ThrusterSoundReach.softFalloff(1), 1e-12);
        assertEquals(0.0, ThrusterSoundReach.softFalloff(2), 1e-12);
        double prev = 1.0;
        for (int i = 1; i <= 100; i++) {
            double f = ThrusterSoundReach.softFalloff(i / 100.0);
            assertTrue(f <= prev, "monotone at " + i);
            prev = f;
        }
        // Softer than linear near the engine and at the edge.
        assertTrue(ThrusterSoundReach.softFalloff(0.1) > 0.9);
        assertTrue(ThrusterSoundReach.softFalloff(0.9) < 0.1);
    }

    @Test
    void dopplerRaisesPitchWhenClosingAndLowersWhenReceding() {
        assertEquals(1f, ThrusterSoundReach.dopplerPitch(0), 1e-6);
        float closing = ThrusterSoundReach.dopplerPitch(-50);
        float receding = ThrusterSoundReach.dopplerPitch(50);
        assertTrue(closing > 1f);
        assertTrue(receding < 1f);
        assertEquals(343.0 / 293.0, closing, 1e-5);
        assertEquals(343.0 / 393.0, receding, 1e-5);
    }

    @Test
    void dopplerClampsToMinecraftPitchRange() {
        assertEquals(ThrusterSoundReach.MAX_PITCH, ThrusterSoundReach.dopplerPitch(-10_000), 1e-6);
        assertEquals(ThrusterSoundReach.MIN_PITCH, ThrusterSoundReach.dopplerPitch(10_000), 1e-6);
        assertTrue(Float.isFinite(ThrusterSoundReach.dopplerPitch(-ThrusterSoundReach.SPEED_OF_SOUND)));
    }

    @Test
    void lowPassOnlyOnMainEngines() {
        for (PlumeStyle s : new PlumeStyle[]{PlumeStyle.PLASMA, PlumeStyle.METHALOX, PlumeStyle.TRADITIONAL,
                PlumeStyle.SOLID}) {
            assertTrue(ThrusterSoundReach.usesDistanceLowPass(s), s.name());
        }
        for (PlumeStyle s : new PlumeStyle[]{PlumeStyle.ION, PlumeStyle.RCS, PlumeStyle.VENT, null}) {
            assertTrue(!ThrusterSoundReach.usesDistanceLowPass(s), String.valueOf(s));
        }
    }

    @Test
    void highFrequencyGainFallsWithDistance() {
        assertEquals(1f, ThrusterSoundReach.highFrequencyGain(0), 1e-6);
        assertEquals(Math.exp(-100 / 700.0), ThrusterSoundReach.highFrequencyGain(100), 1e-5);
        assertEquals(ThrusterSoundReach.MIN_HF_GAIN, ThrusterSoundReach.highFrequencyGain(100_000), 1e-6);
        float prev = 1f;
        for (int d = 0; d <= 4000; d += 50) {
            float g = ThrusterSoundReach.highFrequencyGain(d);
            assertTrue(g <= prev && g >= ThrusterSoundReach.MIN_HF_GAIN);
            prev = g;
        }
    }

    @Test
    void loopStartsAreSpreadAcrossTheClip() {
        for (int n = 2; n <= 16; n++) {
            float[] f = new float[n];
            for (int k = 0; k < n; k++) {
                f[k] = ThrusterSoundReach.loopStartFraction(k + 1000L);
                assertTrue(f[k] >= 0f && f[k] < 1f);
            }
            java.util.Arrays.sort(f);
            double minGap = 1.0 - f[n - 1] + f[0];
            for (int k = 1; k < n; k++) {
                minGap = Math.min(minGap, f[k] - f[k - 1]);
            }
            // Three-gap theorem: the smallest gap stays near 1/(n * phi^2) or better.
            assertTrue(minGap >= 0.38 / n, "n=" + n + " min gap " + minGap);
        }
    }

    @Test
    void eightEnginesStayAtLeastNinetyMillisecondsApartOnSolid() {
        float[] f = new float[8];
        for (int k = 0; k < 8; k++) {
            f[k] = ThrusterSoundReach.loopStartFraction(k);
        }
        java.util.Arrays.sort(f);
        double minGap = 1.0 - f[7] + f[0];
        for (int k = 1; k < 8; k++) {
            minGap = Math.min(minGap, f[k] - f[k - 1]);
        }
        assertTrue(minGap * 1.118 >= 0.09, "gap " + minGap * 1.118 + " s");
    }

    @Test
    void clipSecondsFromBufferFormat() {
        // 1.118 s of 44.1 kHz mono 16-bit.
        assertEquals(1.118, ThrusterSoundReach.clipSeconds(98_608, 16, 1, 44_100), 1e-3);
        assertEquals(0.0, ThrusterSoundReach.clipSeconds(0, 16, 1, 44_100));
        assertEquals(0.0, ThrusterSoundReach.clipSeconds(100, 0, 1, 44_100));
        assertEquals(0.0, ThrusterSoundReach.clipSeconds(100, 16, 0, 44_100));
        assertEquals(0.0, ThrusterSoundReach.clipSeconds(100, 16, 1, 0));
    }
}
