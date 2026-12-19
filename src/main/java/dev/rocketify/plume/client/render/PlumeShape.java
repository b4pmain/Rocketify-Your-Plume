package dev.rocketify.plume.client.render;

import dev.rocketify.plume.style.StyleParams;

/**
 * Mutable, reused input to {@link PlumeMeshBuilder}. Plume-local space: the plume runs along -Y
 * from the origin.
 */
public final class PlumeShape {
    public StyleParams style;
    /** Full length before the cut. */
    public float length;
    /** Radius at t=0, already including width and cluster multipliers. */
    public float baseRadius;
    /** Distance where geometry stops; at most {@link #length}. */
    public float cut;
    public boolean hit;
    /** Hit normal in plume-local space. */
    public float nx, ny, nz;
    public float splashRadius;
    public float brightness;
    /** Normalized thrust power in [0, 1], used to scale violent tip flutter on high-power styles. */
    public float power;
    public int seed;
    public int maxDiamonds;
    /** False when the render type has no texture (LIGHTNING): the streak shell then draws its lines in alpha. */
    public boolean textured;
    /**
     * Plume-local lateral bend (in the XZ ring plane): unit direction times strength. The tail sweeps toward
     * {@code (bendX, bendZ)}. Both 0 when the plume does not bend.
     */
    public float bendX, bendZ;
    /** Tip angle of the bend off the axis, in radians: the maximum angle times the strength. */
    public float bendAngleRad;
    /** Altitude expansion factor in [0, 1]: 0 at sea level, 1 at vacuum (45 deg outward diameter expansion). */
    public float expansionFactor;
    /** Cluster/multiblock turbulence factor in [0, 1]: 0 = single 1x1 baseline, 1 = giant cluster (~20 engines). */
    public float clusterTurbulence;

    public PlumeShape() {
        reset();
    }

    public PlumeShape reset() {
        style = null;
        length = 0;
        baseRadius = 0;
        cut = 0;
        hit = false;
        nx = 0;
        ny = 1;
        nz = 0;
        splashRadius = 0;
        brightness = 1;
        power = 1;
        seed = 0;
        maxDiamonds = 0;
        textured = true;
        bendX = 0;
        bendZ = 0;
        bendAngleRad = 0;
        expansionFactor = 0;
        clusterTurbulence = 0;
        return this;
    }
}
