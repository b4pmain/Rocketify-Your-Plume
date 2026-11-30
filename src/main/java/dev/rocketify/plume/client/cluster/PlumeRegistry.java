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
 * <p>Each tick: prune dead or inactive sources, sample the rest, regroup them (every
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
    /** Runs for every cluster on every tick, after the optional rebuild. */
    @FunctionalInterface
    public interface ClusterHook {
        void onTick(PlumeCluster cluster, long gameTime);
    }

    /** Nozzle radius per unit of thruster width. */
    private static final double RADIUS_PER_WIDTH = 0.4;
    private static final PlumeStyle[] STYLES = PlumeStyle.values();
    private static final int INITIAL_CAPACITY = 16;

    private final DoubleSupplier clusterRadius;
    private final DoubleSupplier maxAngleDeg;
    private final IntSupplier rebuildTicks;
    private final DoubleSupplier widthScale;
    private final ToDoubleFunction<PlumeCluster> lengthOf;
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

    // Refresh scratch, indexed by cluster.
    private double[] powerSum = new double[INITIAL_CAPACITY];
    private double[] maxPerpSqr = new double[INITIAL_CAPACITY];
    private int[] styleCounts = new int[INITIAL_CAPACITY * STYLES.length];

    public PlumeRegistry(DoubleSupplier clusterRadius, DoubleSupplier maxAngleDeg, IntSupplier rebuildTicks,
                         DoubleSupplier widthScale, ToDoubleFunction<PlumeCluster> lengthOf, ClusterHook hook) {
        this.clusterRadius = clusterRadius;
        this.maxAngleDeg = maxAngleDeg;
        this.rebuildTicks = rebuildTicks;
        this.widthScale = widthScale;
        this.lengthOf = lengthOf;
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
        prune();
        for (int i = 0; i < size; i++) {
            entries[i].sample();
        }
        int interval = Math.max(1, rebuildTicks.getAsInt());
        if (dirty || (gameTime % interval == 0 && gameTime != lastRebuildTime)) {
            rebuild();
            dirty = false;
            lastRebuildTime = gameTime;
        }
        refresh();
        for (int c = 0; c < clusterCount; c++) {
            hook.onTick(clusters[c], gameTime);
        }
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
        }
        clusterCount = 0;
        dirty = false;
        lastRebuildTime = Long.MIN_VALUE;
    }

    public int trackedCount() {
        return size;
    }

    private void prune() {
        for (int i = size - 1; i >= 0; i--) {
            Entry entry = entries[i];
            if (entry.source.alive() && entry.source.active()) {
                continue;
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
        for (int i = 0; i < n; i++) {
            entries[i].clusterIndex = clusterIds[i];
        }

        ensureClusterCapacity(total);
        for (int c = total; c < clusterCount; c++) {
            clusters[c].reset();
            clusters[c].resetCollision();
        }
        clusterCount = total;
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
            c.count++;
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
            powerSum[ci] += s.power();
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
            c.power = (float) (powerSum[ci] / count);
            c.style = mostCommonStyle(ci, c.leader.style());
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

    private PlumeStyle mostCommonStyle(int ci, PlumeStyle leaderStyle) {
        int base = ci * STYLES.length;
        int best = styleCounts[base + leaderStyle.ordinal()];
        PlumeStyle bestStyle = leaderStyle;
        for (int s = 0; s < STYLES.length; s++) {
            if (styleCounts[base + s] > best) {
                best = styleCounts[base + s];
                bestStyle = STYLES[s];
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
