package dev.rocketify.plume.client.cluster;

import dev.rocketify.plume.style.PlumeStyle;
import java.util.Arrays;

/**
 * A group of plume sources drawn as one plume by its leader. Pooled and refilled by {@link PlumeRegistry}
 * every tick. Positions and axes are in world space; members may sit on different sublevels, and the renderer
 * brings them into the leader's frame each frame.
 *
 * <p>The collision fields survive the per-tick refill: they are written by the collision hook and the renderer,
 * carried across rebuilds by leader (see PlumeRegistry), and cleared by {@link #resetCollision()} when the cluster
 * is dropped or its leader changes.
 */
public final class PlumeCluster {
    /** Member with the lowest sort key; it draws the plume. */
    public PlumeSource leader;
    /** Number of members; {@link #member(int)} serves indices below it. */
    public int count;
    /** The members, refilled every tick; grows geometrically and is reused. */
    private PlumeSource[] members = new PlumeSource[4];
    /** Sum of the members' width squared. */
    public double engineEquivalent;
    /** Largest member width. */
    public int maxMemberWidth;
    /** World-space centroid of the members' nozzles. */
    public double cx;
    public double cy;
    public double cz;
    /** Unit average exhaust direction, world space. */
    public double ax;
    public double ay;
    public double az;
    /** World-space centroid and axis of the previous tick, for interpolating between ticks. */
    public double prevCx;
    public double prevCy;
    public double prevCz;
    public double prevAx;
    public double prevAy;
    public double prevAz;
    public double baseRadius;
    /**
     * Farthest the plume can reach from the leader's nozzle: the leader-to-centroid distance plus the full plume
     * length. Sizes the leader's render bounding box.
     */
    public double reach;
    /** Mean member power. */
    public float power;
    /** Most common member style; ties go to the leader's. */
    public PlumeStyle style;
    /** Mean member fade: 1 when every member is active, falling toward 0 as members fade out. */
    public float fade;
    /**
     * World-space bend target, set every tick: opposite the centroid's velocity component perpendicular to the
     * axis, with length {@code PlumeMath.bendStrength} (0 to 1). Zero when slow, axial, fresh or teleporting.
     */
    public double bendTx;
    public double bendTy;
    public double bendTz;

    // Drawn state, eased per frame by the renderer. Not cleared by reset(): the registry carries it across
    // rebuilds (see PlumeRegistry), so a cluster that keeps its leader keeps it.
    /** Plume length being drawn; eased toward the target length. 0 for a new cluster, which grows in. */
    public float drawnLength;
    /** Brightness being drawn; eased toward the target brightness. */
    public float drawnBrightness;
    /** Base radius being drawn; eased toward {@link #baseRadius} over ~0.2 s when clusters merge or split. */
    public float drawnBaseRadius;
    /** World-space centroid offset applied during a cluster merge/split, eased to 0 over ~0.2 s. */
    public float mergeOffX;
    public float mergeOffY;
    public float mergeOffZ;
    /** Previous cluster's world centroid and member count, carried across one rebuild to seed {@code mergeOff}. */
    double prevMergeCx;
    double prevMergeCy;
    double prevMergeCz;
    int prevMergeCount;
    boolean hasPrevMerge;
    /** {@code System.nanoTime()} of the last frame that eased the drawn values; 0 before the first. */
    public long lastFrameNanos;
    /** World-space bend being drawn; eased toward {@link #bendTx}..{@link #bendTz} by the renderer. */
    public float bendX;
    public float bendY;
    public float bendZ;
    /**
     * Ordinal of the LOD last drawn, for hysteresis; -1 before the first frame. Cleared by {@link #resetDrawn()} only,
     * never by {@link #reset()} (which runs every tick).
     */
    public byte lastLod = -1;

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
    /**
     * The sublevel the last cast hit (by identity), or null after a world hit or a miss. The next cast tries it
     * first. Typed as Object so this class stays free of Sable types.
     */
    public Object lastHitTarget;

    /** Member {@code i}, for {@code 0 <= i < count}; the leader is among them. */
    public PlumeSource member(int i) {
        return members[i];
    }

    /** Adds a member during the per-tick refill and counts it. */
    void addMember(PlumeSource source) {
        if (count == members.length) {
            members = Arrays.copyOf(members, count * 2);
        }
        members[count++] = source;
    }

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
        lastHitTarget = null;
    }

    /**
     * Binds the collision state to the current leader. When the leader changed (a new group in this pooled
     * slot, or a new lowest-key member), the old result is dropped and a cast is requested at once, so the
     * plume is re-cut on the next tick the ray budget allows instead of waiting for its phase.
     *
     * @return true if the state was reset
     */
    public boolean syncCollisionLeader() {
        if (leader == collisionLeader) {
            return false;
        }
        resetCollision();
        collisionLeader = leader;
        rayPending = true;
        return true;
    }

    /** Clears the drawn state, so the cluster grows in from nothing. */
    void resetDrawn() {
        drawnLength = 0;
        drawnBrightness = 0;
        drawnBaseRadius = 0;
        mergeOffX = 0;
        mergeOffY = 0;
        mergeOffZ = 0;
        hasPrevMerge = false;
        lastFrameNanos = 0;
        bendX = 0;
        bendY = 0;
        bendZ = 0;
        lastLod = -1;
    }

    /** Clears the per-tick aggregates; the collision and drawn state are kept. */
    void reset() {
        leader = null;
        // Drop the references so a removed source is not kept alive by a pooled cluster.
        Arrays.fill(members, 0, count, null);
        count = 0;
        engineEquivalent = 0;
        maxMemberWidth = 0;
        cx = cy = cz = 0;
        ax = ay = az = 0;
        prevCx = prevCy = prevCz = 0;
        prevAx = prevAy = prevAz = 0;
        baseRadius = 0;
        reach = 0;
        power = 0;
        fade = 0;
        bendTx = bendTy = bendTz = 0;
        style = null;
    }
}
