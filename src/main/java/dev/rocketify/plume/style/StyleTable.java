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
        //          nozzleAlphaScale, baseExpansionDeg, nozzleGlow, flowStretch, splashArgb.
        // Plasma: classic methalox-blue-purple look, subtle random orange/blue/purple streaks (visibility cut 35% for daylight shaders).
        TABLE[PlumeStyle.PLASMA.ordinal()] = new StyleParams(1f, 1f, ProfileKind.DIAMOND_WAIST, 1f, true,
                0xFFEDE6FF, 0xFF7A7CFF, 0xFF5A3CC8, 0xA6F2ECFF, 0xA6FF8A70, 0.585f, 1.0f, false,
                true, 0xFFFF9A3C, 0xFF55A8FF, 0xFFB066FF, 0.35f,
                PlumeMath.DIAMOND_ZONE_END, 1.0f, false, false, false, 0, 0, 0, 1.0f, 0f, true, 1f, 0);
        // Methalox (Raptor 3): deep indigo-blue near nozzle (0..1/8) -> purple (2/8..4/8) -> orange/purple mix (5/8..8/8),
        // visibility cut 35% for daylight shaders, and vibrant orange ground-burn collision splash overpowering the purple.
        TABLE[PlumeStyle.METHALOX.ordinal()] = new StyleParams(1f, 1f, ProfileKind.DIAMOND_WAIST, 1f, true,
                0xFFEDE6FF, 0xFF7A7CFF, 0xFF5A3CC8, 0xA6F2ECFF, 0xA6FF8A70, 0.585f, 1.0f, false,
                true, 0xFFFF9A3C, 0xFF55A8FF, 0xFFB066FF, 0.42f,
                PlumeMath.DIAMOND_ZONE_END, 2.2f, true, true, true, 0xFF4B5BFF, 0xFF7E6AFF, 0xFFFF8238, 1.0f, 0f, true, 1f, 0xFFFF7A18);
        // Traditional: orange fire with intense oxidizer blue/purple streaks, visibility cut 35% for daylight shaders.
        TABLE[PlumeStyle.TRADITIONAL.ordinal()] = new StyleParams(1f, 1f, ProfileKind.DIAMOND_WAIST, 1f, true,
                0xFFFFF4D8, 0xFFFF8A2A, 0xFFB0401A, 0xA6FFF6C8, 0xA6FF7A1A, 0.6175f, 1.0f, false,
                true, 0xFF3E94FF, 0xFFA84CFF, 0xFF6B5CFF, 0.85f,
                PlumeMath.DIAMOND_ZONE_END, 2.2f, true, true, false, 0, 0, 0, 1.0f, 0f, true, 1f, 0);
        // Solid: extracted from original Traditional; 3/8 Mach diamonds then chaotic fiery fury.
        TABLE[PlumeStyle.SOLID.ordinal()] = new StyleParams(1f, 1f, ProfileKind.DIAMOND_WAIST, 1f, true,
                0xFFFFF4D8, 0xFFFF9A2E, 0xFFC44A18, 0xFFFFF0B8, 0xFFFF7A1A, 0.95f, 1.05f, false,
                true, 0xFFFFD86B, 0xFFFF7A22, 0xFFFFB240, 0.78f,
                0.375, 2.8f, true, true, false, 0, 0, 0, 1.0f, 0f, true, 1f, 0);
        // RCS: cold-gas thruster — tight 3 deg full-cone spread (1.5 deg half-angle, up to 45 deg in vacuum),
        // 2-3 faint shock diamonds, lightly cloudy translucent nozzle intensifying into dense misty white gas cloud.
        // scrollSpeed 0.35 keeps cloud UV flow (~11.2 cycles/s) well below Nyquist so it always flows outward.
        TABLE[PlumeStyle.RCS.ordinal()] = new StyleParams(0.5f, 0.5f, ProfileKind.DIAMOND_WAIST, 1f, true,
                0xFFFFFFFF, 0xFFE8F2FF, 0xFFAEC8E0, 0x44D8F0FF, 0x44A8D8FF, 0.45f, 0.35f, true,
                false, 0, 0, 0, 0f,
                0.36, 1.45f, true, false, true, 0xFF78B4E8, 0xFFCCE6FA, 0xFFF2F8FF, 0.22f, 1.5f, false, 1f, 0);
        TABLE[PlumeStyle.ION.ordinal()] = new StyleParams(0.6f, 0.7f, ProfileKind.WIDENING, 2.0f, false,
                0xFFEAF2FF, 0xFF9EC4FF, 0xFF6C8CD0, 0, 0, 0.5f, 0.8f, false,
                false, 0, 0, 0, 0f,
                PlumeMath.DIAMOND_ZONE_END, 1.0f, false, false, false, 0, 0, 0, 1.0f, 0f, false, 1f, 0);
        // Vent: white cold-gas jet like a fire extinguisher. A 3 deg full-cone opening (1.5 deg half-angle, up to
        // 45 deg in vacuum) replaces the old 2.5x widening; billowy turbulence along the whole length (see
        // PlumeMeshBuilder.CLOUD_CHAOS_START) instead of a smooth tube; a faint white sheath instead of the grey
        // outline; translucent at the nozzle, thickening into a dense cloud. flowStretch 4 makes the texture lumps 4x
        // longer, so it can flow outward at about 16 blocks/s (scrollSpeed 0.0625) without the backward-vortex
        // aliasing a fast, fine texture gets at 20-60 FPS.
        TABLE[PlumeStyle.VENT.ordinal()] = new StyleParams(1f, 1f, ProfileKind.WIDENING, 1f, false,
                0xFFF4F4F4, 0xFFF4F6F8, 0x80EEF2F6, 0, 0, 0.62f, 0.0625f, true,
                false, 0, 0, 0, 0f,
                PlumeMath.DIAMOND_ZONE_END, 1.7f, false, false, true, 0xFFFFFFFF, 0xFFF3F6F9, 0xFFE6EBF0, 0.5f, 1.5f,
                false, 4f, 0);
        TABLE[PlumeStyle.NONE.ordinal()] = new StyleParams(0f, 0f, ProfileKind.WIDENING, 1f, false,
                0, 0, 0, 0, 0, 0f, 0f, false,
                false, 0, 0, 0, 0f,
                0, 1.0f, false, false, false, 0, 0, 0, 1.0f, 0f, false, 1f, 0);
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
