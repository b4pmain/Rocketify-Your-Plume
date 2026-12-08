package dev.rocketify.plume.newton.plume;

/** Per-tick ray budget and staggering. Static state; server thread only. */
public final class SampleScheduler {
    private static int budget;

    private SampleScheduler() {}

    public static void resetTickBudget(int rays) {
        budget = rays;
    }

    /** murmur3 fmix64 finalizer: decorrelates packed BlockPos longs (Y lives in the low bits) before staggering. */
    public static long phaseHash(long k) {
        k ^= k >>> 33;
        k *= 0xff51afd7ed558ccdL;
        k ^= k >>> 33;
        k *= 0xc4ceb9fe1a85ec53L;
        k ^= k >>> 33;
        return k;
    }

    public static boolean isDue(long gameTime, long posHash, int interval) {
        return Math.floorMod(gameTime + posHash, (long) interval) == 0;
    }

    /** Consumes and returns true if budget >= rays; otherwise leaves the budget untouched. */
    public static boolean tryConsume(int rays) {
        if (budget < rays) return false;
        budget -= rays;
        return true;
    }

    public static int remaining() {
        return budget;
    }
}
