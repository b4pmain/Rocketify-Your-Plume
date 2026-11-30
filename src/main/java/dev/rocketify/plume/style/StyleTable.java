package dev.rocketify.plume.style;

/** The single table of style parameters; starting values, to be tuned in game. */
public final class StyleTable {
    private static final StyleParams[] TABLE = new StyleParams[PlumeStyle.values().length];

    static {
        TABLE[PlumeStyle.PLASMA.ordinal()] = new StyleParams(1f, 1f, ProfileKind.DIAMOND_WAIST, 1f, true,
                0xFFE8F0FF, 0xFF6FA8FF, 0xFF3050C0, 0xFFFFFFFF, 0xFFFF9A3C, 0.75f, 1.0f, false);
        TABLE[PlumeStyle.TRADITIONAL.ordinal()] = new StyleParams(1f, 1f, ProfileKind.DIAMOND_WAIST, 1f, true,
                0xFFFFF4D8, 0xFFFF8A2A, 0xFFB0401A, 0xFFFFF6C8, 0xFFFF7A1A, 0.8f, 1.0f, false);
        TABLE[PlumeStyle.RCS.ordinal()] = new StyleParams(0.5f, 0.5f, ProfileKind.DIAMOND_WAIST, 1f, true,
                0xFFFFFFFF, 0xFFF2F4FF, 0xFFC8CCD8, 0xFFFFFFFF, 0xFFDDE4FF, 0.7f, 1.4f, false);
        TABLE[PlumeStyle.ION.ordinal()] = new StyleParams(0.6f, 0.7f, ProfileKind.WIDENING, 2.0f, false,
                0xFFEAF2FF, 0xFF9EC4FF, 0xFF6C8CD0, 0, 0, 0.35f, 0.8f, false);
        TABLE[PlumeStyle.VENT.ordinal()] = new StyleParams(1f, 1f, ProfileKind.WIDENING, 2.5f, false,
                0xFFF4F4F4, 0xFFE6E6E6, 0xFFCCCCCC, 0, 0, 0.45f, 0.4f, true);
        TABLE[PlumeStyle.NONE.ordinal()] = new StyleParams(0f, 0f, ProfileKind.WIDENING, 1f, false,
                0, 0, 0, 0, 0, 0f, 0f, false);
    }

    private StyleTable() {
    }

    public static StyleParams of(PlumeStyle style) {
        return TABLE[style.ordinal()];
    }

    /** Largest radius relative to the start radius: 2.0 for the diamond waist profile, else the end scale. */
    public static double peakRadiusFactor(StyleParams params) {
        return params.profile() == ProfileKind.DIAMOND_WAIST ? 2.0 : params.endScale();
    }
}
