package dev.rocketify.plume.style;

import dev.propulsionteam.propulsionsimulated.content.thruster.AbstractThrusterBlockEntity;
import dev.propulsionteam.propulsionsimulated.content.thruster.ion_thruster.IonThrusterBlockEntity;
import dev.propulsionteam.propulsionsimulated.content.thruster.solid_fuel_thruster.SolidFuelThrusterBlockEntity;
import dev.propulsionteam.propulsionsimulated.content.thruster.vector_thruster.VectorThrusterBlockEntity;

/** Resolves the plume style of a CPS thruster. */
public final class ThrusterStyles {
    private ThrusterStyles() {
    }

    public static ThrusterKind kindOf(AbstractThrusterBlockEntity be) {
        Class<?> c = be.getClass();
        if (c == IonThrusterBlockEntity.class || c == VectorThrusterBlockEntity.class) {
            return ThrusterKind.ION;
        }
        if (be instanceof SolidFuelThrusterBlockEntity) {
            return ThrusterKind.SOLID;
        }
        return ThrusterKind.OTHER;
    }

    public static PlumeStyle effectiveStyle(AbstractThrusterBlockEntity be) {
        PlumeStyle explicit = ((RocketifyStyleHolder) be).rocketify$explicitStyle();
        return explicit != null ? explicit : kindOf(be).defaultStyle();
    }
}
