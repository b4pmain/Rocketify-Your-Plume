package dev.rocketify.plume.client.collision;

/**
 * Debug counters for plume collision, summed over one-second windows of game time: casts made, casts refused by
 * the {@link RayBudget}, candidates (other sublevels) per cast, and the clusters left pending on the last complete
 * tick. Fields only, so counting allocates nothing. Client thread only; no Minecraft types, so it can be unit
 * tested. {@link PlumeCollision} feeds it when {@code -Drocketify.debugCollision=true} and logs each window.
 */
final class CollisionStats {
    /** Window length: one second of game time. */
    static final long WINDOW_TICKS = 20;

    private long tick = Long.MIN_VALUE;
    private long windowStart = Long.MIN_VALUE;
    private int casts;
    private int refusals;
    private long candidateSum;
    private int candidateMax;
    private int pendingThisTick;
    private int pendingLastTick;

    /**
     * Called before each cluster's update. On the first call of a new tick, closes the previous tick's pending count.
     *
     * @return true when the current window has run a full second; log it, then call {@link #startWindow}
     */
    boolean beginTick(long gameTime) {
        if (gameTime != tick) {
            pendingLastTick = tick == Long.MIN_VALUE ? 0 : pendingThisTick;
            pendingThisTick = 0;
            tick = gameTime;
        }
        if (windowStart == Long.MIN_VALUE || gameTime < windowStart) {
            // First call, or the game time went back (a new world): start over.
            startWindow(gameTime);
            return false;
        }
        return gameTime - windowStart >= WINDOW_TICKS;
    }

    /** Starts a new window at {@code gameTime}, clearing the cast counters. */
    void startWindow(long gameTime) {
        windowStart = gameTime;
        casts = 0;
        refusals = 0;
        candidateSum = 0;
        candidateMax = 0;
    }

    /** Records a cast against {@code candidates} other sublevels. */
    void cast(int candidates) {
        casts++;
        candidateSum += candidates;
        if (candidates > candidateMax) {
            candidateMax = candidates;
        }
    }

    /** Records a cast the ray budget refused. */
    void refused() {
        refusals++;
    }

    /** Records a cluster still pending a cast after its update. */
    void pending() {
        pendingThisTick++;
    }

    int casts() {
        return casts;
    }

    int refusals() {
        return refusals;
    }

    double meanCandidates() {
        return casts == 0 ? 0 : (double) candidateSum / casts;
    }

    int maxCandidates() {
        return candidateMax;
    }

    /** Clusters left pending on the last complete tick. */
    int pendingClusters() {
        return pendingLastTick;
    }
}
