package dev.rocketify.plume.client.render;

import org.joml.Quaternionf;

/**
 * The plume-local frame: the plume runs along -Y from the cluster centroid. Shared by the renderer and the
 * collision code so both use the same rotation convention.
 */
public final class PlumeFrame {
    private PlumeFrame() {
    }

    /** Writes the rotation taking plume-local -Y onto the unit axis {@code (ax, ay, az)} into {@code dest}. */
    public static Quaternionf axisRotation(double ax, double ay, double az, Quaternionf dest) {
        return dest.rotationTo(0f, -1f, 0f, (float) ax, (float) ay, (float) az);
    }
}
