package dev.rocketify.plume.client.render;

/** Plume mesh detail: rings along the length and segments around the circumference. */
public enum Lod {
    NEAR(32, 16),
    MID(16, 10),
    FAR(8, 6);

    public final int rings;
    public final int segments;

    Lod(int rings, int segments) {
        this.rings = rings;
        this.segments = segments;
    }

    /** NEAR up to {@code near}, MID up to {@code far}, FAR beyond. Thresholds are swapped if reversed. */
    public static Lod forDistance(double d, double near, double far) {
        if (near > far) {
            double tmp = near;
            near = far;
            far = tmp;
        }
        if (d <= near) {
            return NEAR;
        }
        return d <= far ? MID : FAR;
    }

    /** Plume size, in blocks, at which on-screen size equals that of a reference plume at the same distance. */
    static final double REF = 20;
    /** Smallest size used, so a tiny plume cannot divide the distance into nothing. */
    static final double REF_MIN = 2;
    /** Hysteresis: a boundary moves out by this fraction while the previous LOD is on its finer side, and in by it otherwise. */
    static final double HYSTERESIS = 0.1;

    /** Distance scaled by apparent size: a plume smaller than {@link #REF} reads as farther away. */
    public static double effectiveDistance(double d, double length, double baseRadius) {
        double size = Math.max(REF_MIN, Math.max(length, 4 * baseRadius));
        return d * REF / size;
    }

    /**
     * Like {@link #forDistance} but sticky: boundary i (0 = NEAR/MID at {@code near}, 1 = MID/FAR at {@code far}) is
     * pushed out by {@link #HYSTERESIS} when {@code previousOrdinal} is on its finer side and pulled in otherwise.
     * A negative previous ordinal means none, giving plain {@link #forDistance}.
     */
    public static Lod select(double dEff, double near, double far, int previousOrdinal) {
        if (previousOrdinal < 0) {
            return forDistance(dEff, near, far);
        }
        if (near > far) {
            double tmp = near;
            near = far;
            far = tmp;
        }
        near *= previousOrdinal <= 0 ? 1 + HYSTERESIS : 1 - HYSTERESIS;
        far *= previousOrdinal <= 1 ? 1 + HYSTERESIS : 1 - HYSTERESIS;
        if (dEff <= near) {
            return NEAR;
        }
        return dEff <= far ? MID : FAR;
    }

    /**
     * The level for a plume {@code d} blocks away: {@link #select} on the {@link #effectiveDistance} of a plume of
     * {@code sizeLength} and {@code baseRadius}, never finer than {@link #forDistance} on {@code d}. Pass the plume's
     * full-power length as {@code sizeLength} (not its drawn length), so throttle never changes the level.
     */
    public static Lod forPlume(double d, double sizeLength, double baseRadius, double near, double far,
                               int previousOrdinal) {
        return coarser(select(effectiveDistance(d, sizeLength, baseRadius), near, far, previousOrdinal),
                forDistance(d, near, far));
    }

    /** The coarser (higher ordinal) of two levels. */
    public static Lod coarser(Lod a, Lod b) {
        return a.ordinal() >= b.ordinal() ? a : b;
    }
}
