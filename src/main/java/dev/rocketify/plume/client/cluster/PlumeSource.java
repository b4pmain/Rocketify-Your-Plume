package dev.rocketify.plume.client.cluster;

import dev.rocketify.plume.style.PlumeStyle;

/**
 * One plume emitter as seen by the cluster registry. No Minecraft types, so the registry can be unit tested.
 *
 * <p>Each value comes twice: frame-local ({@code nx..dz}, in the coordinates of {@link #frame()}) and world space
 * ({@code wx..wdz}). Clustering runs on the world values, so emitters on different sublevels can merge; the
 * local values serve rendering in the emitter's own frame.
 */
public interface PlumeSource {
    /** False once the emitter is gone (removed, or its level unloaded). */
    boolean alive();

    /** False when the emitter should not currently draw a plume. */
    boolean active();

    /**
     * The space the local values are measured in: the containing sublevel, or the level for static emitters.
     * Used for rendering only; clustering ignores it.
     */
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

    /** Nozzle position in world space; equal to the local position for an emitter not on a sublevel. */
    double wx();

    double wy();

    double wz();

    /** Unit exhaust direction in world space. */
    double wdx();

    double wdy();

    double wdz();

    int width();

    float power();

    PlumeStyle style();

    /**
     * Called by the registry once per tick, before the position, direction, power and style are read,
     * so a source can fetch costly values (including its world-space transform) once and serve them from fields.
     */
    default void sample() {
    }
}
