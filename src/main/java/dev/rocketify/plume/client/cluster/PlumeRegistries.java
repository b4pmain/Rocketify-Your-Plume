package dev.rocketify.plume.client.cluster;

import dev.rocketify.plume.client.collision.PlumeCollision;
import dev.rocketify.plume.client.render.RocketifyPlumeRenderer;
import dev.rocketify.plume.config.ClientConfig;

/**
 * Holds the client {@link PlumeRegistry}, wired to {@link ClientConfig} and to {@link PlumeCollision} as its
 * per-cluster hook. Kept apart from the registry so the registry stays free of Minecraft types.
 */
public final class PlumeRegistries {
    private PlumeRegistries() {
    }

    /** The client registry. Created on first use. */
    public static PlumeRegistry instance() {
        return Holder.INSTANCE;
    }

    private static final class Holder {
        static final PlumeRegistry INSTANCE = new PlumeRegistry(
                () -> ClientConfig.CLUSTER_RADIUS.get(),
                () -> ClientConfig.CLUSTER_MAX_ANGLE_DEG.get(),
                () -> ClientConfig.CLUSTER_REBUILD_TICKS.get(),
                () -> ClientConfig.CLUSTER_WIDTH_SCALE.get(),
                RocketifyPlumeRenderer::lengthOf,
                () -> ClientConfig.FADE_TICKS.get(),
                PlumeCollision::update);
    }
}
