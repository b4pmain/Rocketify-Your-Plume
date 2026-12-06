package dev.rocketify.plume.client.collision;

import static org.junit.jupiter.api.Assertions.assertEquals;

import dev.ryanhcode.sable.companion.math.Pose3d;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaterniond;
import org.joml.Vector3d;
import org.junit.jupiter.api.Test;

class PlumeCollisionMathTest {
    private static final double EPS = 1e-9;

    @Test
    void normalBackToLocal() {
        Pose3d pose = new Pose3d(
                new Vector3d(12.5, -3.25, 40.0),
                new Quaterniond().rotateZ(Math.toRadians(90)),
                new Vector3d(0.5, 0.5, 0.5),
                new Vector3d(1, 1, 1));
        Vec3 n = new Vec3(0, 1, 0);
        Vec3 world = pose.transformNormal(n);
        Vec3 local = PlumeCollision.toLocalNormal(pose, world);
        assertEquals(n.x, local.x, EPS);
        assertEquals(n.y, local.y, EPS);
        assertEquals(n.z, local.z, EPS);
    }

    @Test
    void searchBoxCoversTheRimRaysOnly() {
        // Rim rays sit at 1.6 base radii; the box adds one block, independent of the splash size.
        assertEquals(1.0, PlumeCollision.searchRadius(0), EPS);
        assertEquals(0.4 * 1.6 + 1, PlumeCollision.searchRadius(0.4), EPS);
        assertEquals(3 * 1.6 + 1, PlumeCollision.searchRadius(3), EPS);
    }

    @Test
    void closestHitWins() {
        assertEquals(2, PlumeCollision.closest(new double[] {3, -1, 1.5, 2}, 4));
        // A hit at distance 0 (a ray starting inside a block) counts.
        assertEquals(1, PlumeCollision.closest(new double[] {0.5, 0, -1}, 3));
        // Only the first n entries are read.
        assertEquals(0, PlumeCollision.closest(new double[] {5, 1}, 1));
        assertEquals(-1, PlumeCollision.closest(new double[] {-1, -1, Double.NaN}, 3));
        assertEquals(-1, PlumeCollision.closest(new double[] {4}, 0));
    }

    @Test
    void nullPoseIdentity() {
        Vec3 n = new Vec3(0.3, -0.5, 0.8);
        Vec3 local = PlumeCollision.toLocalNormal(null, n);
        assertEquals(n.x, local.x, EPS);
        assertEquals(n.y, local.y, EPS);
        assertEquals(n.z, local.z, EPS);
    }
}
