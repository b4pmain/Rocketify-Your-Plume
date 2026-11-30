package dev.rocketify.plume.style;

/**
 * Tunable parameters of one plume style. Colours are ARGB; unused colours are 0.
 * {@code coreArgb} is no longer drawn (v0.2 removed the core shell) and is kept for record compatibility.
 * {@code streaks} turns on the streak shell, whose columns alternate between {@code streakArgbA} and
 * {@code streakArgbB}.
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
        int streakArgbB) {
}
