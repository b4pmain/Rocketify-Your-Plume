package dev.rocketify.plume.style;

import dev.rocketify.plume.math.PlumeMath;

/** The single table of style parameters; starting values, to be tuned in game. */
public final class StyleTable {
    private static final StyleParams[] TABLE = new StyleParams[PlumeStyle.values().length];

    static {
        // Columns: width, length, profile, endScale, diamonds,
        //          core (unused since v0.2), body, sheath, diamond, fringe, bodyAlpha, scrollSpeed, cloudTexture,
        //          streaks, streakA, streakB, streakC, streakAlpha,
        //          diamondZoneEnd, tailChaos, powerFlutter, tailStreakBoost, axialGradient, nozzleArgb, midArgb, tailArgb,
        //          tipAlphaScale, baseExpansionDeg, baseExpansionStartT, nozzleGlow.
        // Plasma: classic v0.4.0 methalox-blue-purple look, subtle random orange/blue/purple streaks.
        TABLE[PlumeStyle.PLASMA.ordinal()] = new StyleParams(1f, 1f, ProfileKind.DIAMOND_WAIST, 1f, true,
                0xFFEDE6FF, 0xFF7A7CFF, 0xFF5A3CC8, 0xFFF2ECFF, 0xFFFF8A70, 0.9f, 1.0f, false,
                true, 0xFFFF9A3C, 0xFF55A8FF, 0xFFB066FF, 0.35f,
                PlumeMath.DIAMOND_ZONE_END, 1.0f, false, false, false, 0, 0, 0, 1.0f, 0f, 0f, true);
        // Methalox (Raptor 3): deep indigo-blue near nozzle (0..1/8) -> original purple (2/8..4/8)
        // -> Traditional orange/purple mix (5/8..8/8), exaggerated tail streaks and 5/8+ raging power^2 flutter.
        TABLE[PlumeStyle.METHALOX.ordinal()] = new StyleParams(1f, 1f, ProfileKind.DIAMOND_WAIST, 1f, true,
                0xFFEDE6FF, 0xFF7A7CFF, 0xFF5A3CC8, 0xFFF2ECFF, 0xFFFF8A70, 0.9f, 1.0f, false,
                true, 0xFFFF9A3C, 0xFF55A8FF, 0xFFB066FF, 0.42f,
                PlumeMath.DIAMOND_ZONE_END, 2.2f, true, true, true, 0xFF4B5BFF, 0xFF7E6AFF, 0xFFFF8238, 1.0f, 0f, 0f, true);
        // Traditional: orange fire with intense oxidizer blue/purple streaks, exaggerated tail streaks and 5/8+ raging flutter.
        TABLE[PlumeStyle.TRADITIONAL.ordinal()] = new StyleParams(1f, 1f, ProfileKind.DIAMOND_WAIST, 1f, true,
                0xFFFFF4D8, 0xFFFF8A2A, 0xFFB0401A, 0xFFFFF6C8, 0xFFFF7A1A, 0.95f, 1.0f, false,
                true, 0xFF3E94FF, 0xFFA84CFF, 0xFF6B5CFF, 0.85f,
                PlumeMath.DIAMOND_ZONE_END, 2.2f, true, true, false, 0, 0, 0, 1.0f, 0f, 0f, true);
        // Solid: extracted from original Traditional; 3/8 Mach diamonds then chaotic fiery fury.
        TABLE[PlumeStyle.SOLID.ordinal()] = new StyleParams(1f, 1f, ProfileKind.DIAMOND_WAIST, 1f, true,
                0xFFFFF4D8, 0xFFFF9A2E, 0xFFC44A18, 0xFFFFF0B8, 0xFFFF7A1A, 0.95f, 1.05f, false,
                true, 0xFFFFD86B, 0xFFFF7A22, 0xFFFFB240, 0.78f,
                0.375, 2.8f, true, true, false, 0, 0, 0, 1.0f, 0f, 0f, true);
        // RCS: first half normal with shock diamonds, back half fans out at 10 deg at <= expansionMinY,
        // creeping smoothly back to the nozzle/throat up to 45 deg in vacuum; no bright white throat disc.
        TABLE[PlumeStyle.RCS.ordinal()] = new StyleParams(0.5f, 0.5f, ProfileKind.DIAMOND_WAIST, 1f, true,
                0xFFFFFFFF, 0xFFF2F4FF, 0xFFC8CCD8, 0xFFFFFFFF, 0xFFDDE4FF, 0.48f, 1.4f, false,
                false, 0, 0, 0, 0f,
                0.5, 1.0f, false, false, false, 0, 0, 0, 2f / 3f, 10f, 0.5f, false);
        TABLE[PlumeStyle.ION.ordinal()] = new StyleParams(0.6f, 0.7f, ProfileKind.WIDENING, 2.0f, false,
                0xFFEAF2FF, 0xFF9EC4FF, 0xFF6C8CD0, 0, 0, 0.5f, 0.8f, false,
                false, 0, 0, 0, 0f,
                PlumeMath.DIAMOND_ZONE_END, 1.0f, false, false, false, 0, 0, 0, 1.0f, 0f, 0f, false);
        TABLE[PlumeStyle.VENT.ordinal()] = new StyleParams(1f, 1f, ProfileKind.WIDENING, 2.5f, false,
                0xFFF4F4F4, 0xFFE6E6E6, 0xFFCCCCCC, 0, 0, 0.6f, 0.4f, true,
                false, 0, 0, 0, 0f,
                PlumeMath.DIAMOND_ZONE_END, 1.0f, false, false, false, 0, 0, 0, 1.0f, 0f, 0f, false);
        TABLE[PlumeStyle.NONE.ordinal()] = new StyleParams(0f, 0f, ProfileKind.WIDENING, 1f, false,
                0, 0, 0, 0, 0, 0f, 0f, false,
                false, 0, 0, 0, 0f,
                0, 1.0f, false, false, false, 0, 0, 0, 1.0f, 0f, 0f, false);
    }

    private StyleTable() {
    }

    public static StyleParams of(PlumeStyle style) {
        return TABLE[style.ordinal()];
    }

    /** Largest radius relative to the start radius: 1.4 for the diamond waist profile, else the end scale. */
    public static double peakRadiusFactor(StyleParams params) {
        return params.profile() == ProfileKind.DIAMOND_WAIST ? PlumeMath.DIAMOND_PEAK : params.endScale();
    }
}
