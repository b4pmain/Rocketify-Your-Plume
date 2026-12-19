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
        // Enum ordinals are persisted in NBT (existing styles keep their ids; new styles are appended).
        assertArrayEquals(new PlumeStyle[] {PlumeStyle.PLASMA, PlumeStyle.TRADITIONAL, PlumeStyle.RCS,
                PlumeStyle.ION, PlumeStyle.VENT, PlumeStyle.NONE, PlumeStyle.METHALOX, PlumeStyle.SOLID},
                PlumeStyle.values());
        assertArrayEquals(new PlumeStyle[] {PlumeStyle.PLASMA, PlumeStyle.METHALOX, PlumeStyle.TRADITIONAL,
                PlumeStyle.SOLID, PlumeStyle.RCS, PlumeStyle.ION, PlumeStyle.VENT, PlumeStyle.NONE},
                PlumeStyle.pickerOrder());
    }

    @Test
    void cycleForwardWraps() {
        assertEquals(PlumeStyle.METHALOX, PlumeStyle.PLASMA.next());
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
        assertEquals(PlumeStyle.SOLID, ThrusterKind.SOLID.defaultStyle());
        assertEquals(PlumeStyle.PLASMA, ThrusterKind.OTHER.defaultStyle());
    }

    @Test
    void rcsIsHalfSize() {
        StyleParams p = StyleTable.of(PlumeStyle.RCS);
        assertTrue(p.widthMul() == 0.5f && p.lengthMul() == 0.5f);
        assertTrue(p.nozzleAlphaScale() >= 0.15f && p.nozzleAlphaScale() <= 0.30f,
                "RCS starts lightly cloudy/translucent at the nozzle and thickens downstream");
        assertEquals(1.5f, p.baseExpansionDeg(), 1e-6f, "RCS starts at tight 3 deg full-cone (1.5 deg half-angle) at 1 bar");
        assertEquals(0x44, (p.diamondArgb() >>> 24) & 0xFF, "RCS shock diamonds are halved in opacity");
        assertTrue(p.scrollSpeed() <= 0.5f, "RCS cloud scroll stays below Nyquist to prevent backward aliasing");
        assertTrue(StyleTable.of(PlumeStyle.VENT).scrollSpeed() <= 0.25f,
                "Vent cloud scroll stays below Nyquist to prevent backward aliasing");
        assertEquals(0.36, p.diamondZoneEnd(), 1e-9, "RCS shows 2-3 shock diamonds near nozzle");
        assertTrue(p.cloudTexture(), "RCS uses cloud texture for cold-gas mist and cloudy splash");
        assertTrue(p.powerFlutter() && p.tailChaos() >= 1.3f, "RCS end plume is strongly turbulent gas");
        assertTrue(p.axialGradient(), "RCS transitions from icy nozzle tint to dense white cloud");
        assertFalse(p.nozzleGlow(), "RCS has no bright white throat circle");
        assertTrue(StyleTable.of(PlumeStyle.PLASMA).nozzleGlow());
        assertTrue(StyleTable.of(PlumeStyle.METHALOX).nozzleGlow());
        assertTrue(StyleTable.of(PlumeStyle.TRADITIONAL).nozzleGlow());
        assertTrue(StyleTable.of(PlumeStyle.SOLID).nozzleGlow());
    }

    @Test
    void onlyDiamondStylesHaveDiamonds() {
        assertTrue(StyleTable.of(PlumeStyle.PLASMA).diamonds());
        assertTrue(StyleTable.of(PlumeStyle.METHALOX).diamonds());
        assertTrue(StyleTable.of(PlumeStyle.TRADITIONAL).diamonds());
        assertTrue(StyleTable.of(PlumeStyle.SOLID).diamonds());
        assertEquals(0.375, StyleTable.of(PlumeStyle.SOLID).diamondZoneEnd(), 1e-9);
        assertTrue(StyleTable.of(PlumeStyle.RCS).diamonds());
        assertFalse(StyleTable.of(PlumeStyle.ION).diamonds());
        assertFalse(StyleTable.of(PlumeStyle.VENT).diamonds());
    }

    @Test
    void peakFactor() {
        assertEquals(1.4, StyleTable.peakRadiusFactor(StyleTable.of(PlumeStyle.PLASMA)), 1e-9);
        assertEquals(1.0, StyleTable.peakRadiusFactor(StyleTable.of(PlumeStyle.VENT)), 1e-9); // cone-shaped now (3 deg opening)
        assertEquals(2.0, StyleTable.peakRadiusFactor(StyleTable.of(PlumeStyle.ION)), 1e-9);
    }

    @Test
    void plasmaHasNoGreen() {
        StyleParams p = StyleTable.of(PlumeStyle.PLASMA);
        int[] colours = {p.bodyArgb(), p.sheathArgb(), p.diamondArgb(), p.fringeArgb(), p.streakArgbA(),
                p.streakArgbB(), p.streakArgbC()};
        String[] names = {"body", "sheath", "diamond", "fringe", "streakA", "streakB", "streakC"};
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
        assertTrue(StyleTable.of(PlumeStyle.METHALOX).streaks());
        assertTrue(StyleTable.of(PlumeStyle.TRADITIONAL).streaks());
        assertTrue(StyleTable.of(PlumeStyle.SOLID).streaks());
        assertFalse(StyleTable.of(PlumeStyle.VENT).streaks());
        assertFalse(StyleTable.of(PlumeStyle.RCS).streaks());
        assertFalse(StyleTable.of(PlumeStyle.ION).streaks());
        assertFalse(StyleTable.of(PlumeStyle.NONE).streaks());
        StyleParams plasma = StyleTable.of(PlumeStyle.PLASMA);
        StyleParams methalox = StyleTable.of(PlumeStyle.METHALOX);
        StyleParams trad = StyleTable.of(PlumeStyle.TRADITIONAL);
        assertEquals(0xFFFF9A3C, plasma.streakArgbA());
        assertEquals(0xFF55A8FF, plasma.streakArgbB());
        assertEquals(0xFFB066FF, plasma.streakArgbC());
        assertTrue(plasma.streakAlpha() > 0f && plasma.streakAlpha() < 0.5f, "Plasma streaks stay subtle");
        assertTrue(trad.streakAlpha() > plasma.streakAlpha() && trad.streakAlpha() >= 0.75f,
                "Traditional oxidizer streaks are more intense");
        assertTrue(methalox.axialGradient(), "Methalox has Raptor 3 axial gradient");
        assertFalse(plasma.axialGradient(), "Plasma keeps classic v0.4.0 look");
    }

    @Test
    void daylightVisibilityAndMethaloxOrangeSplash() {
        StyleParams plasma = StyleTable.of(PlumeStyle.PLASMA);
        StyleParams methalox = StyleTable.of(PlumeStyle.METHALOX);
        StyleParams trad = StyleTable.of(PlumeStyle.TRADITIONAL);
        StyleParams solid = StyleTable.of(PlumeStyle.SOLID);
        assertEquals(0.585f, plasma.bodyAlpha(), 1e-5f);
        assertEquals(0.585f, methalox.bodyAlpha(), 1e-5f);
        assertEquals(0.6175f, trad.bodyAlpha(), 1e-5f);
        assertEquals(0.95f, solid.bodyAlpha(), 1e-5f);
        assertEquals(0xA6, (plasma.diamondArgb() >>> 24) & 0xFF);
        assertEquals(0xA6, (methalox.diamondArgb() >>> 24) & 0xFF);
        assertEquals(0xA6, (trad.diamondArgb() >>> 24) & 0xFF);
        assertEquals(0xFF, (solid.diamondArgb() >>> 24) & 0xFF);
        assertEquals(0xFFFF7A18, methalox.splashArgb(), "Methalox collision splash is vibrant orange burn");
        assertEquals(0, plasma.splashArgb());
    }

    @Test
    void mergePriorityOrder() {
        PlumeStyle[] expected = {PlumeStyle.PLASMA, PlumeStyle.SOLID, PlumeStyle.METHALOX,
                PlumeStyle.TRADITIONAL, PlumeStyle.VENT, PlumeStyle.RCS, PlumeStyle.ION, PlumeStyle.NONE};
        for (int i = 0; i + 1 < expected.length; i++) {
            assertTrue(expected[i].mergePriority() < expected[i + 1].mergePriority(),
                    expected[i] + " should outrank " + expected[i + 1]);
        }
    }

    @Test
    void cycleWraps() {
        assertEquals(PlumeStyle.NONE, PlumeStyle.cycle(PlumeStyle.PLASMA, -1));
        assertEquals(PlumeStyle.PLASMA, PlumeStyle.cycle(PlumeStyle.NONE, 1));
        assertEquals(PlumeStyle.VENT, PlumeStyle.cycle(PlumeStyle.RCS, 2));
        assertEquals(PlumeStyle.PLASMA, PlumeStyle.cycle(PlumeStyle.PLASMA, 16));
        assertEquals(PlumeStyle.NONE, PlumeStyle.cycle(PlumeStyle.PLASMA, -17));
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
