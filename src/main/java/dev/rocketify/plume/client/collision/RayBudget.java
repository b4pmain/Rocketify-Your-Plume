package dev.rocketify.plume.client.collision;

/**
 * Global per-tick allowance of collision rays, plus the scheduling maths that staggers plumes across ticks.
 * Reset once per client tick; client thread only. No Minecraft types, so it can be unit tested.
 */
public final class RayBudget {
    public static final RayBudget INSTANCE = new RayBudget();

    private int remaining;

    RayBudget() {
    }

    /** Starts a new tick with {@code perTick} rays available (negative counts as zero). */
    public void reset(int perTick) {
        remaining = Math.max(0, perTick);
    }

    /** Takes {@code n} rays if that many remain; otherwise takes nothing and returns false. */
    public boolean tryConsume(int n) {
        if (n < 0 || n > remaining) {
            return false;
        }
        remaining -= n;
        return true;
    }

    /** True on the ticks where {@code (gameTime + phase) % interval == 0}; the interval is clamped to at least 1. */
    public static boolean isDue(long gameTime, int phase, int interval) {
        return Math.floorMod(gameTime + phase, (long) Math.max(1, interval)) == 0;
    }

    /**
     * Whether a cluster casts this tick: never twice for one game time (a paused game repeats it), otherwise
     * when a cast is pending (refused by the budget, or requested by a reset) or its phase is due.
     */
    public static boolean shouldCast(boolean pending, long gameTime, long lastRayTime, int phase, int interval) {
        return gameTime != lastRayTime && (pending || isDue(gameTime, phase, interval));
    }

    /** Ticks between casts for a rays-per-second setting, or -1 when collision is disabled. */
    public static int intervalFor(int raysPerSecond) {
        return raysPerSecond <= 0 ? -1 : Math.max(1, Math.round(20f / raysPerSecond));
    }

    /** A well-mixed, non-negative phase for a stable key, so neighbouring keys land on different ticks. */
    public static int phase(long key) {
        long h = key;
        h = (h ^ (h >>> 30)) * 0xBF58476D1CE4E5B9L;
        h = (h ^ (h >>> 27)) * 0x94D049BB133111EBL;
        h ^= h >>> 31;
        return (int) (h >>> 33);
    }
}
