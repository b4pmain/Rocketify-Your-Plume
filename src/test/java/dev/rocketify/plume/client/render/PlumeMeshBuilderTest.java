package dev.rocketify.plume.client.render;

import dev.rocketify.plume.math.PlumeMath;
import dev.rocketify.plume.style.PlumeStyle;
import dev.rocketify.plume.style.StyleParams;
import dev.rocketify.plume.style.StyleTable;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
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

    /** Vertices of the shell at emission position {@code index} (0 = body, then streak if any, then sheath). */
    private static List<V> shellSlice(List<V> all, Lod lod, int index) {
        return all.subList(index * shellVertices(lod), (index + 1) * shellVertices(lod));
    }

    private static float frac(double x) {
        return (float) (x - Math.floor(x));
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
        assertEquals(2 * shellVertices(Lod.NEAR), r.vertices.size(), "Ion: body and sheath only");
        for (V v : r.vertices) {
            assertNotEquals(0xFFFFFFFF, v.argb());
        }
    }

    @Test
    void radiusPeaksAtThird() {
        PlumeShape s = shape(PlumeStyle.PLASMA, 20, 20);
        List<V> body = shellSlice(record(s, Lod.NEAR, 0).vertices, Lod.NEAR, 0);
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
        // 1.4x widening at t = 1/3, less at most the 12% diamond pinch.
        assertTrue(peak >= 0.56 * 0.88 && peak <= 0.56 * 1.001, "peak radius " + peak);
        assertEquals(0.4, nozzle, 0.02);
    }

    @Test
    void splashBillowsAboveImpactPlane() {
        PlumeShape s = hitShape(PlumeStyle.PLASMA, 20, 6);
        List<V> all = record(s, Lod.NEAR, 1.7f).vertices;
        int splash = 3 * Lod.NEAR.segments * 4;
        List<V> disc = all.subList(all.size() - splash, all.size());
        double maxRadial = 0;
        double maxLift = 0;
        for (V v : disc) {
            double lift = v.y() - (-6.0);
            assertTrue(lift >= -1e-4 && lift <= s.baseRadius * 0.5 + 1e-4, "splash lift " + lift);
            maxLift = Math.max(maxLift, lift);
            maxRadial = Math.max(maxRadial, v.radial());
        }
        assertTrue(maxLift > 0.05, "fiery splash billows off the surface");
        assertTrue(maxRadial <= s.splashRadius * 1.36 + 1e-4, "splash radius " + maxRadial);
        assertTrue(maxRadial >= s.splashRadius * 0.9, "outer flame tongues reach splash radius");
    }

    /** Inner splash alpha (radius 0 ring) for a style. */
    private int innerSplashAlpha(PlumeStyle style) {
        List<V> all = record(hitShape(style, 20, 6), Lod.NEAR, 0.3f).vertices;
        int splash = 3 * Lod.NEAR.segments * 4;
        return all.get(all.size() - splash).alpha();
    }

    @Test
    void splashAlphaScalesWithBodyAlpha() {
        // Splash alpha is 0.9 x brightness x min(1, bodyAlpha / 0.9f); Solid (0.95) and Methalox (explicit orange burn) keep 0.9.
        float ref = 0.9f;
        float plasma = StyleTable.of(PlumeStyle.PLASMA).bodyAlpha();
        float trad = StyleTable.of(PlumeStyle.TRADITIONAL).bodyAlpha();
        float ion = StyleTable.of(PlumeStyle.ION).bodyAlpha();
        float vent = StyleTable.of(PlumeStyle.VENT).bodyAlpha();
        assertEquals(Math.round(255 * 0.9f), innerSplashAlpha(PlumeStyle.SOLID), "Solid stays capped at 0.9");
        assertEquals(Math.round(255 * 0.9f), innerSplashAlpha(PlumeStyle.METHALOX), "Methalox orange burn stays full strength");
        assertEquals(Math.round(255 * 0.9f * plasma / ref), innerSplashAlpha(PlumeStyle.PLASMA));
        assertEquals(Math.round(255 * 0.9f * trad / ref), innerSplashAlpha(PlumeStyle.TRADITIONAL));
        assertEquals(Math.round(255 * 0.9f * ion / ref), innerSplashAlpha(PlumeStyle.ION));
        assertEquals(Math.round(255 * 0.9f * vent / ref), innerSplashAlpha(PlumeStyle.VENT));
        assertTrue(innerSplashAlpha(PlumeStyle.ION) < innerSplashAlpha(PlumeStyle.SOLID));
        assertTrue(innerSplashAlpha(PlumeStyle.VENT) < innerSplashAlpha(PlumeStyle.SOLID));
    }

    @Test
    void farHasNoSheathOrDiamonds() {
        // FAR keeps body, streak shell and persistent nozzle throat glow (Ion has neither streaks nor throat glow).
        Recorder r = record(shape(PlumeStyle.PLASMA, 20, 20), Lod.FAR, 0.4f);
        assertEquals(2 * shellVertices(Lod.FAR) + 6 * Lod.FAR.segments * 4, r.vertices.size());
        assertEquals(shellVertices(Lod.FAR), record(shape(PlumeStyle.ION, 20, 20), Lod.FAR, 0.4f).vertices.size());
    }

    @Test
    void plasmaDiamondsSitOnAxisInsideBody() {
        PlumeShape s = shape(PlumeStyle.PLASMA, 20, 20);
        List<V> all = record(s, Lod.NEAR, 0.6f).vertices;
        int start = 3 * shellVertices(Lod.NEAR);
        List<V> diamonds = all.subList(start, start + builder.diamondVerticesWritten());
        assertEquals(all.size() - start - 6 * Lod.NEAR.segments * 4, diamonds.size());
        assertTrue(diamonds.size() >= 64 * 3, "expected several diamonds, got " + diamonds.size() / 64);
        assertEquals(0, diamonds.size() % 64);
        int tips = 0;
        int diamondRgb = StyleTable.of(PlumeStyle.PLASMA).diamondArgb() & 0xFFFFFF;
        for (V v : diamonds) {
            // Equator radius is 0.75 x local radius, and the body peaks at 0.4 x 1.4 = 0.56.
            assertTrue(v.radial() <= 0.75 * 0.56 + 1e-4, "diamond vertex outside the body: " + v.radial());
            assertTrue(v.u() < 0.5f, "diamonds sample the left (old texture) half of the atlas");
            if (v.radial() < 1e-6) {
                tips++;
                assertEquals(diamondRgb, v.argb() & 0xFFFFFF, "tips use the diamond colour");
            }
        }
        assertEquals(diamonds.size() / 2, tips, "each degenerate quad repeats its tip vertex");
    }

    @Test
    void diamondVerticesWithinCut() {
        PlumeShape s = shape(PlumeStyle.PLASMA, 20, 9);
        List<V> all = record(s, Lod.NEAR, 0.6f).vertices;
        List<V> diamonds = all.subList(3 * shellVertices(Lod.NEAR), all.size());
        assertTrue(diamonds.size() >= 64, "some diamond fits before the cut");
        for (V v : diamonds) {
            assertTrue(-v.y() <= 9 + 1e-4, "diamond vertex past the cut: " + v.y());
        }
    }

    @Test
    void pinchMinAtDiamondCentre() {
        PlumeShape s = shape(PlumeStyle.PLASMA, 20, 20);
        double[] c = new double[8], h = new double[8], r = new double[8], a = new double[8];
        int n = PlumeMath.diamondCells(20, 0.4, 20, 8, c, h, r, a);
        assertTrue(n >= 2);
        List<V> body = shellSlice(record(s, Lod.NEAR, 0).vertices, Lod.NEAR, 0);
        double atDiamond = radiusNear(body, c[1] * 20);
        double atDark = radiusNear(body, (c[1] - 2 * h[1]) * 20);
        assertTrue(atDiamond < atDark, "diamond " + atDiamond + " vs dark " + atDark);
        // Rings are coarse (32 over the length), so the nearest ring only approximates the extremum.
        assertTrue(atDiamond / (0.4 * PlumeMath.diamondProfile(c[1])) < 0.95);
        assertTrue(atDark / (0.4 * PlumeMath.diamondProfile(c[1] - 2 * h[1])) > 0.95);
    }

    private static double radiusNear(List<V> body, double d) {
        double best = 1e9, radius = 0;
        for (V v : body) {
            double gap = Math.abs(-v.y() - d);
            if (gap < best) { best = gap; radius = v.radial(); }
        }
        return radius;
    }

    @Test
    void bodyAlphaFadesOverTail() {
        PlumeShape s = shape(PlumeStyle.PLASMA, 20, 20);
        List<V> body = shellSlice(record(s, Lod.NEAR, 0).vertices, Lod.NEAR, 0);
        float bodyAlpha = StyleTable.of(PlumeStyle.PLASMA).bodyAlpha();
        for (V v : body) {
            if (Math.abs(v.y()) < 1e-6) {
                assertEquals(Math.round(255 * bodyAlpha), v.alpha(), "nozzle alpha is bodyAlpha x brightness");
            }
            if (Math.abs(v.y() + 20) < 1e-4) {
                assertEquals(0, v.alpha(), "tail alpha fades to zero");
            }
        }
    }

    @Test
    void noCoreShell() {
        StyleParams plasma = StyleTable.of(PlumeStyle.PLASMA);
        PlumeShape s = hitShape(PlumeStyle.PLASMA, 20, 15);
        List<V> all = record(s, Lod.NEAR, 0.8f).vertices;
        // The first quad is the body: body colour, full body radius at the nozzle (a core would sit at 0.35x).
        V first = all.get(0);
        assertEquals(plasma.bodyArgb() & 0xFFFFFF, first.argb() & 0xFFFFFF, "first quad is the body");
        assertEquals(0.4, first.radial(), 1e-4);
        int splash = 3 * Lod.NEAR.segments * 4;
        int diamonds = builder.diamondVerticesWritten();
        int nozzleGlow = 6 * Lod.NEAR.segments * 4;
        assertTrue(diamonds > 0, "Plasma at NEAR draws diamonds");
        assertEquals(3 * shellVertices(Lod.NEAR) + diamonds + nozzleGlow + splash, all.size(),
                "body + streak + sheath + diamonds + nozzleGlow + splash");
        assertTrue(all.size() <= PlumeMeshBuilder.maxVertices(Lod.NEAR, s.maxDiamonds));
        for (V v : all) {
            assertNotEquals(plasma.coreArgb() & 0xFFFFFF, v.argb() & 0xFFFFFF, "no core-coloured vertex");
        }
    }

    @Test
    void ionHasNoStreakShell() {
        List<V> all = record(shape(PlumeStyle.ION, 20, 20), Lod.NEAR, 1.1f).vertices;
        assertEquals(2 * shellVertices(Lod.NEAR), all.size());
        StyleParams ion = StyleTable.of(PlumeStyle.ION);
        assertEquals(ion.bodyArgb() & 0xFFFFFF, all.get(0).argb() & 0xFFFFFF, "first shell is the body");
        assertEquals(ion.sheathArgb() & 0xFFFFFF, shellSlice(all, Lod.NEAR, 1).get(0).argb() & 0xFFFFFF,
                "second shell is the sheath");
    }

    @Test
    void streakShellUsesRightHalfU() {
        for (Lod lod : new Lod[] {Lod.NEAR, Lod.MID}) {
            List<V> all = record(shape(PlumeStyle.PLASMA, 20, 20), lod, 2.3f).vertices;
            for (V v : shellSlice(all, lod, 0)) {
                assertTrue(v.u() >= 0f && v.u() < 0.5f, lod + " body u " + v.u());
            }
            for (V v : shellSlice(all, lod, 1)) {
                assertTrue(v.u() >= 0.5f && v.u() <= 1f, lod + " streak u " + v.u());
            }
            for (V v : shellSlice(all, lod, 2)) {
                assertTrue(v.u() >= 0f && v.u() < 0.5f, lod + " sheath u " + v.u());
            }
        }
    }

    @Test
    void streakShellGeometryAndTints() {
        for (PlumeStyle styleEnum : new PlumeStyle[] {PlumeStyle.PLASMA, PlumeStyle.TRADITIONAL}) {
            StyleParams style = StyleTable.of(styleEnum);
            List<V> streak = shellSlice(record(shape(styleEnum, 20, 20), Lod.NEAR, 0.2f).vertices, Lod.NEAR, 1);
            int maxAlpha = Math.round(255 * style.bodyAlpha() * style.streakAlpha());
            int minAlpha = Math.round(maxAlpha * 0.55f) - 1;
            Set<Integer> allowed = Set.of(
                    style.streakArgbA() & 0xFFFFFF,
                    style.streakArgbB() & 0xFFFFFF,
                    style.streakArgbC() & 0xFFFFFF);
            Set<Integer> seen = new HashSet<>();
            for (int j = 0; j < Lod.NEAR.segments; j++) {
                V left = streak.get(4 * j);
                assertEquals(1.03 * 0.4, left.radial(), 1e-4, styleEnum + " streak radius is 1.03x body");
                assertTrue(left.alpha() >= minAlpha && left.alpha() <= maxAlpha + 1,
                        styleEnum + " streak alpha in range: " + left.alpha());
            }
            for (V v : streak) {
                int rgb = v.argb() & 0xFFFFFF;
                assertTrue(allowed.contains(rgb), styleEnum + " unexpected streak colour: " + Integer.toHexString(rgb));
                seen.add(rgb);
            }
            assertEquals(3, seen.size(), styleEnum + " should sample all three streak colours");
        }
    }

    @Test
    void streakShellScrollsAtMeshNoiseSpeed() {
        float t1 = 0.5f;
        float t2 = 0.502f;
        List<V> a = shellSlice(record(shape(PlumeStyle.PLASMA, 20, 20), Lod.NEAR, t1).vertices, Lod.NEAR, 1);
        List<V> b = shellSlice(record(shape(PlumeStyle.PLASMA, 20, 20), Lod.NEAR, t2).vertices, Lod.NEAR, 1);
        double bodyRate = 32.0 * StyleTable.of(PlumeStyle.PLASMA).scrollSpeed() * (t2 - t1);
        for (int j = 0; j < Lod.NEAR.segments; j++) {
            float shift = frac(a.get(4 * j).v() - b.get(4 * j).v());
            assertEquals(shift, frac(a.get(4 * j + 1).v() - b.get(4 * j + 1).v()), 1e-4,
                    "one speed across a quad");
            assertEquals(1.0, shift / bodyRate, 1e-3, "column " + j + " matches mesh noise scroll speed");
        }
    }

    @Test
    void untexturedStreakShellHasLineColumns() {
        PlumeShape s = shape(PlumeStyle.PLASMA, 20, 20);
        s.textured = false;
        List<V> streak = shellSlice(record(s, Lod.NEAR, 0.2f).vertices, Lod.NEAR, 1);
        int base = Math.round(255 * StyleTable.of(PlumeStyle.PLASMA).bodyAlpha()
                * StyleTable.of(PlumeStyle.PLASMA).streakAlpha());
        Set<Integer> lineAlphas = new HashSet<>();
        for (int j = 0; j < Lod.NEAR.segments; j++) {
            V left = streak.get(4 * j);
            if (j % 2 == 0) {
                assertTrue(left.alpha() >= base / 2, "even column is a line: " + left.alpha());
                lineAlphas.add(left.alpha());
            } else {
                assertTrue(left.alpha() <= base / 10 + 1, "odd column is a gap: " + left.alpha());
            }
        }
        assertTrue(lineAlphas.size() > 1, "line brightness is hashed per column");
    }

    @Test
    void scrollIs32x() {
        for (float t : new float[] {0.37f, 1.3f, 17.9f}) {
            PlumeShape s = shape(PlumeStyle.PLASMA, 20, 20);
            V nozzle = record(s, Lod.NEAR, t).vertices.get(0);
            float expected = frac((double) t * s.style.scrollSpeed() * 32);
            assertEquals(0, Math.abs(frac(-nozzle.v() - expected + 0.5) - 0.5), 1e-4,
                    "body v offset at t=" + t + ": " + nozzle.v() + " vs -" + expected);
        }
    }

    /** Ion body vertices: no diamonds or pinch, so the unjittered radius is 0.4 x widening profile. */
    private List<V> ionBody(float time) {
        return shellSlice(record(shape(PlumeStyle.ION, 20, 20), Lod.NEAR, time).vertices, Lod.NEAR, 0);
    }

    @Test
    void tailJitterBounded() {
        float endScale = StyleTable.of(PlumeStyle.ION).endScale();
        double maxDeviation = 0;
        for (int window = 0; window < 40; window++) {
            for (V v : ionBody(window * 0.1f + 0.03f)) {
                double t = -v.y() / 20.0;
                double unjittered = 0.4 * PlumeMath.wideningProfile(t, endScale);
                double ratio = v.radial() / unjittered;
                if (t <= 0.7) {
                    assertEquals(1, ratio, 1e-4, "no jitter before the tail");
                }
                assertTrue(ratio >= 0.8 - 1e-4 && ratio <= 1.2 + 1e-4, "tail ratio " + ratio + " at t=" + t);
                maxDeviation = Math.max(maxDeviation, Math.abs(ratio - 1));
            }
        }
        assertTrue(maxDeviation > 0.12, "tail jitter exceeds the old 12%: " + maxDeviation);

        // Plasma and Ion are excluded from the 2/8 onset, 1.5x boost, and cluster turbulence scaling.
        for (PlumeStyle excluded : new PlumeStyle[] {PlumeStyle.PLASMA, PlumeStyle.ION}) {
            PlumeShape base = shape(excluded, 20, 20);
            PlumeShape big = shape(excluded, 20, 20);
            big.clusterTurbulence = 1.0f;
            assertEquals(record(base, Lod.NEAR, 0.4f).vertices, record(big, Lod.NEAR, 0.4f).vertices,
                    excluded + " is excluded from cluster turbulence scaling");
        }

        // Non-Plasma/non-Ion styles (e.g. Methalox) flutter across 5/8 of length on smaller plumes (starting at 3/8)
        // and across 7/8 on 20+ clusters (starting at 1/8), while keeping 1.5x strength and damped lateral whip.
        PlumeShape methalox = shape(PlumeStyle.METHALOX, 20, 20);
        PlumeShape bigMethalox = shape(PlumeStyle.METHALOX, 20, 20);
        bigMethalox.clusterTurbulence = 1.0f;
        boolean singleFlutterPastThreeEighths = false;
        boolean clusterFlutterPastOneEighth = false;
        double singleMaxTipOffset = 0;
        double clusterMaxTipOffset = 0;
        for (int window = 0; window < 20; window++) {
            float time = window * 0.1f + 0.03f;
            List<V> singleBody = shellSlice(record(methalox, Lod.NEAR, time).vertices, Lod.NEAR, 0);
            List<V> singleBodyNext = shellSlice(record(methalox, Lod.NEAR, time + 0.05f).vertices, Lod.NEAR, 0);
            for (int i = 0; i < singleBody.size(); i++) {
                V v0 = singleBody.get(i);
                V v1 = singleBodyNext.get(i);
                double t = -v0.y() / 20.0;
                double diff = Math.hypot(v0.x() - v1.x(), v0.z() - v1.z());
                if (t <= 0.375) {
                    assertEquals(0.0, diff, 1e-5, "Single Methalox stays steady before 3/8 at t=" + t);
                } else if (t < 0.5 && diff > 1e-3) {
                    singleFlutterPastThreeEighths = true;
                }
            }
            List<V> clusterBody = shellSlice(record(bigMethalox, Lod.NEAR, time).vertices, Lod.NEAR, 0);
            List<V> clusterBodyNext = shellSlice(record(bigMethalox, Lod.NEAR, time + 0.05f).vertices, Lod.NEAR, 0);
            for (int i = 0; i < clusterBody.size(); i++) {
                V v0 = clusterBody.get(i);
                V v1 = clusterBodyNext.get(i);
                double t = -v0.y() / 20.0;
                double diff = Math.hypot(v0.x() - v1.x(), v0.z() - v1.z());
                if (t <= 0.125) {
                    assertEquals(0.0, diff, 1e-5, "Clustered Methalox stays steady before 1/8 at t=" + t);
                } else if (t < 0.25 && diff > 1e-3) {
                    clusterFlutterPastOneEighth = true;
                }
            }
            double[] singleTip = ringCentroid(singleBody, 20.0);
            double[] clusterTip = ringCentroid(clusterBody, 20.0);
            singleMaxTipOffset = Math.max(singleMaxTipOffset, Math.hypot(singleTip[0], singleTip[1]));
            clusterMaxTipOffset = Math.max(clusterMaxTipOffset, Math.hypot(clusterTip[0], clusterTip[1]));
        }
        assertTrue(singleFlutterPastThreeEighths, "Single Methalox flutters across final 5/8 (past 3/8)");
        assertTrue(clusterFlutterPastOneEighth, "20+ cluster Methalox flutters across final 7/8 (past 1/8)");
        assertTrue(singleMaxTipOffset > 0.1, "Methalox has visible tip whip: " + singleMaxTipOffset);
        assertTrue(clusterMaxTipOffset < singleMaxTipOffset,
                "Big cluster lateral whip stays damped (" + clusterMaxTipOffset + " vs " + singleMaxTipOffset + ")");

        // Crisp stepped fire at 16/s: fixed within one step window, snaps crisply to the next advected pattern.
        List<V> a = ionBody(1.010f);
        List<V> b = ionBody(1.020f);
        List<V> c = ionBody(1.100f);
        boolean differs = false;
        for (int i = 0; i < a.size(); i++) {
            assertEquals(a.get(i).x(), b.get(i).x(), 1e-6);
            assertEquals(a.get(i).z(), b.get(i).z(), 1e-6);
            assertEquals(a.get(i).argb(), b.get(i).argb());
            if (Math.abs(a.get(i).radial() - c.get(i).radial()) > 1e-5) {
                differs = true;
            }
        }
        assertTrue(differs, "jitter changes across windows");
    }

    @Test
    void flutterSnapsAcrossSteps() {
        PlumeShape s = shape(PlumeStyle.METHALOX, 20, 20);
        s.power = 1;
        float stepTime = 100 / 28f;
        List<V> before = record(s, Lod.NEAR, stepTime - 1e-4f).vertices;
        List<V> after = record(s, Lod.NEAR, stepTime + 1e-4f).vertices;
        assertEquals(before.size(), after.size());
        double maxMove = 0;
        for (int i = 0; i < before.size(); i++) {
            V p = before.get(i);
            V q = after.get(i);
            double dx = p.x() - q.x(), dy = p.y() - q.y(), dz = p.z() - q.z();
            maxMove = Math.max(maxMove, Math.sqrt(dx * dx + dy * dy + dz * dz));
        }
        assertTrue(maxMove > 0.05, "snappy fire steps across jitter boundary: " + maxMove);
    }

    @Test
    void smoothedFactorsNeverExceedOne() {
        // Task 3's zero-alpha skip bounds assume these per-vertex factors stay at or below 1 for every hash value.
        float pMax = PlumeMath.smoothNoise(0x1.fffffep-1f, 0x1.fffffep-1f, 0.5f);
        for (float p : new float[] {pMax, 0x1.fffffep-1f, PlumeMath.smoothNoise(0.9999f, 0x1.fffffep-1f, 0.3f)}) {
            assertTrue(0.85f + 0.15f * p <= 1f, "diamond flicker");
            assertTrue(0.55f + 0.45f * p <= 1f, "streak pulse");
            assertTrue(0.6f + 0.4f * p <= 1f, "streak line");
            assertTrue(1f - 1f * (1f - 0.4f) * (1f - p) <= 1f, "tail noise");
        }
    }

    @Test
    void tailAlphaIsRagged() {
        int base = Math.round(255 * StyleTable.of(PlumeStyle.ION).bodyAlpha());
        Map<Float, Set<Integer>> alphasByRing = new HashMap<>();
        for (V v : ionBody(2.34f)) {
            double t = -v.y() / 20.0;
            float fade = t <= 0.7 ? 1f : (float) Math.max(0, 1 - (t - 0.7) / 0.3);
            assertTrue(v.alpha() <= Math.round(base * fade) + 1, "alpha above the fade at t=" + t);
            assertTrue(v.alpha() >= Math.round(base * fade * 0.4f) - 1, "alpha below 0.4x the fade at t=" + t);
            if (t > 0.8 && t < 0.95) {
                alphasByRing.computeIfAbsent(v.y(), y -> new HashSet<>()).add(v.alpha());
            }
        }
        assertFalse(alphasByRing.isEmpty());
        for (Map.Entry<Float, Set<Integer>> ring : alphasByRing.entrySet()) {
            assertTrue(ring.getValue().size() > 1, "tail ring at y=" + ring.getKey() + " has uniform alpha");
        }
    }

    private Recorder recordDepthHull(PlumeShape s, Lod lod, float time) {
        Recorder r = new Recorder();
        int written = builder.buildDepthHull(s, lod, time, r);
        assertEquals(r.vertices.size(), written, "buildDepthHull() must return the number of vertices written");
        return r;
    }

    private static void assertSamePositions(List<V> expected, List<V> actual, String what) {
        assertEquals(expected.size(), actual.size(), what + " vertex count");
        for (int i = 0; i < expected.size(); i++) {
            V e = expected.get(i);
            V a = actual.get(i);
            assertEquals(e.x(), a.x(), what + " x at " + i);
            assertEquals(e.y(), a.y(), what + " y at " + i);
            assertEquals(e.z(), a.z(), what + " z at " + i);
        }
    }

    @Test
    void depthHullIsOutermostShell() {
        int splash = 3 * Lod.NEAR.segments * 4;
        for (PlumeStyle style : new PlumeStyle[] {PlumeStyle.PLASMA, PlumeStyle.ION}) {
            // Time 2.3 s puts the tail jitter on a non-zero frame, so the sheath's own jitter key is exercised.
            PlumeShape s = hitShape(style, 20, 9);
            List<V> all = record(s, Lod.NEAR, 2.3f).vertices;
            List<V> hull = recordDepthHull(s, Lod.NEAR, 2.3f).vertices;
            assertEquals(shellVertices(Lod.NEAR) + splash, hull.size(), style + ": sheath + splash");
            int sheathIndex = StyleTable.of(style).streaks() ? 2 : 1;
            assertSamePositions(shellSlice(all, Lod.NEAR, sheathIndex), hull.subList(0, shellVertices(Lod.NEAR)),
                    style + " sheath");
            assertSamePositions(all.subList(all.size() - splash, all.size()),
                    hull.subList(shellVertices(Lod.NEAR), hull.size()), style + " splash");
        }
    }

    @Test
    void depthHullWithoutHitHasNoSplash() {
        PlumeShape s = shape(PlumeStyle.PLASMA, 20, 20);
        List<V> all = record(s, Lod.MID, 1.1f).vertices;
        List<V> hull = recordDepthHull(s, Lod.MID, 1.1f).vertices;
        assertSamePositions(shellSlice(all, Lod.MID, 2), hull, "MID sheath");
    }

    @Test
    void depthHullIsBodyAtFar() {
        PlumeShape s = hitShape(PlumeStyle.PLASMA, 20, 9);
        int splash = 3 * Lod.FAR.segments * 4;
        List<V> all = record(s, Lod.FAR, 0.8f).vertices;
        List<V> hull = recordDepthHull(s, Lod.FAR, 0.8f).vertices;
        assertEquals(shellVertices(Lod.FAR) + splash, hull.size(), "FAR: body + splash");
        assertSamePositions(shellSlice(all, Lod.FAR, 0), hull.subList(0, shellVertices(Lod.FAR)), "FAR body");
        assertSamePositions(all.subList(all.size() - splash, all.size()),
                hull.subList(shellVertices(Lod.FAR), hull.size()), "FAR splash");
    }

    @Test
    void depthHullEmptyForInvalidShape() {
        assertEquals(0, recordDepthHull(shape(PlumeStyle.PLASMA, 0, 0), Lod.NEAR, 0).vertices.size());
    }

    /** Depth tee cases: plain, hit and bent, each for a style with streaks (Plasma) and without (Ion). */
    private static List<PlumeShape> teeShapes() {
        List<PlumeShape> shapes = new ArrayList<>();
        for (PlumeStyle style : new PlumeStyle[] {PlumeStyle.PLASMA, PlumeStyle.ION}) {
            shapes.add(shape(style, 20, 20));
            shapes.add(hitShape(style, 20, 9));
            shapes.add(bent(shape(style, 20, 20)));
        }
        return shapes;
    }

    /** NEAR (sheath is outermost) and FAR (body is outermost); with the shapes above this covers the five cases. */
    private static final Lod[] TEE_LODS = {Lod.NEAR, Lod.FAR};

    private static String teeCase(PlumeShape s, Lod lod) {
        return s.style + (s.hit ? " hit " : " ") + (s.bendAngleRad > 0 ? "bent " : "") + lod;
    }

    @Test
    void depthTeeMatchesDepthHull() {
        for (PlumeShape s : teeShapes()) {
            for (Lod lod : TEE_LODS) {
                String what = teeCase(s, lod);
                Recorder colour = new Recorder();
                Recorder depth = new Recorder();
                int written = builder.build(s, lod, 2.3f, colour, depth);
                assertEquals(colour.vertices.size(), written, what + ": build() returns the colour vertex count");
                List<V> hull = recordDepthHull(s, lod, 2.3f).vertices;
                assertFalse(hull.isEmpty(), what + ": hull not empty");
                assertSamePositions(hull, depth.vertices, what + " tee");
            }
        }
    }

    @Test
    void depthTeeLeavesColourUnchanged() {
        for (PlumeShape s : teeShapes()) {
            for (Lod lod : TEE_LODS) {
                String what = teeCase(s, lod);
                Recorder withTee = new Recorder();
                builder.build(s, lod, 2.3f, withTee, new Recorder());
                Recorder withoutTee = new Recorder();
                builder.build(s, lod, 2.3f, withoutTee, null);
                assertEquals(withoutTee.vertices, withTee.vertices, what + ": colour stream with a depth tee");
                assertEquals(record(s, lod, 2.3f).vertices, withoutTee.vertices,
                        what + ": a null tee is the 4-argument build");
            }
        }
    }

    @Test
    void fadedPlumeWritesNothing() {
        for (boolean hit : new boolean[] {false, true}) {
            PlumeShape s = hit ? hitShape(PlumeStyle.PLASMA, 20, 9) : shape(PlumeStyle.PLASMA, 20, 20);
            s.brightness = 0.001f;
            for (Lod lod : Lod.values()) {
                Recorder colour = new Recorder();
                Recorder depth = new Recorder();
                assertEquals(0, builder.build(s, lod, 2.3f, colour, depth), "hit=" + hit + " " + lod);
                assertTrue(colour.vertices.isEmpty(), "hit=" + hit + " " + lod + " colour");
                assertTrue(depth.vertices.isEmpty(), "hit=" + hit + " " + lod + " depth tee");
                assertTrue(recordDepthHull(s, lod, 2.3f).vertices.isEmpty(), "hit=" + hit + " " + lod + " hull");
            }
        }
    }

    @Test
    void invisibleSheathSkipped() {
        PlumeShape s = shape(PlumeStyle.ION, 20, 20);
        List<V> full = record(s, Lod.NEAR, 2.3f).vertices;
        assertEquals(2 * shellVertices(Lod.NEAR), full.size(), "Ion at full brightness: body + sheath");
        s.brightness = 0.006f;
        Recorder colour = new Recorder();
        Recorder depth = new Recorder();
        int written = builder.build(s, Lod.NEAR, 2.3f, colour, depth);
        assertEquals(shellVertices(Lod.NEAR), written, "only the body shell is drawn");
        assertEquals(shellVertices(Lod.NEAR), colour.vertices.size());
        assertTrue(colour.vertices.stream().anyMatch(v -> v.alpha() > 0), "the body is visible");
        assertEquals(shellVertices(Lod.NEAR), depth.vertices.size(), "the depth tee still holds the full sheath");
        assertSamePositions(shellSlice(full, Lod.NEAR, 1), depth.vertices, "sheath positions");
        assertSamePositions(recordDepthHull(s, Lod.NEAR, 2.3f).vertices, depth.vertices, "tee vs hull");
    }

    @Test
    void skippedPartsDoNotDisturbLaterShells() {
        // A skipped body must leave the streak shell with correct tail factors, whatever the builder drew before.
        float[] brightnesses = {0.001f, 0.002f, 0.004f, 0.006f, 0.01f, 0.03f};
        for (PlumeStyle style : PlumeStyle.values()) {
            for (Lod lod : Lod.values()) {
                for (float b : brightnesses) {
                    PlumeShape s = hitShape(style, 20, 9);
                    s.brightness = b;
                    PlumeShape warm = hitShape(style, 20, 9);
                    builder.build(warm, lod, 2.3f, new Recorder());
                    Recorder reused = new Recorder();
                    Recorder reusedDepth = new Recorder();
                    builder.build(s, lod, 2.3f, reused, reusedDepth);
                    Recorder fresh = new Recorder();
                    Recorder freshDepth = new Recorder();
                    new PlumeMeshBuilder().build(s, lod, 2.3f, fresh, freshDepth);
                    String what = style + " " + lod + " brightness " + b;
                    assertEquals(fresh.vertices, reused.vertices, what + " colour");
                    assertEquals(freshDepth.vertices, reusedDepth.vertices, what + " depth");
                    assertSamePositions(recordDepthHull(s, lod, 2.3f).vertices, reusedDepth.vertices, what + " hull");
                }
            }
        }
    }

    private static final float BEND_ANGLE = (float) Math.toRadians(60);

    private static PlumeShape bent(PlumeShape s) {
        s.bendX = 1;
        s.bendZ = 0;
        s.bendAngleRad = BEND_ANGLE;
        return s;
    }

    /** Bend start for a 0.4-radius Plasma plume of this length: the end of its last diamond cell, or 0.7. */
    private static double plasmaStartT(float length) {
        double[] c = new double[8], h = new double[8], r = new double[8], a = new double[8];
        int n = PlumeMath.diamondCells(length, 0.4, length, 8, c, h, r, a);
        return PlumeMath.bendStartT(n == 0 ? Double.NaN : c[n - 1] + h[n - 1]);
    }

    @Test
    void straightWhenNoBend() {
        for (Lod lod : Lod.values()) {
            List<V> plain = record(shape(PlumeStyle.PLASMA, 20, 20), lod, 2.3f).vertices;
            PlumeShape noDirection = shape(PlumeStyle.PLASMA, 20, 20);
            noDirection.bendAngleRad = BEND_ANGLE;
            assertEquals(plain, record(noDirection, lod, 2.3f).vertices, lod + ": zero direction");
            PlumeShape noAngle = shape(PlumeStyle.PLASMA, 20, 20);
            noAngle.bendX = 1;
            assertEquals(plain, record(noAngle, lod, 2.3f).vertices, lod + ": zero angle");
        }
    }

    /** Mean x and z of the shell vertices on the ring at distance {@code d} (within 1e-4). */
    private static double[] ringCentroid(List<V> shell, double d) {
        double x = 0, z = 0;
        int n = 0;
        for (V v : shell) {
            if (Math.abs(-v.y() - d) < 1e-4) {
                x += v.x();
                z += v.z();
                n++;
            }
        }
        assertTrue(n > 0, "no ring at d=" + d);
        return new double[] {x / n, z / n};
    }

    @Test
    void tipShiftsOppositeTravel() {
        float length = 20;
        double startT = plasmaStartT(length);
        double tip = PlumeMath.bendTipOffset(length, startT, BEND_ANGLE);
        assertTrue(tip > 1, "a visible tip offset: " + tip);
        for (Lod lod : Lod.values()) {
            List<V> straightAll = record(shape(PlumeStyle.PLASMA, length, length), lod, 2.3f).vertices;
            List<V> bentAll = record(bent(shape(PlumeStyle.PLASMA, length, length)), lod, 2.3f).vertices;
            int shells = lod == Lod.FAR ? 2 : 3;
            for (int shell = 0; shell < shells; shell++) {
                List<V> straight = shellSlice(straightAll, lod, shell);
                List<V> bentShell = shellSlice(bentAll, lod, shell);
                for (int k = 0; k < lod.rings; k++) {
                    double d = (double) length * k / (lod.rings - 1);
                    double t = d / length;
                    double[] s = ringCentroid(straight, (float) d);
                    double[] b = ringCentroid(bentShell, (float) d);
                    String what = lod + " shell " + shell + " ring " + k;
                    assertEquals(s[1], b[1], 1e-6, what + " z unchanged");
                    double expected = tip * PlumeMath.bendWeight(t, startT);
                    assertEquals(expected, b[0] - s[0], 1e-3, what + " x shift");
                    if (t <= startT) {
                        assertEquals(0, b[0] - s[0], 1e-6, what + " straight before the bend start");
                    }
                }
                double[] s = ringCentroid(straight, length);
                double[] b = ringCentroid(bentShell, length);
                assertEquals(tip, b[0] - s[0], 1e-3, lod + " shell " + shell + " tip");
                assertTrue(b[0] - s[0] > 0, "tip moves along +bendX");
            }
        }
    }

    @Test
    void diamondsFollowBendPastStart() {
        double startT = plasmaStartT(20);
        double tip = PlumeMath.bendTipOffset(20, startT, BEND_ANGLE);
        double[] c = new double[8], h = new double[8], r = new double[8], a = new double[8];
        int n = PlumeMath.diamondCells(20, 0.4, 20, 8, c, h, r, a);
        assertTrue(n >= 2);
        List<V> straightAll = record(shape(PlumeStyle.PLASMA, 20, 20), Lod.NEAR, 0.6f).vertices;
        int start = 3 * shellVertices(Lod.NEAR);
        List<V> straight = straightAll.subList(start, start + n * 64);
        List<V> bentAll = record(bent(shape(PlumeStyle.PLASMA, 20, 20)), Lod.NEAR, 0.6f).vertices;
        List<V> bentDiamonds = bentAll.subList(start, start + n * 64);
        assertEquals(n * 64, bentDiamonds.size());
        for (int i = 0; i < n; i++) {
            List<V> sSlice = straight.subList(64 * i, 64 * (i + 1));
            List<V> bSlice = bentDiamonds.subList(64 * i, 64 * (i + 1));
            if (c[i] + h[i] <= startT) {
                assertEquals(sSlice, bSlice, "diamond " + i + " before bend start stays straight");
            } else {
                // Equator vertices sit at index 2 and 3 of the first quad; check their x shift matches bendOffset(c[i]).
                double expected = tip * PlumeMath.bendWeight(c[i], startT);
                assertEquals(expected, bSlice.get(2).x() - sSlice.get(2).x(), 1e-3,
                        "diamond " + i + " equator follows bend");
            }
        }
    }

    @Test
    void hitPlumeIsStraight() {
        for (Lod lod : Lod.values()) {
            List<V> straight = record(hitShape(PlumeStyle.PLASMA, 20, 17), lod, 1.4f).vertices;
            List<V> bentHit = record(bent(hitShape(PlumeStyle.PLASMA, 20, 17)), lod, 1.4f).vertices;
            assertEquals(straight, bentHit, lod.toString());
            PlumeShape hullShape = bent(hitShape(PlumeStyle.PLASMA, 20, 17));
            assertEquals(recordDepthHull(hitShape(PlumeStyle.PLASMA, 20, 17), lod, 1.4f).vertices,
                    recordDepthHull(hullShape, lod, 1.4f).vertices, lod + " hull");
        }
    }

    @Test
    void depthHullMatchesBentShell() {
        for (PlumeStyle style : new PlumeStyle[] {PlumeStyle.PLASMA, PlumeStyle.ION}) {
            PlumeShape s = bent(shape(style, 20, 20));
            List<V> all = record(s, Lod.NEAR, 2.3f).vertices;
            List<V> hull = recordDepthHull(s, Lod.NEAR, 2.3f).vertices;
            int sheathIndex = StyleTable.of(style).streaks() ? 2 : 1;
            assertSamePositions(shellSlice(all, Lod.NEAR, sheathIndex), hull, style + " bent sheath");
            assertNotEquals(record(shape(style, 20, 20), Lod.NEAR, 2.3f).vertices, all, style + " is bent");
        }
        PlumeShape far = bent(shape(PlumeStyle.PLASMA, 20, 20));
        assertSamePositions(shellSlice(record(far, Lod.FAR, 0.8f).vertices, Lod.FAR, 0),
                recordDepthHull(far, Lod.FAR, 0.8f).vertices, "FAR bent body");
    }

    @Test
    void localBendMapsBackToWorldBend() {
        // The renderer draws local vertices through mulPose(axisRotation) and takes the world bend into local
        // space with transformInverse; a local (bendX, 0, bendZ) offset must map back onto the world bend.
        double ax = 0.6, ay = -0.7, az = 0.39;
        double n = Math.sqrt(ax * ax + ay * ay + az * az);
        ax /= n; ay /= n; az /= n;
        // World bend perpendicular to the axis: axis x (0, 0, 1), scaled to strength 0.8.
        org.joml.Vector3f world = new org.joml.Vector3f((float) ay, (float) -ax, 0).normalize(0.8f);
        org.joml.Quaternionf rotation = PlumeFrame.axisRotation(ax, ay, az, new org.joml.Quaternionf());
        org.joml.Vector3f local = rotation.transformInverse(new org.joml.Vector3f(world));
        assertEquals(0, local.y, 1e-5, "a perpendicular bend has no axial (local Y) part");
        org.joml.Vector3f back = rotation.transform(new org.joml.Vector3f(local.x, 0, local.z));
        assertEquals(world.x, back.x, 1e-5);
        assertEquals(world.y, back.y, 1e-5);
        assertEquals(world.z, back.z, 1e-5);
        org.joml.Vector3f axis = rotation.transform(new org.joml.Vector3f(0, -1, 0));
        assertEquals(ax, axis.x, 1e-5, "local -Y is the plume axis");
    }

    @Test
    void altitudeExpansionWidensDiameterAndFadesDiamonds() {
        PlumeShape sea = shape(PlumeStyle.PLASMA, 20, 20);
        PlumeShape vac = shape(PlumeStyle.PLASMA, 20, 20);
        vac.expansionFactor = 1.0f;
        List<V> seaAll = record(sea, Lod.NEAR, 0.5f).vertices;
        int seaDiamonds = builder.diamondVerticesWritten();
        List<V> vacAll = record(vac, Lod.NEAR, 0.5f).vertices;
        int vacDiamonds = builder.diamondVerticesWritten();

        assertTrue(seaDiamonds > 0, "sea-level Plasma has shock diamonds");
        assertEquals(0, vacDiamonds, "vacuum-expanded Plasma loses shock diamonds");

        List<V> seaBody = shellSlice(seaAll, Lod.NEAR, 0);
        List<V> vacBody = shellSlice(vacAll, Lod.NEAR, 0);
        double maxSeaY = seaBody.stream().mapToDouble(v -> -v.y()).max().orElse(0);
        double maxVacY = vacBody.stream().mapToDouble(v -> -v.y()).max().orElse(0);
        assertEquals(maxSeaY, maxVacY, 1e-4, "plume does not get longer");
        double maxSeaR = seaBody.stream().mapToDouble(V::radial).max().orElse(0);
        double maxVacR = vacBody.stream().mapToDouble(V::radial).max().orElse(0);
        assertTrue(maxVacR > maxSeaR * 10, "vacuum diameter expands dramatically: " + maxVacR + " vs " + maxSeaR);
    }

    @Test
    void bendExpandsConeAndBoostsTipTurbulenceInAtmosphere() {
        float length = 20f;
        // Methalox: bent at sea level widens linearly from bendStart (0.25) by 5 deg half-angle and doubles tip whip.
        PlumeShape straight = shape(PlumeStyle.METHALOX, length, length);
        PlumeShape bentSea = bent(shape(PlumeStyle.METHALOX, length, length));
        List<V> sBody = shellSlice(record(straight, Lod.NEAR, 2.3f).vertices, Lod.NEAR, 0);
        List<V> bBody = shellSlice(record(bentSea, Lod.NEAR, 2.3f).vertices, Lod.NEAR, 0);

        // Before bendStart (t <= 0.25), rings stay completely unchanged.
        for (int i = 0; i < sBody.size(); i++) {
            double t = -sBody.get(i).y() / length;
            if (t <= PlumeMath.BEND_TAIL_START) {
                assertEquals(sBody.get(i), bBody.get(i), "ring before bend point unchanged at t=" + t);
            }
        }
        // At the tip (t = 1), mean ring radius around the ring centroid expands by ~15 * tan(5 deg) (~1.31 blocks).
        double straightTipR = ringMeanRadius(sBody, length);
        double bentTipR = ringMeanRadius(bBody, length);
        double expectedExtra = length * (1.0 - PlumeMath.BEND_TAIL_START) * Math.tan(Math.toRadians(5.0));
        assertTrue(bentTipR > straightTipR + expectedExtra * 0.65,
                "bent sea-level Methalox tip widens significantly: " + bentTipR + " vs " + straightTipR);

        // Tip whip grows up to ~2x at full atmospheric bend compared to straight.
        double straightMaxWhip = 0, bentMaxWhip = 0;
        double tipShift = PlumeMath.bendTipOffset(length, PlumeMath.BEND_TAIL_START, BEND_ANGLE);
        for (int w = 0; w < 20; w++) {
            float time = w * 0.1f + 0.03f;
            double[] sc = ringCentroid(shellSlice(record(straight, Lod.NEAR, time).vertices, Lod.NEAR, 0), length);
            double[] bc = ringCentroid(shellSlice(record(bentSea, Lod.NEAR, time).vertices, Lod.NEAR, 0), length);
            straightMaxWhip = Math.max(straightMaxWhip, Math.hypot(sc[0], sc[1]));
            bentMaxWhip = Math.max(bentMaxWhip, Math.hypot(bc[0] - tipShift, bc[1]));
        }
        assertEquals(straightMaxWhip * 2.0, bentMaxWhip, 0.15,
                "full atmospheric bend doubles tip turbulence (" + bentMaxWhip + " vs " + straightMaxWhip + ")");

        // In vacuum (expansionFactor = 1.0), aerodynamic drag tapers off: no extra bend cone expansion or extra whip.
        PlumeShape vacStraight = shape(PlumeStyle.METHALOX, length, length);
        vacStraight.expansionFactor = 1.0f;
        PlumeShape vacBent = bent(shape(PlumeStyle.METHALOX, length, length));
        vacBent.expansionFactor = 1.0f;
        assertEquals(
                ringMeanRadius(shellSlice(record(vacStraight, Lod.NEAR, 2.3f).vertices, Lod.NEAR, 0), length),
                ringMeanRadius(shellSlice(record(vacBent, Lod.NEAR, 2.3f).vertices, Lod.NEAR, 0), length),
                1e-3, "vacuum bend tapers aerodynamic cone expansion back to 0");

        // Plasma and Ion remain excluded from bend cone expansion and bend tip turbulence.
        for (PlumeStyle excluded : new PlumeStyle[] {PlumeStyle.PLASMA, PlumeStyle.ION}) {
            double rStraight = ringMeanRadius(
                    shellSlice(record(shape(excluded, length, length), Lod.NEAR, 2.3f).vertices, Lod.NEAR, 0), length);
            double rBent = ringMeanRadius(
                    shellSlice(record(bent(shape(excluded, length, length)), Lod.NEAR, 2.3f).vertices, Lod.NEAR, 0), length);
            assertEquals(rStraight, rBent, 1e-4, excluded + " excluded from bend cone expansion");
        }
    }

    /** Mean distance from the ring centroid on the ring at distance {@code d}. */
    private static double ringMeanRadius(List<V> shell, double d) {
        double[] c = ringCentroid(shell, d);
        double sum = 0;
        int n = 0;
        for (V v : shell) {
            if (Math.abs(-v.y() - d) < 1e-4) {
                sum += Math.hypot(v.x() - c[0], v.z() - c[1]);
                n++;
            }
        }
        assertTrue(n > 0, "no ring at d=" + d);
        return sum / n;
    }

    @Test
    void lodForDistanceToleratesSwappedThresholds() {
        assertEquals(Lod.NEAR, Lod.forDistance(10, 48, 128));
        assertEquals(Lod.MID, Lod.forDistance(64, 48, 128));
        assertEquals(Lod.FAR, Lod.forDistance(200, 48, 128));
        assertEquals(Lod.MID, Lod.forDistance(64, 128, 48));
    }
}
