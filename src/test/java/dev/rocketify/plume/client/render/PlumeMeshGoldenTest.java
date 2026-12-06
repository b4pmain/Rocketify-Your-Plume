package dev.rocketify.plume.client.render;

import dev.rocketify.plume.style.PlumeStyle;
import dev.rocketify.plume.style.StyleTable;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Pins the exact vertex stream of {@link PlumeMeshBuilder#build} for a fixed set of shapes, so refactors that must
 * not change the mesh can prove they are bit-exact.
 *
 * <p>The hashes were recorded from the unchanged 0.6.6 builder on the pinned Eclipse Adoptium 21 JDK
 * ({@code eclipse_adoptium-21-amd64-windows.2}). {@code Math.sin}, {@code Math.cos} and {@code Math.exp} may differ
 * by 1 ulp between JDK vendors, so a mismatch on another JDK is not necessarily a regression.
 */
class PlumeMeshGoldenTest {
    private static final float LENGTH = 20f;
    private static final float TIME = 3.37f;

    private static final long FNV_OFFSET = 0xCBF29CE484222325L;
    private static final long FNV_PRIME = 0x100000001B3L;

    /** FNV-1a 64-bit hash over the raw bits of x, y, z, u, v and the ARGB of every vertex {@code build} writes, in order. */
    static long streamHash(PlumeShape shape, Lod lod, float time) {
        long[] h = {FNV_OFFSET};
        new PlumeMeshBuilder().build(shape, lod, time, (x, y, z, argb, u, v) -> {
            long acc = h[0];
            acc = mix(acc, Float.floatToRawIntBits(x));
            acc = mix(acc, Float.floatToRawIntBits(y));
            acc = mix(acc, Float.floatToRawIntBits(z));
            acc = mix(acc, Float.floatToRawIntBits(u));
            acc = mix(acc, Float.floatToRawIntBits(v));
            acc = mix(acc, argb);
            h[0] = acc;
        });
        return h[0];
    }

    /** Feeds the 4 bytes of {@code value}, little-endian, into the FNV-1a state. */
    private static long mix(long h, int value) {
        for (int i = 0; i < 4; i++) {
            h ^= (value >>> (8 * i)) & 0xFF;
            h *= FNV_PRIME;
        }
        return h;
    }

    private static PlumeShape shape(PlumeStyle style) {
        PlumeShape s = new PlumeShape().reset();
        s.style = StyleTable.of(style);
        s.length = LENGTH;
        s.baseRadius = 1f;
        s.cut = LENGTH;
        s.seed = 12345;
        s.maxDiamonds = 8;
        s.power = 1f;
        s.brightness = 1f;
        s.textured = true;
        return s;
    }

    private static PlumeShape hit(PlumeShape s) {
        s.hit = true;
        s.cut = 0.6f * LENGTH;
        s.splashRadius = 6f;
        s.nx = 0f;
        s.ny = 1f;
        s.nz = 0f;
        return s;
    }

    private static void assertHash(long expected, PlumeShape s, Lod lod, String name) {
        long actual = streamHash(s, lod, TIME);
        assertEquals(expected, actual, () -> name + ": got 0x" + Long.toHexString(actual).toUpperCase() + "L");
    }

    @Test
    void plasmaNear() {
        assertHash(0x6D4460B6FEAE899L, shape(PlumeStyle.PLASMA), Lod.NEAR, "plasmaNear");
    }

    @Test
    void traditionalNear() {
        assertHash(0x3553543F43004D89L, shape(PlumeStyle.TRADITIONAL), Lod.NEAR, "traditionalNear");
    }

    @Test
    void rcsNear() {
        assertHash(0xEE7F03BC26FB14F9L, shape(PlumeStyle.RCS), Lod.NEAR, "rcsNear");
    }

    @Test
    void ionNear() {
        assertHash(0x4FD5109D09044209L, shape(PlumeStyle.ION), Lod.NEAR, "ionNear");
    }

    @Test
    void ventNear() {
        assertHash(0xE22F9B2DC10C193DL, shape(PlumeStyle.VENT), Lod.NEAR, "ventNear");
    }

    @Test
    void methaloxNear() {
        assertHash(0xFFAF17E6242163DL, shape(PlumeStyle.METHALOX), Lod.NEAR, "methaloxNear");
    }

    @Test
    void solidNear() {
        assertHash(0xD57A6C0778C184E1L, shape(PlumeStyle.SOLID), Lod.NEAR, "solidNear");
    }

    @Test
    void methaloxMidBent() {
        PlumeShape s = shape(PlumeStyle.METHALOX);
        s.bendX = 0.6f;
        s.bendZ = 0.8f;
        s.bendAngleRad = 0.5f;
        assertHash(0xF792BA04316AF645L, s, Lod.MID, "methaloxMidBent");
    }

    @Test
    void traditionalNearHit() {
        assertHash(0x39160E2F6BC588C1L, hit(shape(PlumeStyle.TRADITIONAL)), Lod.NEAR, "traditionalNearHit");
    }

    @Test
    void traditionalFarHit() {
        assertHash(0x57152B3D365B0D09L, hit(shape(PlumeStyle.TRADITIONAL)), Lod.FAR, "traditionalFarHit");
    }

    @Test
    void plasmaFar() {
        assertHash(0x2CDBA6E5D128411L, shape(PlumeStyle.PLASMA), Lod.FAR, "plasmaFar");
    }

    @Test
    void plasmaNearUntextured() {
        PlumeShape s = shape(PlumeStyle.PLASMA);
        s.textured = false;
        assertHash(0x313049619F5B7B59L, s, Lod.NEAR, "plasmaNearUntextured");
    }

    @Test
    void methaloxNearHalfPower() {
        PlumeShape s = shape(PlumeStyle.METHALOX);
        s.power = 0.5f;
        assertHash(0xD4F67A93DE038AE1L, s, Lod.NEAR, "methaloxNearHalfPower");
    }

    @Test
    void plasmaNearExpandedDim() {
        PlumeShape s = shape(PlumeStyle.PLASMA);
        s.expansionFactor = 0.5f;
        s.brightness = 0.7f;
        assertHash(0x3B0DBE53154BF97DL, s, Lod.NEAR, "plasmaNearExpandedDim");
    }

    @Test
    void ventMidLowPower() {
        PlumeShape s = shape(PlumeStyle.VENT);
        s.power = 0.3f;
        assertHash(0x9128444493E854B9L, s, Lod.MID, "ventMidLowPower");
    }
}
