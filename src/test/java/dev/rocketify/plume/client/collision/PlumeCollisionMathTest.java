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
    void nullPoseIdentity() {
        Vec3 n = new Vec3(0.3, -0.5, 0.8);
        Vec3 local = PlumeCollision.toLocalNormal(null, n);
        assertEquals(n.x, local.x, EPS);
        assertEquals(n.y, local.y, EPS);
        assertEquals(n.z, local.z, EPS);
    }
}
