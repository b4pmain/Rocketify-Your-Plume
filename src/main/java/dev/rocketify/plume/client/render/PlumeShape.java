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
    public int seed;
    public int maxDiamonds;
    /** False when the render type has no texture (LIGHTNING): the streak shell then draws its lines in alpha. */
    public boolean textured;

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
        seed = 0;
        maxDiamonds = 0;
        textured = true;
        return this;
    }
}
