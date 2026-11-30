package dev.rocketify.plume.style;

import java.util.Locale;

/** The selectable plume looks, in cycle order. */
public enum PlumeStyle {
    PLASMA, TRADITIONAL, RCS, ION, VENT, NONE;

    private static final PlumeStyle[] VALUES = values();

    public PlumeStyle next() {
        return VALUES[(ordinal() + 1) % VALUES.length];
    }

    public PlumeStyle prev() {
        return VALUES[(ordinal() + VALUES.length - 1) % VALUES.length];
    }

    public byte id() {
        return (byte) ordinal();
    }

    /** Out-of-range ids fall back to {@link #PLASMA}. */
    public static PlumeStyle byId(int id) {
        return id >= 0 && id < VALUES.length ? VALUES[id] : PLASMA;
    }

    public String langKey() {
        return "rocketify_plume.style." + name().toLowerCase(Locale.ROOT);
    }
}
