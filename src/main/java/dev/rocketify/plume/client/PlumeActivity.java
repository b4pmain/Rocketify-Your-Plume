package dev.rocketify.plume.client;

import dev.propulsionteam.propulsionsimulated.content.thruster.AbstractThrusterBlockEntity;
import dev.propulsionteam.propulsionsimulated.content.thruster.thruster.ThrusterBlockEntity;
import dev.propulsionteam.propulsionsimulated.content.thruster.thruster.creative_thruster.CreativeThrusterBlockEntity;
import dev.propulsionteam.propulsionsimulated.content.thruster.ion_thruster.IonThrusterBlockEntity;
import dev.propulsionteam.propulsionsimulated.content.thruster.solid_fuel_thruster.SolidFuelThrusterBlockEntity;
import dev.propulsionteam.propulsionsimulated.content.thruster.vector_thruster.creative_vector_thruster.CreativeVectorThrusterBlockEntity;
import dev.propulsionteam.propulsionsimulated.content.thruster.vector_thruster.liquid_vector_thruster.LiquidVectorThrusterBlockEntity;

/** Decides whether a thruster should currently emit a plume. */
public final class PlumeActivity {

    private PlumeActivity() {
    }

    /** Returns true when the thruster is a driven controller with power or fading out, and has fuel for its type. */
    public static boolean isActive(AbstractThrusterBlockEntity be) {
        if (!be.isController() || be.getUnobstructedBlocks() <= 0) {
            return false;
        }
        if (!(be.getPower() > 1e-5f || be.isFadingOut())) {
            return false;
        }
        return hasFuel(be);
    }

    /** Checks fuel by subclass; order matters because creative and liquid vector extend the ion type. */
    private static boolean hasFuel(AbstractThrusterBlockEntity be) {
        if (be instanceof SolidFuelThrusterBlockEntity solid) {
            return solid.getBurnTime() > 0 && solid.validFuel();
        }
        if (be instanceof LiquidVectorThrusterBlockEntity liquidVector) {
            return liquidVector.validFluid();
        }
        if (be instanceof CreativeVectorThrusterBlockEntity || be instanceof CreativeThrusterBlockEntity) {
            return true;
        }
        if (be instanceof IonThrusterBlockEntity ion) {
            return ion.getFuelAmountMb() > 0;
        }
        if (be instanceof ThrusterBlockEntity thruster) {
            return thruster.validFluid();
        }
        return be.isVisuallyActive();
    }
}
