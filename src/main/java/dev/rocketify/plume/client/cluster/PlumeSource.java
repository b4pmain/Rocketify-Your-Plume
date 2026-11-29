package dev.rocketify.plume.client.cluster;

import dev.rocketify.plume.style.PlumeStyle;

/**
 * One plume emitter as seen by the cluster registry. No Minecraft types, so the registry can be unit tested.
 * Positions are in the coordinates of {@link #frame()}.
 */
public interface PlumeSource {
    /** False once the emitter is gone (removed, or its level unloaded). */
    boolean alive();

    /** False when the emitter should not currently draw a plume. */
    boolean active();

    /** The space positions are measured in: the containing sublevel, or the level for static emitters. */
    Object frame();

    /** Stable ordering key; the lowest key in a cluster is its leader. */
    long sortKey();

    /** Nozzle position in frame-local coordinates. */
    double nx();

    double ny();

    double nz();

    /** Unit exhaust direction in frame-local coordinates. */
    double dx();

    double dy();

    double dz();

    int width();

    float power();

    PlumeStyle style();

    /**
     * Called by the registry once per tick, before the position, direction, power and style are read,
     * so a source can fetch costly values once and serve them from fields.
     */
    default void sample() {
    }
}
