package dev.rocketify.plume.client.picker;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.rocketify.plume.style.PlumeStyle;
import dev.rocketify.plume.style.StyleTable;
import org.junit.jupiter.api.Test;

class PickerInputTest {
    @Test
    void noToolNoConsume() {
        assertEquals(0, PickerInput.consume(false, true, 1));
    }

    @Test
    void noAltNoConsume() {
        assertEquals(0, PickerInput.consume(true, false, 1));
    }

    @Test
    void scrollDownNext() {
        assertEquals(1, PickerInput.consume(true, true, -1));
    }

    @Test
    void scrollUpPrev() {
        assertEquals(-1, PickerInput.consume(true, true, 1));
    }

    @Test
    void zeroDelta() {
        assertEquals(0, PickerInput.consume(true, true, 0));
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
