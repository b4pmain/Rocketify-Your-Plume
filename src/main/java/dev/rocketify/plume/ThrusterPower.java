package dev.rocketify.plume;

import dev.propulsionteam.propulsionsimulated.content.thruster.AbstractThrusterBlockEntity;

/** Derives the visual power level of a thruster for plume rendering. */
public final class ThrusterPower {

    private ThrusterPower() {
    }

    /** Returns the power level in [0,1] to draw: effective throttle while fading out, otherwise power. */
    public static float visual(AbstractThrusterBlockEntity be) {
        float value = be.isFadingOut() ? be.getEffectiveThrottle() : be.getPower();
        return Math.max(0f, Math.min(1f, value));
    }
}
