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
}
