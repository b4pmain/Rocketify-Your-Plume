package dev.rocketify.plume.style;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class StyleTest {
    @Test
    void cycleForwardWraps() {
        assertEquals(PlumeStyle.TRADITIONAL, PlumeStyle.PLASMA.next());
        assertEquals(PlumeStyle.PLASMA, PlumeStyle.VENT.next());
    }

    @Test
    void cycleBackwardWraps() {
        assertEquals(PlumeStyle.VENT, PlumeStyle.PLASMA.prev());
    }

    @Test
    void byIdRoundTrip() {
        for (PlumeStyle s : PlumeStyle.values()) {
            assertEquals(s, PlumeStyle.byId(s.id()));
        }
        assertEquals(PlumeStyle.PLASMA, PlumeStyle.byId(99));
        assertEquals(PlumeStyle.PLASMA, PlumeStyle.byId(-1));
    }

    @Test
    void langKeyIsLowercase() {
        assertEquals("rocketify_plume.style.plasma", PlumeStyle.PLASMA.langKey());
    }

    @Test
    void defaultStyles() {
        assertEquals(PlumeStyle.ION, ThrusterKind.ION.defaultStyle());
        assertEquals(PlumeStyle.TRADITIONAL, ThrusterKind.SOLID.defaultStyle());
        assertEquals(PlumeStyle.PLASMA, ThrusterKind.OTHER.defaultStyle());
    }

    @Test
    void rcsIsHalfSize() {
        StyleParams p = StyleTable.of(PlumeStyle.RCS);
        assertTrue(p.widthMul() == 0.5f && p.lengthMul() == 0.5f);
    }

    @Test
    void onlyDiamondStylesHaveDiamonds() {
        assertTrue(StyleTable.of(PlumeStyle.PLASMA).diamonds());
        assertTrue(StyleTable.of(PlumeStyle.TRADITIONAL).diamonds());
        assertTrue(StyleTable.of(PlumeStyle.RCS).diamonds());
        assertFalse(StyleTable.of(PlumeStyle.ION).diamonds());
        assertFalse(StyleTable.of(PlumeStyle.VENT).diamonds());
    }

    @Test
    void peakFactor() {
        assertEquals(2.0, StyleTable.peakRadiusFactor(StyleTable.of(PlumeStyle.PLASMA)), 1e-9);
        assertEquals(2.5, StyleTable.peakRadiusFactor(StyleTable.of(PlumeStyle.VENT)), 1e-9);
    }
}
