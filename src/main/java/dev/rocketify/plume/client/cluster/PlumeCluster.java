package dev.rocketify.plume.client.cluster;

import dev.rocketify.plume.style.PlumeStyle;

/**
 * A group of plume sources drawn as one plume by its leader. Pooled and refilled by {@link PlumeRegistry}
 * every tick; positions and the axis are in the coordinates of the members' frame.
 *
 * <p>The collision fields survive the per-tick refill: they are written by the collision hook and the renderer,
 * and cleared by {@link #resetCollision()} when the cluster is dropped or its leader changes.
 */
public final class PlumeCluster {
    /** Member with the lowest sort key; it draws the plume. */
    public PlumeSource leader;
    public int count;
    /** Sum of the members' width squared. */
    public double engineEquivalent;
    /** Centroid of the members' nozzles. */
    public double cx;
    public double cy;
    public double cz;
    /** Unit average exhaust direction. */
    public double ax;
    public double ay;
    public double az;
    public double baseRadius;
    /** Mean member power. */
    public float power;
    /** Most common member style; ties go to the leader's. */
    public PlumeStyle style;

    // Collision state, kept across ticks.
    /** Distance from the centroid to the nearest hit, or the full length when nothing was hit. */
    public float cutTarget;
    /** Eased cut used for drawing; render thread. */
    public float cutRendered;
    /** True once {@link #cutRendered} holds a value, so the first result is applied without easing. */
    public boolean cutInitialized;
    public boolean hit;
    /** Hit surface normal in plume-local space. */
    public float hnx;
    public float hny = 1;
    public float hnz;
    /** True once a collision result (or the disabled-collision default) is available. */
    public boolean hasResult;
    /** Game time of the last ray cast. */
    public long lastRayTime = Long.MIN_VALUE;
    /** True when a cast was due but the ray budget refused it; it is retried on the next tick. */
    public boolean rayPending;
    /** The leader the collision state belongs to. */
    public PlumeSource collisionLeader;

    public void resetCollision() {
        cutTarget = 0;
        cutRendered = 0;
        cutInitialized = false;
        hit = false;
        hnx = 0;
        hny = 1;
        hnz = 0;
        hasResult = false;
        lastRayTime = Long.MIN_VALUE;
        rayPending = false;
        collisionLeader = null;
    }

    /** Clears the per-tick aggregates; the collision state is kept. */
    void reset() {
        leader = null;
        count = 0;
        engineEquivalent = 0;
        cx = cy = cz = 0;
        ax = ay = az = 0;
        baseRadius = 0;
        power = 0;
        style = null;
    }
}
