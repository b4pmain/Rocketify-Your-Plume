package dev.rocketify.plume.style;

/** Coarse thruster category used to pick the default style. */
public enum ThrusterKind {
    ION, SOLID, OTHER;

    public PlumeStyle defaultStyle() {
        return switch (this) {
            case ION -> PlumeStyle.ION;
            case SOLID -> PlumeStyle.TRADITIONAL;
            case OTHER -> PlumeStyle.PLASMA;
        };
    }
}
