package dev.rocketify.plume.audio;

import dev.rocketify.plume.style.PlumeStyle;
import org.jetbrains.annotations.Nullable;

/**
 * What Rocketify does to one playing thruster sound, resolved once from its sound event id. Replaces magic sentinel
 * floats: a sound is either {@link #NOT_OURS} (CPS's own sounds, left exactly as CPS plays them) or a Rocketify
 * engine sound with a category, a range multiplier and a low-pass flag.
 *
 * @param style      engine category, or null for {@link #NOT_OURS}
 * @param reach      multiplier on CPS's audible range (1 = unchanged)
 * @param lowPass    whether the distance low-pass applies
 */
public record ThrusterSoundTraits(@Nullable PlumeStyle style, float reach, boolean lowPass) {
    public static final ThrusterSoundTraits NOT_OURS = new ThrusterSoundTraits(null, 1f, false);

    /** Traits for a sound event id; anything outside {@code modId} or not a thruster path is {@link #NOT_OURS}. */
    public static ThrusterSoundTraits of(String modId, String namespace, String path) {
        PlumeStyle style = modId.equals(namespace) ? ThrusterSoundReach.styleOfSoundPath(path) : null;
        if (style == null) {
            return NOT_OURS;
        }
        return new ThrusterSoundTraits(style, ThrusterSoundReach.rangeMultiplier(style),
                ThrusterSoundReach.usesDistanceLowPass(style));
    }

    /** True for Rocketify engine sounds (Doppler pitch and the loop start offset apply). */
    public boolean ours() {
        return style != null;
    }

    /** True when the range is extended, which also swaps in the soft falloff curve. */
    public boolean extendsRange() {
        return reach > 1f;
    }
}
