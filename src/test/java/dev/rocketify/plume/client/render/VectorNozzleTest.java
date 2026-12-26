package dev.rocketify.plume.client.render;

import com.mojang.math.Axis;
import net.minecraft.core.Direction;
import org.joml.Quaternionf;
import org.joml.Vector3d;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Checks the nozzle against the exhaust maths of both known CPS generations (transcribed from CPS). */
class VectorNozzleTest {
    private static final float[][] TILTS = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}, {0.7f, -0.5f}, {-0.4f, 0.8f}};
    private static final Direction[] VERTICAL = {Direction.UP, Direction.DOWN};

    /** Stand-ins for block entity classes, since the answer is remembered per class. */
    private static final class Cps115 {
    }

    private static final class Cps2 {
    }

    private static final class Untilted {
    }

    /** CPS computeRight for a vertical thruster: 1.1.5 negates the cross product, 2.x falls back to +X. */
    private static Vector3d right(Vector3d forward, boolean cps2) {
        return cps2 ? new Vector3d(1, 0, 0) : new Vector3d(forward).cross(0, 0, 1).normalize().negate();
    }

    private static Vector3d exhaust(Direction facing, float x, float y, boolean cps2) {
        Vector3d forward = new Vector3d(0, facing.getStepY(), 0);
        Vector3d right = right(forward, cps2);
        Vector3d up = new Vector3d(right).cross(forward).normalize();
        double tan = Math.tan(Math.toRadians(30));
        return new Vector3d(forward).negate().fma(x * tan, right).fma(y * tan, up).normalize();
    }

    /** The direction CPS's renderer points the nozzle model in. */
    private static Vector3f nozzle(Direction facing, float x, float y, boolean mirrored) {
        float sign = mirrored ? -1 : 1;
        Quaternionf q = Axis.XP.rotationDegrees(facing == Direction.UP ? -270 : -90)
                .mul(Axis.YP.rotationDegrees(sign * x * 30))
                .mul(Axis.XP.rotationDegrees(sign * -y * 30));
        return new Vector3f(0, 0, 1).rotate(q);
    }

    /** Cosine between the sideways leans of the nozzle and the exhaust: 1 same way, -1 opposite. */
    private static double lean(Vector3f nozzle, Vector3d exhaust) {
        return (nozzle.x * exhaust.x + nozzle.z * exhaust.z)
                / (Math.hypot(nozzle.x, nozzle.z) * Math.hypot(exhaust.x, exhaust.z));
    }

    @Test
    void nozzleFollowsExhaustOnBothCpsGenerations() {
        for (boolean cps2 : new boolean[]{false, true}) {
            Class<?> type = cps2 ? Cps2.class : Cps115.class;
            for (Direction facing : VERTICAL) {
                for (float[] t : TILTS) {
                    Vector3d exhaust = exhaust(facing, t[0], t[1], cps2);
                    boolean mirrored = VectorNozzle.mirrored(type, facing, t[0], t[1], exhaust.x, exhaust.z);
                    assertTrue(lean(nozzle(facing, t[0], t[1], mirrored), exhaust) > 0.99,
                            facing + (cps2 ? " CPS 2.x" : " CPS 1.1.5"));
                }
            }
        }
    }

    @Test
    void stockMirroringIsRightOn115AndWrongForUpOn2() {
        for (Direction facing : VERTICAL) {
            boolean stock = facing == Direction.UP;
            assertEquals(1, lean(nozzle(facing, 1, 0, stock), exhaust(facing, 1, 0, false)), 1e-5);
            assertEquals(facing == Direction.UP ? -1 : 1,
                    lean(nozzle(facing, 1, 0, stock), exhaust(facing, 1, 0, true)), 1e-5);
        }
    }

    @Test
    void untiltedKeepsStockThenRemembersTheMeasuredAnswer() {
        assertTrue(VectorNozzle.mirrored(Untilted.class, Direction.UP, 0, 0, 0, 0));
        assertFalse(VectorNozzle.mirrored(Untilted.class, Direction.DOWN, 0, 0, 0, 0));
        assertFalse(VectorNozzle.mirrored(Untilted.class, Direction.UP, 1, 0, 0.5, 0));
        assertFalse(VectorNozzle.mirrored(Untilted.class, Direction.UP, 0, 0, 0, 0));
    }
}
