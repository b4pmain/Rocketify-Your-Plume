package dev.rocketify.plume.client.render;

import dev.rocketify.plume.style.PlumeStyle;
import dev.rocketify.plume.style.StyleTable;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PlumeMeshBuilderTest {
    private record V(float x, float y, float z, int argb, float u, float v) {
        double radial() {
            return Math.sqrt(x * x + z * z);
        }

        int alpha() {
            return argb >>> 24;
        }
    }

    private static final class Recorder implements PlumeVertexSink {
        final List<V> vertices = new ArrayList<>();

        @Override
        public void vertex(float x, float y, float z, int argb, float u, float v) {
            vertices.add(new V(x, y, z, argb, u, v));
        }
    }

    private final PlumeMeshBuilder builder = new PlumeMeshBuilder();

    private static PlumeShape shape(PlumeStyle style, float length, float cut) {
        PlumeShape s = new PlumeShape().reset();
        s.style = StyleTable.of(style);
        s.length = length;
        s.baseRadius = 0.4f;
        s.cut = cut;
        s.brightness = 1;
        s.seed = 1234;
        s.maxDiamonds = 8;
        return s;
    }

    private static PlumeShape hitShape(PlumeStyle style, float length, float cut) {
        PlumeShape s = shape(style, length, cut);
        s.hit = true;
        s.nx = 0;
        s.ny = 1;
        s.nz = 0;
        s.splashRadius = 3;
        return s;
    }

    private Recorder record(PlumeShape s, Lod lod, float time) {
        Recorder r = new Recorder();
        int written = builder.build(s, lod, time, r);
        assertEquals(r.vertices.size(), written, "build() must return the number of vertices written");
        return r;
    }

    private static int shellVertices(Lod lod) {
        return (lod.rings - 1) * lod.segments * 4;
    }

    @Test
    void vertexCountMultipleOfFour() {
        for (PlumeStyle style : PlumeStyle.values()) {
            for (Lod lod : Lod.values()) {
                assertEquals(0, record(shape(style, 20, 20), lod, 1.3f).vertices.size() % 4, style + " " + lod);
                assertEquals(0, record(hitShape(style, 20, 7), lod, 2.7f).vertices.size() % 4, style + " " + lod + " hit");
            }
        }
    }

    @Test
    void respectsMaxVertices() {
        for (Lod lod : Lod.values()) {
            for (PlumeStyle style : PlumeStyle.values()) {
                PlumeShape s = hitShape(style, 200, 190);
                int written = builder.build(s, lod, 0.5f, (x, y, z, argb, u, v) -> { });
                assertTrue(written <= PlumeMeshBuilder.maxVertices(lod, 8), style + " " + lod + ": " + written);
            }
        }
    }

    @Test
    void stopsAtCut() {
        for (Lod lod : Lod.values()) {
            for (V v : record(shape(PlumeStyle.PLASMA, 20, 5), lod, 0.9f).vertices) {
                assertTrue(v.y() >= -5 - 1e-4, lod + " vertex past the cut: y=" + v.y());
                assertTrue(v.y() <= 1e-4, lod + " vertex in front of the nozzle: y=" + v.y());
            }
        }
    }

    @Test
    void noDiamondsForIon() {
        Recorder r = record(shape(PlumeStyle.ION, 20, 20), Lod.NEAR, 3.1f);
        assertEquals(3 * shellVertices(Lod.NEAR), r.vertices.size());
        assertEquals(5952, r.vertices.size());
        for (V v : r.vertices) {
            assertNotEquals(0xFFFFFFFF, v.argb());
        }
    }

    @Test
    void radiusPeaksAtThird() {
        PlumeShape s = shape(PlumeStyle.PLASMA, 20, 20);
        List<V> body = record(s, Lod.NEAR, 0).vertices
                .subList(shellVertices(Lod.NEAR), 2 * shellVertices(Lod.NEAR));
        double peak = 0;
        double nozzle = 0;
        for (V v : body) {
            double t = -v.y() / s.length;
            if (Math.abs(t - 1.0 / 3) <= 0.035) {
                peak = Math.max(peak, Math.abs(v.x()));
            }
            if (Math.abs(v.y()) < 1e-6) {
                nozzle = Math.max(nozzle, Math.abs(v.x()));
            }
        }
        assertTrue(peak >= 0.8 * 0.92 && peak <= 0.8 * 1.12, "peak radius " + peak);
        assertEquals(0.4, nozzle, 0.02);
    }

    @Test
    void splashLiesOnPlane() {
        PlumeShape s = hitShape(PlumeStyle.PLASMA, 20, 6);
        List<V> all = record(s, Lod.NEAR, 1.7f).vertices;
        int splash = 3 * Lod.NEAR.segments * 4;
        List<V> disc = all.subList(all.size() - splash, all.size());
        double maxRadial = 0;
        for (V v : disc) {
            assertEquals(-6, v.y(), 1e-4);
            maxRadial = Math.max(maxRadial, v.radial());
        }
        assertTrue(maxRadial <= s.splashRadius + 1e-4, "splash radius " + maxRadial);
        assertEquals(s.splashRadius, maxRadial, 1e-3, "outer splash ring reaches the splash radius");
    }

    /** Inner splash alpha (radius 0 ring) for a style. */
    private int innerSplashAlpha(PlumeStyle style) {
        List<V> all = record(hitShape(style, 20, 6), Lod.NEAR, 0.3f).vertices;
        int splash = 3 * Lod.NEAR.segments * 4;
        return all.get(all.size() - splash).alpha();
    }

    @Test
    void splashAlphaScalesWithBodyAlpha() {
        // Splash alpha is 0.9 x brightness x min(1, bodyAlpha / 0.75): Plasma (0.75) keeps 0.9.
        assertEquals(Math.round(255 * 0.9f), innerSplashAlpha(PlumeStyle.PLASMA));
        assertEquals(Math.round(255 * 0.9f), innerSplashAlpha(PlumeStyle.TRADITIONAL), "capped at Plasma's alpha");
        assertEquals(Math.round(255 * 0.9f * 0.35f / 0.75f), innerSplashAlpha(PlumeStyle.ION));
        assertEquals(Math.round(255 * 0.9f * 0.45f / 0.75f), innerSplashAlpha(PlumeStyle.VENT));
        assertTrue(innerSplashAlpha(PlumeStyle.ION) < innerSplashAlpha(PlumeStyle.PLASMA));
        assertTrue(innerSplashAlpha(PlumeStyle.VENT) < innerSplashAlpha(PlumeStyle.PLASMA));
    }

    @Test
    void farHasNoSheathOrDiamonds() {
        Recorder r = record(shape(PlumeStyle.PLASMA, 20, 20), Lod.FAR, 0.4f);
        assertEquals(2 * (8 - 1) * 6 * 4, r.vertices.size());
        assertEquals(336, r.vertices.size());
    }

    @Test
    void plasmaDiamondsSitOnAxisInsideBody() {
        PlumeShape s = shape(PlumeStyle.PLASMA, 20, 20);
        List<V> all = record(s, Lod.NEAR, 0.6f).vertices;
        List<V> diamonds = all.subList(3 * shellVertices(Lod.NEAR), all.size());
        assertTrue(diamonds.size() >= 64 * 3, "expected several diamonds, got " + diamonds.size() / 64);
        assertEquals(0, diamonds.size() % 64);
        int tips = 0;
        for (V v : diamonds) {
            // Equator radius is 0.55 x local radius, and the body peaks at 0.8.
            assertTrue(v.radial() <= 0.55 * 0.8 + 1e-4, "diamond vertex outside the body: " + v.radial());
            assertEquals(0.5f, v.u());
            assertEquals(0.5f, v.v());
            if (v.radial() < 1e-6) {
                tips++;
                assertEquals(0xFFFFFF, v.argb() & 0xFFFFFF, "tips use the diamond colour");
            }
        }
        assertEquals(diamonds.size() / 2, tips, "each degenerate quad repeats its tip vertex");
    }

    @Test
    void bodyAlphaFadesOverTail() {
        PlumeShape s = shape(PlumeStyle.PLASMA, 20, 20);
        List<V> body = record(s, Lod.NEAR, 0).vertices
                .subList(shellVertices(Lod.NEAR), 2 * shellVertices(Lod.NEAR));
        for (V v : body) {
            if (Math.abs(v.y()) < 1e-6) {
                assertEquals(Math.round(255 * 0.75f), v.alpha(), "nozzle alpha is bodyAlpha x brightness");
            }
            if (Math.abs(v.y() + 20) < 1e-4) {
                assertEquals(0, v.alpha(), "tail alpha fades to zero");
            }
        }
    }

    @Test
    void lodForDistanceToleratesSwappedThresholds() {
        assertEquals(Lod.NEAR, Lod.forDistance(10, 48, 128));
        assertEquals(Lod.MID, Lod.forDistance(64, 48, 128));
        assertEquals(Lod.FAR, Lod.forDistance(200, 48, 128));
        assertEquals(Lod.MID, Lod.forDistance(64, 128, 48));
    }
}
