package dev.rocketify.plume.config;

/** View distance the thruster renderers report while the override is on. */
public final class RenderDistance {
    private static final int FALLBACK = 256;

    private RenderDistance() {
    }

    /** {@code maxRenderDistance}, or 256 if the client config is not loaded yet. No allocation. */
    public static int viewDistance() {
        try {
            return ClientConfig.MAX_RENDER_DISTANCE.get();
        } catch (IllegalStateException e) {
            return FALLBACK;
        }
    }
}
