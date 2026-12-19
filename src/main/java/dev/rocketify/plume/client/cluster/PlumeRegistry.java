package dev.rocketify.plume.client.cluster;

import dev.rocketify.plume.math.PlumeMath;
import dev.rocketify.plume.style.PlumeStyle;
import java.util.Arrays;
import java.util.IdentityHashMap;
import java.util.function.DoubleSupplier;
import java.util.function.IntSupplier;
import java.util.function.ToDoubleFunction;
import org.jetbrains.annotations.Nullable;

/**
 * Tracks active plume sources and groups them into clusters. Client thread only.
 *
 * <p>Each tick: prune dead sources, sample the rest, hold sources that went inactive for {@code fadeTicks} ticks
 * (their power falls linearly from the last active power, so a plume fades rather than vanishes), prune the ones
 * whose hold ran out, regroup them (every
 * {@code rebuildTicks} ticks, or at once when membership changed), refresh every cluster's centroid, axis,
 * power, style, radius and reach from the current samples, then run the {@link ClusterHook} per cluster.
 *
 * <p>Grouping and every cluster aggregate use the sources' world-space values, so sources on different
 * sublevels merge when their nozzles are close and their directions agree. Each source's previous world values
 * are kept, so clusters also carry the previous tick's centroid and axis for interpolation between ticks.
 * Scratch arrays and the cluster pool grow geometrically and are reused, so a steady state allocates nothing.
 *
 * <p>Free of Minecraft types so it can be unit tested; {@link PlumeTracking} feeds it CPS thrusters and
 * {@link PlumeRegistries} holds the client instance.
 */
public final class PlumeRegistry {
    /**
     * Where a tracked source is in its life. {@code WAITING -> ACTIVE <-> FADING}; a source leaves the registry when
     * it dies, switches to style NONE, goes inactive while still {@code WAITING}, or runs out its fade.
     */
    public enum Lifecycle {
        /** Tracked but never active yet; going inactive drops it at once (no fade for a plume never shown). */
        WAITING,
        /** Emitting: power follows the source. */
        ACTIVE,
        /** Went inactive after being active: power falls linearly from the last active power over the hold. */
        FADING
    }

    /** Runs for every cluster on every tick, after the optional rebuild. */
    @FunctionalInterface
    public interface ClusterHook {
        void onTick(PlumeCluster cluster, long gameTime);
    }

    /** Nozzle radius per unit of thruster width. */
    private static final double RADIUS_PER_WIDTH = 0.4;
    private static final PlumeStyle[] STYLES = PlumeStyle.values();
    private static final int INITIAL_CAPACITY = 16;
    private static final double TICKS_PER_SECOND = 20;
    /** Centroid speed above which a jump is a teleport, not motion, in m/s. */
    private static final double MAX_BEND_SPEED = 1000;

    private final DoubleSupplier clusterRadius;
    private final DoubleSupplier maxAngleDeg;
    private final IntSupplier rebuildTicks;
    private final DoubleSupplier widthScale;
    private final ToDoubleFunction<PlumeCluster> lengthOf;
    private final IntSupplier fadeTicks;
    private final ClusterHook hook;

    private final IdentityHashMap<Object, Entry> byKey = new IdentityHashMap<>();
    private final IdentityHashMap<PlumeSource, Entry> bySource = new IdentityHashMap<>();
    private Entry[] entries = new Entry[INITIAL_CAPACITY];
    private int size;
    private boolean dirty;
    private long lastRebuildTime = Long.MIN_VALUE;

    private PlumeCluster[] clusters = new PlumeCluster[0];
    private int clusterCount;

    // Rebuild scratch, indexed by entry.
    private double[] pos = new double[3 * INITIAL_CAPACITY];
    private double[] dir = new double[3 * INITIAL_CAPACITY];
    private double[] mergeRadius = new double[INITIAL_CAPACITY];
    private int[] clusterIds = new int[INITIAL_CAPACITY];
    // Drawn-state inheritance scratch: the previous cluster's state per entry, and per new cluster the entry
    // that leads it and the first entry that had a previous cluster.
    private boolean[] hadCluster = new boolean[INITIAL_CAPACITY];
    /** Longest centroid jump (blocks) absorbed into a merge transition; farther jumps snap (teleport guard). */
    private static final double MAX_MERGE_OFFSET = 8.0;
    private float[] oldLength = new float[INITIAL_CAPACITY];
    private float[] oldBrightness = new float[INITIAL_CAPACITY];
    private float[] oldBaseRadius = new float[INITIAL_CAPACITY];
    private float[] oldMergeOffX = new float[INITIAL_CAPACITY];
    private float[] oldMergeOffY = new float[INITIAL_CAPACITY];
    private float[] oldMergeOffZ = new float[INITIAL_CAPACITY];
    private double[] oldCx = new double[INITIAL_CAPACITY];
    private double[] oldCy = new double[INITIAL_CAPACITY];
    private double[] oldCz = new double[INITIAL_CAPACITY];
    private int[] oldCount = new int[INITIAL_CAPACITY];
    private long[] oldNanos = new long[INITIAL_CAPACITY];
    private float[] oldBendX = new float[INITIAL_CAPACITY];
    private float[] oldBendY = new float[INITIAL_CAPACITY];
    private float[] oldBendZ = new float[INITIAL_CAPACITY];
    private byte[] oldLod = new byte[INITIAL_CAPACITY];
    // Collision-state inheritance scratch: the previous cluster's collision state per entry.
    private boolean[] oldHasResult = new boolean[INITIAL_CAPACITY];
    private boolean[] oldHit = new boolean[INITIAL_CAPACITY];
    private float[] oldCutTarget = new float[INITIAL_CAPACITY];
    private float[] oldCutRendered = new float[INITIAL_CAPACITY];
    private boolean[] oldCutInitialized = new boolean[INITIAL_CAPACITY];
    private float[] oldHnx = new float[INITIAL_CAPACITY];
    private float[] oldHny = new float[INITIAL_CAPACITY];
    private float[] oldHnz = new float[INITIAL_CAPACITY];
    private long[] oldRayTime = new long[INITIAL_CAPACITY];
    private boolean[] oldRayPending = new boolean[INITIAL_CAPACITY];
    private PlumeSource[] oldCollisionLeader = new PlumeSource[INITIAL_CAPACITY];
    private Object[] oldLastHitTarget = new Object[INITIAL_CAPACITY];
    private int[] leaderEntry = new int[INITIAL_CAPACITY];
    private int[] anyEntry = new int[INITIAL_CAPACITY];

    // Refresh scratch, indexed by cluster.
    private double[] powerSum = new double[INITIAL_CAPACITY];
    private double[] maxPerpSqr = new double[INITIAL_CAPACITY];
    private int[] styleCounts = new int[INITIAL_CAPACITY * STYLES.length];

    public PlumeRegistry(DoubleSupplier clusterRadius, DoubleSupplier maxAngleDeg, IntSupplier rebuildTicks,
                         DoubleSupplier widthScale, ToDoubleFunction<PlumeCluster> lengthOf, IntSupplier fadeTicks,
                         ClusterHook hook) {
        this.clusterRadius = clusterRadius;
        this.maxAngleDeg = maxAngleDeg;
        this.rebuildTicks = rebuildTicks;
        this.widthScale = widthScale;
        this.lengthOf = lengthOf;
        this.fadeTicks = fadeTicks;
        this.hook = hook;
    }

    /** Adds a source keyed by itself. Ignored if already tracked. */
    public void add(PlumeSource source) {
        add(source, source);
    }

    /** Adds a source under an identity key (for example its block entity). Ignored if the key is tracked. */
    public void add(Object key, PlumeSource source) {
        if (byKey.containsKey(key) || bySource.containsKey(source)) {
            return;
        }
        if (size == entries.length) {
            entries = Arrays.copyOf(entries, size * 2);
        }
        Entry entry = new Entry(key, source);
        entries[size++] = entry;
        byKey.put(key, entry);
        bySource.put(source, entry);
        dirty = true;
    }

    @Nullable
    public PlumeSource sourceForKey(Object key) {
        Entry entry = byKey.get(key);
        return entry == null ? null : entry.source;
    }

    public void tick(long gameTime) {
        sampleAndPrune();
        int interval = Math.max(1, rebuildTicks.getAsInt());
        if (dirty || (gameTime % interval == 0 && gameTime != lastRebuildTime)) {
            rebuild();
            dirty = false;
            lastRebuildTime = gameTime;
        }
        refresh();
        int start = hookStart(gameTime, clusterCount);
        for (int i = 0; i < clusterCount; i++) {
            int c = start + i;
            hook.onTick(clusters[c < clusterCount ? c : c - clusterCount], gameTime);
        }
    }

    /**
     * Index of the first cluster the per-tick hook visits: {@code floorMod(gameTime, clusterCount)}, or 0 without
     * clusters. Rotating the start each tick keeps a budget that runs out partway through the loop from always
     * starving the same clusters.
     */
    static int hookStart(long gameTime, int clusterCount) {
        return clusterCount <= 0 ? 0 : (int) Math.floorMod(gameTime, (long) clusterCount);
    }

    /** The source's cluster, or null when it is untracked or has not been clustered yet. */
    @Nullable
    public PlumeCluster clusterFor(PlumeSource source) {
        Entry entry = bySource.get(source);
        if (entry == null || entry.clusterIndex < 0 || entry.clusterIndex >= clusterCount) {
            return null;
        }
        return clusters[entry.clusterIndex];
    }

    /** The source's lifecycle state, or null when it is not tracked. For debugging, tests and tools. */
    @Nullable
    public Lifecycle lifecycleOf(PlumeSource source) {
        Entry entry = bySource.get(source);
        return entry == null ? null : entry.lifecycle;
    }

    public boolean isLeader(PlumeSource source) {
        PlumeCluster cluster = clusterFor(source);
        return cluster != null && cluster.leader == source;
    }

    public void clear() {
        Arrays.fill(entries, 0, size, null);
        size = 0;
        byKey.clear();
        bySource.clear();
        for (int c = 0; c < clusterCount; c++) {
            clusters[c].reset();
            clusters[c].resetCollision();
            clusters[c].resetDrawn();
        }
        clusterCount = 0;
        dirty = false;
        lastRebuildTime = Long.MIN_VALUE;
    }

    public int trackedCount() {
        return size;
    }

    /** Number of individual merged/unmerged plumes currently active this tick. */
    public int clusterCount() {
        return clusterCount;
    }

    /**
     * Drops dead sources, samples the rest and advances each one's fade. A source that is inactive, never was
     * active, or has style NONE is dropped at once; an inactive one that was active is held for
     * {@code fadeTicks} ticks. Iterates downwards because a removal swaps in the last entry, already processed.
     */
    private void sampleAndPrune() {
        int hold = fadeTicks.getAsInt();
        for (int i = size - 1; i >= 0; i--) {
            Entry entry = entries[i];
            if (entry.source.alive()) {
                entry.sample();
                if (entry.advanceFade(hold)) {
                    continue;
                }
            }
            byKey.remove(entry.key);
            bySource.remove(entry.source);
            entries[i] = entries[--size];
            entries[size] = null;
            dirty = true;
        }
    }

    /** Regroups all sources in one {@link ClusterBuilder} pass over their world-space values. */
    private void rebuild() {
        int n = size;
        ensureMemberCapacity(n);
        double radiusPerWidth = clusterRadius.getAsDouble();
        for (int i = 0; i < n; i++) {
            PlumeSource s = entries[i].source;
            pos[3 * i] = s.wx();
            pos[3 * i + 1] = s.wy();
            pos[3 * i + 2] = s.wz();
            dir[3 * i] = s.wdx();
            dir[3 * i + 1] = s.wdy();
            dir[3 * i + 2] = s.wdz();
            mergeRadius[i] = radiusPerWidth * Math.max(1, s.width());
        }
        int total = ClusterBuilder.build(n, pos, dir, mergeRadius, maxAngleDeg.getAsDouble(), clusterIds);
        // The pooled clusters still hold the old grouping here: record each entry's previous drawn state
        // before the pool is reassigned.
        for (int i = 0; i < n; i++) {
            Entry entry = entries[i];
            int old = entry.clusterIndex;
            boolean had = old >= 0 && old < clusterCount;
            hadCluster[i] = had;
            if (had) {
                PlumeCluster prev = clusters[old];
                oldLength[i] = prev.drawnLength;
                oldBrightness[i] = prev.drawnBrightness;
                oldBaseRadius[i] = prev.drawnBaseRadius > 0 ? prev.drawnBaseRadius : (float) prev.baseRadius;
                oldMergeOffX[i] = prev.mergeOffX;
                oldMergeOffY[i] = prev.mergeOffY;
                oldMergeOffZ[i] = prev.mergeOffZ;
                oldCx[i] = prev.cx;
                oldCy[i] = prev.cy;
                oldCz[i] = prev.cz;
                oldCount[i] = prev.count;
                oldNanos[i] = prev.lastFrameNanos;
                oldBendX[i] = prev.bendX;
                oldBendY[i] = prev.bendY;
                oldBendZ[i] = prev.bendZ;
                oldLod[i] = prev.lastLod;
                oldHasResult[i] = prev.hasResult;
                oldHit[i] = prev.hit;
                oldCutTarget[i] = prev.cutTarget;
                oldCutRendered[i] = prev.cutRendered;
                oldCutInitialized[i] = prev.cutInitialized;
                oldHnx[i] = prev.hnx;
                oldHny[i] = prev.hny;
                oldHnz[i] = prev.hnz;
                oldRayTime[i] = prev.lastRayTime;
                oldRayPending[i] = prev.rayPending;
                oldCollisionLeader[i] = prev.collisionLeader;
                oldLastHitTarget[i] = prev.lastHitTarget;
            }
            entry.clusterIndex = clusterIds[i];
        }

        ensureClusterCapacity(total);
        for (int c = total; c < clusterCount; c++) {
            clusters[c].reset();
            clusters[c].resetCollision();
            clusters[c].resetDrawn();
        }
        inheritDrawnState(n, total);
        clusterCount = total;
        // Drop the source references the scratch holds, so a removed source is not kept alive by it.
        Arrays.fill(oldCollisionLeader, 0, n, null);
        Arrays.fill(oldLastHitTarget, 0, n, null);
    }

    /**
     * Gives each new cluster the drawn length, brightness and bend of the previous cluster that held its leader; when
     * the leader was not clustered before, of the previous cluster of its first member that was. A cluster of
     * entirely new sources starts at zero and grows in.
     *
     * <p>The collision state comes from the leader's previous cluster only. A cluster that kept its leader but moved
     * to another pool slot keeps its cut; when the leader led no previous cluster, the copied
     * {@code collisionLeader} differs and {@link PlumeCluster#syncCollisionLeader()} resets the state as before.
     */
    private void inheritDrawnState(int n, int total) {
        Arrays.fill(leaderEntry, 0, total, -1);
        Arrays.fill(anyEntry, 0, total, -1);
        for (int i = 0; i < n; i++) {
            int c = clusterIds[i];
            if (leaderEntry[c] < 0 || entries[i].source.sortKey() < entries[leaderEntry[c]].source.sortKey()) {
                leaderEntry[c] = i;
            }
            if (anyEntry[c] < 0 && hadCluster[i]) {
                anyEntry[c] = i;
            }
        }
        for (int c = 0; c < total; c++) {
            int from = hadCluster[leaderEntry[c]] ? leaderEntry[c] : anyEntry[c];
            if (from >= 0) {
                clusters[c].drawnLength = oldLength[from];
                clusters[c].drawnBrightness = oldBrightness[from];
                clusters[c].drawnBaseRadius = oldBaseRadius[from];
                clusters[c].mergeOffX = oldMergeOffX[from];
                clusters[c].mergeOffY = oldMergeOffY[from];
                clusters[c].mergeOffZ = oldMergeOffZ[from];
                clusters[c].prevMergeCx = oldCx[from];
                clusters[c].prevMergeCy = oldCy[from];
                clusters[c].prevMergeCz = oldCz[from];
                clusters[c].prevMergeCount = oldCount[from];
                clusters[c].hasPrevMerge = true;
                clusters[c].lastFrameNanos = oldNanos[from];
                clusters[c].bendX = oldBendX[from];
                clusters[c].bendY = oldBendY[from];
                clusters[c].bendZ = oldBendZ[from];
                clusters[c].lastLod = oldLod[from];
            } else {
                clusters[c].resetDrawn();
            }
            int lead = leaderEntry[c];
            PlumeCluster cluster = clusters[c];
            if (hadCluster[lead]) {
                cluster.hasResult = oldHasResult[lead];
                cluster.hit = oldHit[lead];
                cluster.cutTarget = oldCutTarget[lead];
                cluster.cutRendered = oldCutRendered[lead];
                cluster.cutInitialized = oldCutInitialized[lead];
                cluster.hnx = oldHnx[lead];
                cluster.hny = oldHny[lead];
                cluster.hnz = oldHnz[lead];
                cluster.lastRayTime = oldRayTime[lead];
                cluster.rayPending = oldRayPending[lead];
                cluster.collisionLeader = oldCollisionLeader[lead];
                cluster.lastHitTarget = oldLastHitTarget[lead];
            } else {
                cluster.resetCollision();
            }
        }
    }

    /** Recomputes every cluster's aggregates from the current samples, keeping membership. */
    private void refresh() {
        int styleCount = STYLES.length;
        for (int c = 0; c < clusterCount; c++) {
            clusters[c].reset();
            powerSum[c] = 0;
            maxPerpSqr[c] = 0;
        }
        Arrays.fill(styleCounts, 0, clusterCount * styleCount, 0);

        for (int i = 0; i < size; i++) {
            Entry entry = entries[i];
            PlumeSource s = entry.source;
            int ci = entry.clusterIndex;
            PlumeCluster c = clusters[ci];
            int width = Math.max(1, s.width());
            c.addMember(s);
            c.engineEquivalent += (double) width * width;
            if (width > c.maxMemberWidth) {
                c.maxMemberWidth = width;
            }
            c.cx += s.wx();
            c.cy += s.wy();
            c.cz += s.wz();
            c.ax += s.wdx();
            c.ay += s.wdy();
            c.az += s.wdz();
            c.prevCx += entry.prevX;
            c.prevCy += entry.prevY;
            c.prevCz += entry.prevZ;
            c.prevAx += entry.prevDx;
            c.prevAy += entry.prevDy;
            c.prevAz += entry.prevDz;
            c.fade += entry.fade;
            powerSum[ci] += entry.power;
            styleCounts[ci * styleCount + s.style().ordinal()]++;
            if (c.leader == null || s.sortKey() < c.leader.sortKey()) {
                c.leader = s;
            }
        }

        for (int ci = 0; ci < clusterCount; ci++) {
            PlumeCluster c = clusters[ci];
            int count = c.count;
            c.cx /= count;
            c.cy /= count;
            c.cz /= count;
            if (c.hasPrevMerge) {
                if (count != c.prevMergeCount) {
                    double dx = c.prevMergeCx - c.cx;
                    double dy = c.prevMergeCy - c.cy;
                    double dz = c.prevMergeCz - c.cz;
                    double distSqr = dx * dx + dy * dy + dz * dz;
                    if (distSqr <= MAX_MERGE_OFFSET * MAX_MERGE_OFFSET) {
                        c.mergeOffX += (float) dx;
                        c.mergeOffY += (float) dy;
                        c.mergeOffZ += (float) dz;
                    }
                }
                c.hasPrevMerge = false;
            }
            c.prevCx /= count;
            c.prevCy /= count;
            c.prevCz /= count;
            double length = Math.sqrt(c.ax * c.ax + c.ay * c.ay + c.az * c.az);
            if (length > 1e-9) {
                c.ax /= length;
                c.ay /= length;
                c.az /= length;
            } else {
                c.ax = c.leader.wdx();
                c.ay = c.leader.wdy();
                c.az = c.leader.wdz();
            }
            double prevLength = Math.sqrt(c.prevAx * c.prevAx + c.prevAy * c.prevAy + c.prevAz * c.prevAz);
            if (prevLength > 1e-9) {
                c.prevAx /= prevLength;
                c.prevAy /= prevLength;
                c.prevAz /= prevLength;
            } else {
                c.prevAx = c.ax;
                c.prevAy = c.ay;
                c.prevAz = c.az;
            }
            c.fade /= count;
            c.power = (float) (powerSum[ci] / count);
            c.style = highestPriorityStyle(ci, c.leader.style());
            computeBendTarget(c);
        }

        for (int i = 0; i < size; i++) {
            Entry entry = entries[i];
            PlumeSource s = entry.source;
            int ci = entry.clusterIndex;
            PlumeCluster c = clusters[ci];
            double vx = s.wx() - c.cx;
            double vy = s.wy() - c.cy;
            double vz = s.wz() - c.cz;
            double along = vx * c.ax + vy * c.ay + vz * c.az;
            double perpSqr = Math.max(0, vx * vx + vy * vy + vz * vz - along * along);
            if (perpSqr > maxPerpSqr[ci]) {
                maxPerpSqr[ci] = perpSqr;
            }
        }

        double scale = widthScale.getAsDouble();
        for (int ci = 0; ci < clusterCount; ci++) {
            PlumeCluster c = clusters[ci];
            double leaderRadius = RADIUS_PER_WIDTH * Math.max(1, c.leader.width());
            c.baseRadius = c.count == 1 ? leaderRadius : (Math.sqrt(maxPerpSqr[ci]) + leaderRadius) * scale;
            c.reach = leaderOffset(c) + plumeLength(c);
        }
    }

    /**
     * Sets the bend target from the centroid's velocity ({@code (c - prevC) * 20}): opposite its component
     * perpendicular to the axis, with the strength for that speed. The previous centroid is averaged over the
     * current members, so members joining or leaving do not read as motion. Teleports (above
     * {@link #MAX_BEND_SPEED}) and non-finite values leave the target at zero.
     */
    private static void computeBendTarget(PlumeCluster c) {
        double vx = (c.cx - c.prevCx) * TICKS_PER_SECOND;
        double vy = (c.cy - c.prevCy) * TICKS_PER_SECOND;
        double vz = (c.cz - c.prevCz) * TICKS_PER_SECOND;
        double speedSqr = vx * vx + vy * vy + vz * vz;
        if (!(speedSqr <= MAX_BEND_SPEED * MAX_BEND_SPEED)) {
            return;
        }
        double along = vx * c.ax + vy * c.ay + vz * c.az;
        double px = vx - along * c.ax;
        double py = vy - along * c.ay;
        double pz = vz - along * c.az;
        double perp = Math.sqrt(px * px + py * py + pz * pz);
        if (!(perp > 1e-9)) {
            return;
        }
        double k = -PlumeMath.bendStrength(perp, c.engineEquivalent) / perp;
        c.bendTx = px * k;
        c.bendTy = py * k;
        c.bendTz = pz * k;
    }

    /** Distance from the leader's world nozzle to the cluster centroid. */
    private static double leaderOffset(PlumeCluster c) {
        double ex = c.leader.wx() - c.cx;
        double ey = c.leader.wy() - c.cy;
        double ez = c.leader.wz() - c.cz;
        return Math.sqrt(ex * ex + ey * ey + ez * ez);
    }

    /** The cluster's full plume length, kept finite and within {@link PlumeMath#HARD_MAX_LENGTH}. */
    private double plumeLength(PlumeCluster c) {
        double length = lengthOf.applyAsDouble(c);
        return length > 0 ? Math.min(length, PlumeMath.HARD_MAX_LENGTH) : 0;
    }

    private PlumeStyle highestPriorityStyle(int ci, PlumeStyle leaderStyle) {
        int base = ci * STYLES.length;
        PlumeStyle bestStyle = leaderStyle;
        int bestPriority = leaderStyle.mergePriority();
        for (int s = 0; s < STYLES.length; s++) {
            if (styleCounts[base + s] > 0) {
                int prio = STYLES[s].mergePriority();
                if (prio < bestPriority) {
                    bestPriority = prio;
                    bestStyle = STYLES[s];
                }
            }
        }
        return bestStyle;
    }

    private void ensureMemberCapacity(int n) {
        if (n <= mergeRadius.length) {
            return;
        }
        int capacity = Math.max(n, mergeRadius.length * 2);
        pos = new double[3 * capacity];
        dir = new double[3 * capacity];
        mergeRadius = new double[capacity];
        clusterIds = new int[capacity];
        hadCluster = new boolean[capacity];
        oldLength = new float[capacity];
        oldBrightness = new float[capacity];
        oldBaseRadius = new float[capacity];
        oldMergeOffX = new float[capacity];
        oldMergeOffY = new float[capacity];
        oldMergeOffZ = new float[capacity];
        oldCx = new double[capacity];
        oldCy = new double[capacity];
        oldCz = new double[capacity];
        oldCount = new int[capacity];
        oldNanos = new long[capacity];
        oldBendX = new float[capacity];
        oldBendY = new float[capacity];
        oldBendZ = new float[capacity];
        oldLod = new byte[capacity];
        oldHasResult = new boolean[capacity];
        oldHit = new boolean[capacity];
        oldCutTarget = new float[capacity];
        oldCutRendered = new float[capacity];
        oldCutInitialized = new boolean[capacity];
        oldHnx = new float[capacity];
        oldHny = new float[capacity];
        oldHnz = new float[capacity];
        oldRayTime = new long[capacity];
        oldRayPending = new boolean[capacity];
        oldCollisionLeader = new PlumeSource[capacity];
        oldLastHitTarget = new Object[capacity];
        leaderEntry = new int[capacity];
        anyEntry = new int[capacity];
    }

    private void ensureClusterCapacity(int count) {
        if (count > clusters.length) {
            int capacity = Math.max(count, Math.max(INITIAL_CAPACITY, clusters.length * 2));
            int old = clusters.length;
            clusters = Arrays.copyOf(clusters, capacity);
            for (int c = old; c < capacity; c++) {
                clusters[c] = new PlumeCluster();
            }
        }
        if (count > powerSum.length) {
            int capacity = Math.max(count, powerSum.length * 2);
            powerSum = new double[capacity];
            maxPerpSqr = new double[capacity];
            styleCounts = new int[capacity * STYLES.length];
        }
    }

    private static final class Entry {
        final Object key;
        final PlumeSource source;
        /** Index into the cluster pool; -1 until the first rebuild after the source was added. */
        int clusterIndex = -1;
        /** The source's world nozzle and direction as of the previous tick's sample. */
        double prevX;
        double prevY;
        double prevZ;
        double prevDx;
        double prevDy;
        double prevDz;
        // The latest sample's world values, copied so the previous ones never depend on what the source
        // returns between samples.
        private double lastX;
        private double lastY;
        private double lastZ;
        private double lastDx;
        private double lastDy;
        private double lastDz;
        /** Power the cluster uses: the source's while active, the held power scaled by {@link #fade} while fading. */
        float power;
        /** 1 while active, then {@code remaining / fadeTicks} down to 0 over the fade. */
        float fade = 1f;
        /** The last active power, kept for the fade. */
        private float heldPower;
        Lifecycle lifecycle = Lifecycle.WAITING;
        /** Ticks left in the fade; meaningful only while {@link Lifecycle#FADING}. */
        private int remaining;
        /** False until the first sample; that sample has no history, so it also serves as the previous one. */
        private boolean sampled;

        Entry(Object key, PlumeSource source) {
            this.key = key;
            this.source = source;
        }

        /** Samples the source, keeping the previous sample's world values. */
        void sample() {
            source.sample();
            if (!sampled) {
                keepLast();
                sampled = true;
            }
            prevX = lastX;
            prevY = lastY;
            prevZ = lastZ;
            prevDx = lastDx;
            prevDy = lastDy;
            prevDz = lastDz;
            keepLast();
        }

        /**
         * Updates {@link #power} and {@link #fade} after a sample.
         *
         * @return false when the entry should be dropped: style NONE, inactive without ever having been active,
         *         no hold ({@code fadeTicks <= 0}), or the hold ran out
         */
        boolean advanceFade(int fadeTicks) {
            if (source.style() == PlumeStyle.NONE) {
                return false;
            }
            if (source.active()) {
                float p = source.power();
                heldPower = p > 0f ? Math.min(p, 1f) : 0f;
                lifecycle = Lifecycle.ACTIVE;
                fade = 1f;
                power = heldPower;
                return true;
            }
            if (lifecycle == Lifecycle.WAITING || fadeTicks <= 0) {
                return false;
            }
            // RCS transitions 3x faster than main engines.
            int hold = source.style() == PlumeStyle.RCS ? Math.max(1, Math.round(fadeTicks / 3f)) : fadeTicks;
            if (lifecycle == Lifecycle.FADING) {
                remaining--;
            } else {
                lifecycle = Lifecycle.FADING;
                remaining = hold;
            }
            if (remaining <= 0) {
                return false;
            }
            fade = Math.min(1f, remaining / (float) hold);
            power = heldPower * fade;
            return true;
        }

        private void keepLast() {
            lastX = source.wx();
            lastY = source.wy();
            lastZ = source.wz();
            lastDx = source.wdx();
            lastDy = source.wdy();
            lastDz = source.wdz();
        }
    }
}
