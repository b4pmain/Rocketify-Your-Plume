package dev.rocketify.plume.style;

import org.jetbrains.annotations.Nullable;

/** Implemented on CPS thruster block entities by a mixin; stores the player-chosen plume style. */
public interface RocketifyStyleHolder {
    /** The style set with the Rocketify Plume item, or null when none was chosen. */
    @Nullable
    PlumeStyle rocketify$explicitStyle();

    void rocketify$setStyle(PlumeStyle style);
}
