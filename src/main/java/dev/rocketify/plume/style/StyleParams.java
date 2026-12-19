package dev.rocketify.plume.style;

/**
 * Tunable parameters of one plume style. Colours are ARGB; unused colours are 0.
 * {@code coreArgb} is no longer drawn (v0.2 removed the core shell) and is kept for record compatibility.
 * {@code streaks} turns on the streak shell (Plasma and Traditional), whose random flowing lines pick from
 * {@code streakArgbA}, {@code streakArgbB} and {@code streakArgbC} at opacity {@code streakAlpha}.
 * {@code flowStretch} lengthens the flowing texture along the plume (1 = unchanged): bigger, slower-looking lumps
 * that can scroll fast in blocks per second without aliasing into a backward-turning vortex at low frame rates.
 */
public record StyleParams(
        float widthMul,
        float lengthMul,
        ProfileKind profile,
        float endScale,
        boolean diamonds,
        int coreArgb,
        int bodyArgb,
        int sheathArgb,
        int diamondArgb,
        int fringeArgb,
        float bodyAlpha,
        float scrollSpeed,
        boolean cloudTexture,
        boolean streaks,
        int streakArgbA,
        int streakArgbB,
        int streakArgbC,
        float streakAlpha,
        double diamondZoneEnd,
        float tailChaos,
        boolean powerFlutter,
        boolean tailStreakBoost,
        boolean axialGradient,
        int nozzleArgb,
        int midArgb,
        int tailArgb,
        float nozzleAlphaScale,
        float baseExpansionDeg,
        boolean nozzleGlow,
        float flowStretch,
        int splashArgb) {
}
