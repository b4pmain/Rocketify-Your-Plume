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

    /** Rays left this tick. */
    public int remaining() {
        return remaining;
    }

    /** Takes {@code n} rays if that many remain; otherwise takes nothing and returns false. */
    public boolean tryConsume(int n) {
        if (n < 0 || n > remaining) {
            return false;
        }
        remaining -= n;
        return true;
    }

    /**
     * True on the ticks where {@code floor((t + phase) * r / 20)} steps up, which gives exactly {@code r} due ticks
     * in any 20 consecutive ticks (gaps differ by at most one). The rate is clamped to 20; zero or less is never due.
     */
    public static boolean isDue(long gameTime, int phase, int raysPerSecond) {
        if (raysPerSecond <= 0) {
            return false;
        }
        long r = Math.min(raysPerSecond, 20);
        long t = gameTime + phase;
        return Math.floorDiv(t * r, 20L) != Math.floorDiv((t - 1) * r, 20L);
    }

    /**
     * Whether a cluster casts this tick: never twice for one game time (a paused game repeats it), otherwise
     * when a cast is pending (refused by the budget, or requested by a reset) or its phase is due.
     */
    public static boolean shouldCast(boolean pending, long gameTime, long lastRayTime, int phase, int raysPerSecond) {
        return gameTime != lastRayTime && (pending || isDue(gameTime, phase, raysPerSecond));
    }

    /** A well-mixed, phase in [0, 20) for a stable key, so neighbouring keys land on different ticks. */
    public static int phase(long key) {
        long h = key;
        h = (h ^ (h >>> 30)) * 0xBF58476D1CE4E5B9L;
        h = (h ^ (h >>> 27)) * 0x94D049BB133111EBL;
        h ^= h >>> 31;
        return (int) ((h >>> 33) % 20);
    }
}
