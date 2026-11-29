package dev.rocketify.plume.style;

/** Tunable parameters of one plume style. Colours are ARGB; unused colours are 0. */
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
        boolean cloudTexture) {
}
