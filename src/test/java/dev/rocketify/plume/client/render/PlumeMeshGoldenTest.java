package dev.rocketify.plume.client.render;

import dev.rocketify.plume.style.PlumeStyle;
import dev.rocketify.plume.style.StyleTable;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Pins the exact vertex stream of {@link PlumeMeshBuilder#build} for a fixed set of shapes, so refactors that must
 * not change the mesh can prove they are bit-exact.
 *
 * <p>The hashes were first recorded from the unchanged 0.6.6 builder, and re-pinned in 0.7.0 when the flutter,
 * splash and diamond flicker became smooth in time (before re-pinning, the 0.6.6 hashes were reproduced with the old
 * jitter rates and a zero blend fraction). All on the pinned Eclipse Adoptium 21 JDK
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
        assertHash(0xEC4683DDFFE8CBCDL, shape(PlumeStyle.PLASMA), Lod.NEAR, "plasmaNear");
    }

    @Test
    void traditionalNear() {
        assertHash(0x1AF7EF634284425DL, shape(PlumeStyle.TRADITIONAL), Lod.NEAR, "traditionalNear");
    }

    @Test
    void rcsNear() {
        assertHash(0x5EBF6877F0DC6B21L, shape(PlumeStyle.RCS), Lod.NEAR, "rcsNear");
    }

    @Test
    void ionNear() {
        assertHash(0xDF2C3E5F7C2572C5L, shape(PlumeStyle.ION), Lod.NEAR, "ionNear");
    }

    @Test
    void ventNear() {
        assertHash(0x14CE6FCAD2B2F019L, shape(PlumeStyle.VENT), Lod.NEAR, "ventNear");
    }

    @Test
    void methaloxNear() {
        assertHash(0xFE6296BC8665DF19L, shape(PlumeStyle.METHALOX), Lod.NEAR, "methaloxNear");
    }

    @Test
    void solidNear() {
        assertHash(0x4A08542D2D845315L, shape(PlumeStyle.SOLID), Lod.NEAR, "solidNear");
    }

    @Test
    void methaloxMidBent() {
        PlumeShape s = shape(PlumeStyle.METHALOX);
        s.bendX = 0.6f;
        s.bendZ = 0.8f;
        s.bendAngleRad = 0.5f;
        assertHash(0x1B0DDF04EAE51641L, s, Lod.MID, "methaloxMidBent");
    }

    @Test
    void traditionalNearHit() {
        assertHash(0xFA3CD73C876D5EF1L, hit(shape(PlumeStyle.TRADITIONAL)), Lod.NEAR, "traditionalNearHit");
    }

    @Test
    void traditionalFarHit() {
        assertHash(0x68DA8C8A903D6849L, hit(shape(PlumeStyle.TRADITIONAL)), Lod.FAR, "traditionalFarHit");
    }

    @Test
    void plasmaFar() {
        assertHash(0xFC79D71D17E56F35L, shape(PlumeStyle.PLASMA), Lod.FAR, "plasmaFar");
    }

    @Test
    void plasmaNearUntextured() {
        PlumeShape s = shape(PlumeStyle.PLASMA);
        s.textured = false;
        assertHash(0x228C8AB2BC40AAD9L, s, Lod.NEAR, "plasmaNearUntextured");
    }

    @Test
    void methaloxNearHalfPower() {
        PlumeShape s = shape(PlumeStyle.METHALOX);
        s.power = 0.5f;
        assertHash(0x9972DA71A80021B1L, s, Lod.NEAR, "methaloxNearHalfPower");
    }

    @Test
    void plasmaNearExpandedDim() {
        PlumeShape s = shape(PlumeStyle.PLASMA);
        s.expansionFactor = 0.5f;
        s.brightness = 0.7f;
        assertHash(0x135B81919B2CCA81L, s, Lod.NEAR, "plasmaNearExpandedDim");
    }

    @Test
    void ventMidLowPower() {
        PlumeShape s = shape(PlumeStyle.VENT);
        s.power = 0.3f;
        assertHash(0xEEA511E7971A8DF1L, s, Lod.MID, "ventMidLowPower");
    }
}
