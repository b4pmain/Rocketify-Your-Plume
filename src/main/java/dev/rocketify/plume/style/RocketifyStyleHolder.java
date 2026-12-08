package dev.rocketify.plume.style;

import dev.rocketify.plume.audio.ThrusterSoundVariant;
import org.jetbrains.annotations.Nullable;

/** Implemented on CPS thruster block entities by a mixin; stores the player-chosen plume style and audio override. */
public interface RocketifyStyleHolder {
    /** The style set with the Rocketify Plume item, or null when none was chosen. */
    @Nullable
    PlumeStyle rocketify$explicitStyle();

    void rocketify$setStyle(PlumeStyle style);

    /** The audio variant set with "Rocket-tify your Thruster", or null when unset (follows plume style). */
    @Nullable
    ThrusterSoundVariant rocketify$explicitAudio();

    void rocketify$setAudio(@Nullable ThrusterSoundVariant variant);
}
