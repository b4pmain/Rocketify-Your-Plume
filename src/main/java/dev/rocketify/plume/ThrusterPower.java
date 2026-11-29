package dev.rocketify.plume;

import dev.propulsionteam.propulsionsimulated.content.thruster.AbstractThrusterBlockEntity;

/** Derives the visual power level of a thruster for plume rendering. Common code: no client references. */
public final class ThrusterPower {

    private ThrusterPower() {
    }

    /**
     * Returns the power level in [0,1] to draw: CPS's effective throttle, i.e. the commanded (or, while fading
     * out, the remembered) power times the startup progress. It ramps up over startup, ramps down over a fade and
     * equals {@code getPower()} once startup has completed.
     */
    public static float visual(AbstractThrusterBlockEntity be) {
        return clamp(be.getEffectiveThrottle());
    }

    /** Clamps to [0,1]; NaN and non-positive values give 0. */
    static float clamp(float v) {
        if (!(v > 0f)) {
            return 0f;
        }
        return Math.min(1f, v);
    }
}
