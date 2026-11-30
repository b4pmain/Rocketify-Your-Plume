package dev.rocketify.plume.client.picker;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.rocketify.plume.style.PlumeStyle;
import dev.rocketify.plume.style.StyleTable;
import org.junit.jupiter.api.Test;

class PickerInputTest {
    private static int step(PickerInput.Scroll scroll, boolean tool, boolean alt, double dx, double dy) {
        return scroll.consume(tool, alt, dx, dy);
    }

    @Test
    void noToolNoConsume() {
        assertEquals(0, step(new PickerInput.Scroll(), false, true, 0, 1));
        assertFalse(PickerInput.applies(false, true, 0, 1));
    }

    @Test
    void noAltNoConsume() {
        assertEquals(0, step(new PickerInput.Scroll(), true, false, 0, 1));
        assertFalse(PickerInput.applies(true, false, 0, 1));
    }

    @Test
    void scrollDownNext() {
        assertEquals(1, step(new PickerInput.Scroll(), true, true, 0, -1));
    }

    @Test
    void scrollUpPrev() {
        assertEquals(-1, step(new PickerInput.Scroll(), true, true, 0, 1));
    }

    @Test
    void zeroDelta() {
        PickerInput.Scroll scroll = new PickerInput.Scroll();
        assertEquals(0, step(scroll, true, true, 0, 0));
        assertFalse(PickerInput.applies(true, true, 0, 0));
    }

    @Test
    void fractionalDeltasStepOnWholeNotch() {
        PickerInput.Scroll scroll = new PickerInput.Scroll();
        assertEquals(0, step(scroll, true, true, 0, -0.25));
        assertEquals(0, step(scroll, true, true, 0, -0.25));
        assertEquals(0, step(scroll, true, true, 0, -0.25));
        assertEquals(1, step(scroll, true, true, 0, -0.25));
        assertEquals(0, step(scroll, true, true, 0, -0.25));
    }

    @Test
    void reversingDirectionDropsTheRemainder() {
        PickerInput.Scroll scroll = new PickerInput.Scroll();
        assertEquals(0, step(scroll, true, true, 0, -0.75));
        assertEquals(0, step(scroll, true, true, 0, 0.5));
        assertEquals(-1, step(scroll, true, true, 0, 0.5));
    }

    @Test
    void dominantXAxisSteps() {
        assertEquals(1, step(new PickerInput.Scroll(), true, true, -1, 0));
        assertEquals(-1, step(new PickerInput.Scroll(), true, true, 1, 0.2));
        assertEquals(1.0, PickerInput.dominantDelta(1.0, -0.5));
        assertEquals(-0.5, PickerInput.dominantDelta(0.25, -0.5));
        assertTrue(PickerInput.applies(true, true, 1, 0));
    }

    @Test
    void notApplyingResetsTheAccumulator() {
        PickerInput.Scroll scroll = new PickerInput.Scroll();
        assertEquals(0, step(scroll, true, true, 0, -0.75));
        assertEquals(0, step(scroll, true, false, 0, -1));
        assertEquals(0, step(scroll, true, true, 0, -0.75));
    }

    @Test
    void pendingOverridesUntilEchoedOrOld() {
        assertTrue(PickerInput.pendingActive(PlumeStyle.PLASMA, PlumeStyle.RCS, 0));
        assertTrue(PickerInput.pendingActive(PlumeStyle.PLASMA, PlumeStyle.RCS, PickerInput.PENDING_MS - 1));
        assertFalse(PickerInput.pendingActive(PlumeStyle.PLASMA, PlumeStyle.RCS, PickerInput.PENDING_MS));
        assertFalse(PickerInput.pendingActive(PlumeStyle.RCS, PlumeStyle.RCS, 10));
        assertFalse(PickerInput.pendingActive(PlumeStyle.PLASMA, null, 10));
    }

    @Test
    void labelColorReadable() {
        for (PlumeStyle style : PlumeStyle.values()) {
            int out = PickerInput.labelColor(StyleTable.of(style).bodyArgb());
            assertEquals(0xFF, out >>> 24, style + " alpha");
            assertTrue(PickerInput.luminance(out) >= 0.35, style + " luminance " + PickerInput.luminance(out));
        }
    }

    @Test
    void styleColorReadableAndNoneIsGrey() {
        for (PlumeStyle style : PlumeStyle.values()) {
            int out = PickerInput.styleColor(style);
            assertEquals(0xFF, out >>> 24, style + " alpha");
            assertTrue(PickerInput.luminance(out) >= 0.35, style + " luminance");
        }
        assertEquals(0xFFAAAAAA, PickerInput.styleColor(PlumeStyle.NONE));
    }
}
