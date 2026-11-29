package dev.rocketify.plume.client.cluster;

import dev.rocketify.plume.config.ClientConfig;
import dev.rocketify.plume.style.PlumeStyle;
import java.util.Arrays;
import java.util.IdentityHashMap;
import java.util.function.DoubleSupplier;
import java.util.function.IntSupplier;
import org.jetbrains.annotations.Nullable;

/**
 * Tracks active plume sources and groups them into clusters. Client thread only.
 *
 * <p>Each tick: prune dead or inactive sources, sample the rest, regroup them (every
 * {@code rebuildTicks} ticks, or at once when membership changed), refresh every cluster's centroid, axis,
 * power, style and radius from the current samples, then run the {@link ClusterHook} per cluster.
 * Scratch arrays and the cluster pool grow geometrically and are reused, so a steady state allocates nothing.
 *
 * <p>Free of Minecraft types so it can be unit tested; {@link PlumeTracking} feeds it CPS thrusters.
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
    private final ClusterHook hook;

    private final IdentityHashMap<Object, Entry> byKey = new IdentityHashMap<>();
    private final IdentityHashMap<PlumeSource, Entry> bySource = new IdentityHashMap<>();
    private Entry[] entries = new Entry[INITIAL_CAPACITY];
    private int size;
    private boolean dirty;
    private long lastRebuildTime = Long.MIN_VALUE;

    private PlumeCluster[] clusters = new PlumeCluster[0];
    private int clusterCount;

    // Rebuild scratch, indexed by group member.
    private double[] pos = new double[3 * INITIAL_CAPACITY];
    private double[] dir = new double[3 * INITIAL_CAPACITY];
    private double[] mergeRadius = new double[INITIAL_CAPACITY];
    private int[] clusterIds = new int[INITIAL_CAPACITY];
    private int[] groupMembers = new int[INITIAL_CAPACITY];
    private Object[] frames = new Object[INITIAL_CAPACITY];
    private boolean[] grouped = new boolean[INITIAL_CAPACITY];

    // Refresh scratch, indexed by cluster.
    private double[] powerSum = new double[INITIAL_CAPACITY];
    private double[] maxPerpSqr = new double[INITIAL_CAPACITY];
    private int[] styleCounts = new int[INITIAL_CAPACITY * STYLES.length];

    public PlumeRegistry(DoubleSupplier clusterRadius, DoubleSupplier maxAngleDeg, IntSupplier rebuildTicks,
                         DoubleSupplier widthScale, ClusterHook hook) {
        this.clusterRadius = clusterRadius;
        this.maxAngleDeg = maxAngleDeg;
        this.rebuildTicks = rebuildTicks;
        this.widthScale = widthScale;
        this.hook = hook;
    }

    /** The client registry, wired to {@link ClientConfig}. Created on first use. */
    public static PlumeRegistry instance() {
        return Holder.INSTANCE;
    }

    private static final class Holder {
        static final PlumeRegistry INSTANCE = new PlumeRegistry(
                () -> ClientConfig.CLUSTER_RADIUS.get(),
                () -> ClientConfig.CLUSTER_MAX_ANGLE_DEG.get(),
                () -> ClientConfig.CLUSTER_REBUILD_TICKS.get(),
                () -> ClientConfig.CLUSTER_WIDTH_SCALE.get(),
                (cluster, gameTime) -> { });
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
            entries[i].source.sample();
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

    /** Regroups all sources: one {@link ClusterBuilder} pass per frame. */
    private void rebuild() {
        int n = size;
        ensureMemberCapacity(n);
        for (int i = 0; i < n; i++) {
            frames[i] = entries[i].source.frame();
            grouped[i] = false;
        }
        double radiusPerWidth = clusterRadius.getAsDouble();
        double maxAngle = maxAngleDeg.getAsDouble();

        int total = 0;
        for (int i = 0; i < n; i++) {
            if (grouped[i]) {
                continue;
            }
            Object frame = frames[i];
            int m = 0;
            for (int j = i; j < n; j++) {
                if (!grouped[j] && frames[j] == frame) {
                    grouped[j] = true;
                    PlumeSource s = entries[j].source;
                    pos[3 * m] = s.nx();
                    pos[3 * m + 1] = s.ny();
                    pos[3 * m + 2] = s.nz();
                    dir[3 * m] = s.dx();
                    dir[3 * m + 1] = s.dy();
                    dir[3 * m + 2] = s.dz();
                    mergeRadius[m] = radiusPerWidth * Math.max(1, s.width());
                    groupMembers[m++] = j;
                }
            }
            int k = ClusterBuilder.build(m, pos, dir, mergeRadius, maxAngle, clusterIds);
            for (int t = 0; t < m; t++) {
                entries[groupMembers[t]].clusterIndex = total + clusterIds[t];
            }
            total += k;
        }
        Arrays.fill(frames, 0, n, null);

        ensureClusterCapacity(total);
        for (int c = total; c < clusterCount; c++) {
            clusters[c].reset();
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
            c.cx += s.nx();
            c.cy += s.ny();
            c.cz += s.nz();
            c.ax += s.dx();
            c.ay += s.dy();
            c.az += s.dz();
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
            double length = Math.sqrt(c.ax * c.ax + c.ay * c.ay + c.az * c.az);
            if (length > 1e-9) {
                c.ax /= length;
                c.ay /= length;
                c.az /= length;
            } else {
                c.ax = c.leader.dx();
                c.ay = c.leader.dy();
                c.az = c.leader.dz();
            }
            c.power = (float) (powerSum[ci] / count);
            c.style = mostCommonStyle(ci, c.leader.style());
        }

        for (int i = 0; i < size; i++) {
            Entry entry = entries[i];
            PlumeSource s = entry.source;
            int ci = entry.clusterIndex;
            PlumeCluster c = clusters[ci];
            double vx = s.nx() - c.cx;
            double vy = s.ny() - c.cy;
            double vz = s.nz() - c.cz;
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
        }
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
        groupMembers = new int[capacity];
        frames = new Object[capacity];
        grouped = new boolean[capacity];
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

        Entry(Object key, PlumeSource source) {
            this.key = key;
            this.source = source;
        }
    }
}
