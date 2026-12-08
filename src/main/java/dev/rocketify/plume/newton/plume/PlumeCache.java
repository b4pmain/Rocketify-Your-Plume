package dev.rocketify.plume.newton.plume;

import java.util.function.Predicate;

/**
 * Fixed-capacity per-thruster hit storage. Filled by the sampler (server tick), read by the
 * force applier (physics substep) without allocation. No Minecraft/Sable dependencies.
 */
public final class PlumeCache<T> {
    public static final int CAPACITY = 32;

    @FunctionalInterface
    public interface HitConsumer<T> {
        void accept(T target, double lx, double ly, double lz, double weight);
    }

    private final Object[] targets = new Object[CAPACITY];
    private final double[] lx = new double[CAPACITY];
    private final double[] ly = new double[CAPACITY];
    private final double[] lz = new double[CAPACITY];
    private final double[] weight = new double[CAPACITY];
    private int count;

    /** Set when the ray budget refused sampling; scheduler treats the cache as due next tick. */
    public boolean deferred;

    public int count() {
        return count;
    }

    /** Empties the hits and nulls targets for GC. Does not touch {@link #deferred}. */
    public void clear() {
        java.util.Arrays.fill(targets, 0, count, null);
        count = 0;
    }

    /** Ignored when full. */
    public void add(T target, double x, double y, double z, double w) {
        if (count >= CAPACITY) return;
        targets[count] = target;
        lx[count] = x;
        ly[count] = y;
        lz[count] = z;
        weight[count] = w;
        count++;
    }

    @SuppressWarnings("unchecked")
    public T target(int i) {
        return (T) targets[i];
    }

    public double lx(int i) {
        return lx[i];
    }

    public double ly(int i) {
        return ly[i];
    }

    public double lz(int i) {
        return lz[i];
    }

    public double weight(int i) {
        return weight[i];
    }

    /** Visits non-removed hits. Allocation-free; pass cached lambda instances. */
    @SuppressWarnings("unchecked")
    public void forEachLive(Predicate<T> removed, HitConsumer<T> c) {
        for (int i = 0; i < count; i++) {
            T t = (T) targets[i];
            if (removed.test(t)) continue;
            c.accept(t, lx[i], ly[i], lz[i], weight[i]);
        }
    }
}
