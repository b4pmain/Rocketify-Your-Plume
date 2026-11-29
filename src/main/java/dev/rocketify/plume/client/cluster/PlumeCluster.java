package dev.rocketify.plume.client.cluster;

import dev.rocketify.plume.style.PlumeStyle;

/**
 * A group of plume sources drawn as one plume by its leader. Pooled and refilled by {@link PlumeRegistry}
 * every tick; positions and the axis are in the coordinates of the members' frame.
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
