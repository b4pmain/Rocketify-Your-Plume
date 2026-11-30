package dev.rocketify.plume.style;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonPrimitive;
import com.mojang.serialization.JsonOps;
import org.junit.jupiter.api.Test;

class StyleTest {
    @Test
    void enumOrderIsPinned() {
        // The stream codec sends ordinals and the picker lays out styles in this order.
        assertArrayEquals(new PlumeStyle[] {PlumeStyle.PLASMA, PlumeStyle.TRADITIONAL, PlumeStyle.RCS,
                PlumeStyle.ION, PlumeStyle.VENT, PlumeStyle.NONE}, PlumeStyle.values());
        assertEquals("PLASMA,TRADITIONAL,RCS,ION,VENT,NONE", String.join(",",
                java.util.Arrays.stream(PlumeStyle.values()).map(Enum::name).toList()));
    }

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
        assertEquals(1.4, StyleTable.peakRadiusFactor(StyleTable.of(PlumeStyle.PLASMA)), 1e-9);
        assertEquals(2.5, StyleTable.peakRadiusFactor(StyleTable.of(PlumeStyle.VENT)), 1e-9);
        assertEquals(2.0, StyleTable.peakRadiusFactor(StyleTable.of(PlumeStyle.ION)), 1e-9);
    }

    @Test
    void plasmaHasNoGreen() {
        StyleParams p = StyleTable.of(PlumeStyle.PLASMA);
        int[] colours = {p.bodyArgb(), p.sheathArgb(), p.diamondArgb(), p.fringeArgb(), p.streakArgbA(),
                p.streakArgbB()};
        String[] names = {"body", "sheath", "diamond", "fringe", "streakA", "streakB"};
        for (int i = 0; i < colours.length; i++) {
            int r = (colours[i] >>> 16) & 0xFF;
            int g = (colours[i] >>> 8) & 0xFF;
            int b = colours[i] & 0xFF;
            assertTrue(g <= Math.max(r, b), names[i] + " leans green: " + Integer.toHexString(colours[i]));
        }
        // Blue-purple body: blue dominates, red at least matches green (no cyan or teal).
        int body = p.bodyArgb();
        assertTrue((body & 0xFF) > ((body >>> 16) & 0xFF), "body is blue-violet");
        assertTrue(((body >>> 16) & 0xFF) + 8 >= ((body >>> 8) & 0xFF), "body has no green cast");
    }

    @Test
    void streakFlags() {
        assertTrue(StyleTable.of(PlumeStyle.PLASMA).streaks());
        assertTrue(StyleTable.of(PlumeStyle.TRADITIONAL).streaks());
        assertTrue(StyleTable.of(PlumeStyle.VENT).streaks());
        assertTrue(StyleTable.of(PlumeStyle.RCS).streaks());
        assertFalse(StyleTable.of(PlumeStyle.ION).streaks());
        assertFalse(StyleTable.of(PlumeStyle.NONE).streaks());
        assertEquals(0xFFFF9A3C, StyleTable.of(PlumeStyle.PLASMA).streakArgbA());
        assertEquals(0xFFB070FF, StyleTable.of(PlumeStyle.PLASMA).streakArgbB());
    }

    @Test
    void cycleWraps() {
        assertEquals(PlumeStyle.NONE, PlumeStyle.cycle(PlumeStyle.PLASMA, -1));
        assertEquals(PlumeStyle.PLASMA, PlumeStyle.cycle(PlumeStyle.NONE, 1));
        assertEquals(PlumeStyle.VENT, PlumeStyle.cycle(PlumeStyle.RCS, 2));
        assertEquals(PlumeStyle.PLASMA, PlumeStyle.cycle(PlumeStyle.PLASMA, 12));
        assertEquals(PlumeStyle.NONE, PlumeStyle.cycle(PlumeStyle.PLASMA, -13));
    }

    @Test
    void codecRoundTrip() {
        for (PlumeStyle s : PlumeStyle.values()) {
            var json = PlumeStyle.CODEC.encodeStart(JsonOps.INSTANCE, s).getOrThrow();
            assertEquals(new JsonPrimitive(s.name().toLowerCase(java.util.Locale.ROOT)), json);
            assertEquals(s, PlumeStyle.CODEC.parse(JsonOps.INSTANCE, json).getOrThrow());
        }
    }

    @Test
    void codecUnknownNameFallsBackToPlasma() {
        assertEquals(PlumeStyle.PLASMA,
                PlumeStyle.CODEC.parse(JsonOps.INSTANCE, new JsonPrimitive("bogus")).getOrThrow());
    }

    @Test
    void streamCodecRoundTripAndClamp() {
        for (PlumeStyle s : PlumeStyle.values()) {
            var buf = io.netty.buffer.Unpooled.buffer();
            PlumeStyle.STREAM_CODEC.encode(buf, s);
            assertEquals(s, PlumeStyle.STREAM_CODEC.decode(buf));
        }
        var bad = io.netty.buffer.Unpooled.buffer();
        net.minecraft.network.VarInt.write(bad, 99);
        assertEquals(PlumeStyle.PLASMA, PlumeStyle.STREAM_CODEC.decode(bad));
        var neg = io.netty.buffer.Unpooled.buffer();
        net.minecraft.network.VarInt.write(neg, -5);
        assertEquals(PlumeStyle.PLASMA, PlumeStyle.STREAM_CODEC.decode(neg));
    }
}
