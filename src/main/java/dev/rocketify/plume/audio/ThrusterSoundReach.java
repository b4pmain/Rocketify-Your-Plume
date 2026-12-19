package dev.rocketify.plume.audio;

import dev.rocketify.plume.style.PlumeStyle;
import java.util.Locale;
import org.jetbrains.annotations.Nullable;

/**
 * Pure math for how far Rocketify engine sounds carry and how their pitch shifts with relative motion (Doppler).
 *
 * <p>CPS plays thruster sounds with Minecraft attenuation off and sets the volume itself each tick from a linear
 * {@code 1 - distance / range} fade over 100 blocks (x1.25 / x1.5 for multiblocks). Rocketify multiplies that range
 * per engine category and swaps the linear fade for a smoothstep one: it stays near full volume close up, and it
 * tails off gently into silence at the edge instead of cutting out.
 */
public final class ThrusterSoundReach {
    /** Speed of sound in blocks per second (1 block = 1 m, 343 m/s in air). */
    public static final double SPEED_OF_SOUND = 343.0;
    /** Minecraft clamps sound pitch to this range anyway; clamping here keeps the smoothing honest. */
    public static final float MIN_PITCH = 0.5f;
    public static final float MAX_PITCH = 2.0f;

    /** Distance in blocks over which air absorption drops high frequencies to 1/e. */
    public static final double HF_ABSORPTION_BLOCKS = 700.0;
    /** Floor for the high-frequency gain, so far engines still keep a little crackle. */
    public static final float MIN_HF_GAIN = 0.05f;

    private static final String SOUND_PREFIX = "thruster.";

    private ThrusterSoundReach() {
    }

    /** Range multiplier on CPS's 100-block reach for an engine category: 144x main engines (14.4 km), 12x RCS/Vent, 1x Ion. */
    public static float rangeMultiplier(@Nullable PlumeStyle style) {
        if (style == null) {
            return 1f;
        }
        return switch (style) {
            case PLASMA, METHALOX, TRADITIONAL, SOLID -> 144f;
            case RCS, VENT -> 12f;
            default -> 1f;
        };
    }

    /**
     * Engine category of a Rocketify sound event path such as {@code thruster.methalox.fire}, or {@code null} when the
     * path is not one of ours.
     */
    @Nullable
    public static PlumeStyle styleOfSoundPath(String path) {
        if (path == null || !path.startsWith(SOUND_PREFIX)) {
            return null;
        }
        int end = path.indexOf('.', SOUND_PREFIX.length());
        if (end < 0) {
            return null;
        }
        String name = path.substring(SOUND_PREFIX.length(), end).toUpperCase(Locale.ROOT);
        for (PlumeStyle s : PlumeStyle.values()) {
            if (s.name().equals(name)) {
                return s;
            }
        }
        return null;
    }

    /**
     * Soft distance falloff: 1 at the source, 0 at {@code fraction >= 1} (fraction = distance / audible range), with a
     * flat shoulder near the engine and a gentle tail at the edge (1 - smoothstep).
     */
    public static double softFalloff(double fraction) {
        if (fraction <= 0) {
            return 1.0;
        }
        if (fraction >= 1) {
            return 0.0;
        }
        return 1.0 - fraction * fraction * (3.0 - 2.0 * fraction);
    }

    /**
     * Doppler pitch for a radial velocity in blocks per second (positive = source and listener moving apart, which
     * lowers the pitch; negative = closing in, which raises it): {@code c / (c + v)}, clamped to Minecraft's
     * 0.5-2.0 range.
     */
    public static float dopplerPitch(double radialVelocity) {
        double v = Math.max(radialVelocity, -0.75 * SPEED_OF_SOUND);
        double pitch = SPEED_OF_SOUND / (SPEED_OF_SOUND + v);
        return (float) Math.max(MIN_PITCH, Math.min(MAX_PITCH, pitch));
    }

    /** Whether a category gets the distance low-pass (main engines only; Ion, RCS and Vent stay full-range). */
    public static boolean usesDistanceLowPass(@Nullable PlumeStyle style) {
        return style == PlumeStyle.PLASMA || style == PlumeStyle.METHALOX || style == PlumeStyle.TRADITIONAL
                || style == PlumeStyle.SOLID;
    }

    /**
     * High-frequency gain for an OpenAL low-pass at {@code distance} blocks: air absorbs treble with distance, so a
     * far engine is mostly rumble. 1 at the engine, about 0.87 at 100 blocks, 0.24 at 1,000, floored at
     * {@link #MIN_HF_GAIN}.
     */
    public static float highFrequencyGain(double distance) {
        if (distance <= 0) {
            return 1f;
        }
        return (float) Math.max(MIN_HF_GAIN, Math.exp(-distance / HF_ABSORPTION_BLOCKS));
    }

    /** 1 / golden ratio: successive multiples, taken mod 1, are as evenly spread as any sequence can be. */
    public static final double GOLDEN_FRACTION = 0.6180339887498949;

    /**
     * Where loop start number {@code k} begins in its clip, as a fraction in [0, 1): {@code frac(k / phi)}. Any run of
     * consecutive starts is spread almost evenly (three-gap theorem): eight engines igniting together land at least
     * 9% of the clip apart, about 100 ms even on the shortest loop (Solid, 1.118 s).
     */
    public static float loopStartFraction(long k) {
        double f = (k * GOLDEN_FRACTION) % 1.0;
        return (float) (f < 0 ? f + 1.0 : f);
    }

    /** Length in seconds of a PCM buffer, or 0 when the format is unusable. */
    public static double clipSeconds(int sizeBytes, int bits, int channels, int frequency) {
        if (sizeBytes <= 0 || bits < 8 || channels <= 0 || frequency <= 0) {
            return 0;
        }
        return sizeBytes / (double) (bits / 8 * channels) / frequency;
    }
}
