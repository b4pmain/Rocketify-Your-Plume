package dev.rocketify.plume.style;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class StyleTest {
    @Test
    void cycleForwardWraps() {
        assertEquals(PlumeStyle.TRADITIONAL, PlumeStyle.PLASMA.next());
        assertEquals(PlumeStyle.NONE, PlumeStyle.VENT.next());
    }

    @Test
    void cycleIncludesNone() {
        assertEquals(PlumeStyle.NONE, PlumeStyle.VENT.next());
        assertEquals(PlumeStyle.PLASMA, PlumeStyle.NONE.next());
        assertEquals(PlumeStyle.NONE, PlumeStyle.PLASMA.prev());
        assertEquals(PlumeStyle.VENT, PlumeStyle.NONE.prev());
    }

    @Test
    void byIdOutOfRangeFallsBack() {
        assertEquals(PlumeStyle.PLASMA, PlumeStyle.byId(99));
    }

    @Test
    void noneHasNoGeometry() {
        StyleParams p = StyleTable.of(PlumeStyle.NONE);
        assertEquals(0f, p.widthMul());
        assertEquals(0f, p.lengthMul());
        assertFalse(p.diamonds());
        assertEquals(0f, p.bodyAlpha());
    }

    @Test
    void cycleBackwardWraps() {
        assertEquals(PlumeStyle.NONE, PlumeStyle.PLASMA.prev());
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
