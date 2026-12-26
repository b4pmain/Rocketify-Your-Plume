package dev.rocketify.plume.client.render;

import net.minecraft.core.Direction;

/**
 * Decides whether CPS's vector thruster nozzle model must be mirrored on a vertical (up/down) thruster so that it
 * tilts the same way as the exhaust.
 *
 * <p>CPS draws the nozzle from the gimbal coordinates and works out the exhaust from them separately, and the two
 * only agree if the renderer's mirroring matches the sideways axis {@code computeRight} picks for a vertical
 * thruster. That axis differs between CPS versions (1.1.5 mirrors it, 2.x does not), so the choice is measured
 * against the real exhaust instead of being hard-coded.
 *
 * <p>The answer is fixed per block entity class and facing, so it is remembered: the tilt passing through zero can
 * then never flicker the nozzle. Render thread only.
 */
public final class VectorNozzle {
    private static final double MIN_AGREEMENT = 1e-4;
    /** Per class, indexed by {@link Direction#ordinal()} (down 0, up 1); null until a tilted exhaust was seen. */
    private static final ClassValue<Boolean[]> MIRRORED = new ClassValue<>() {
        @Override
        protected Boolean[] computeValue(Class<?> type) {
            return new Boolean[2];
        }
    };

    private VectorNozzle() {
    }

    /**
     * Whether to mirror the nozzle of a vertical thruster of class {@code type}: gimbal coordinates
     * {@code (vectorX, vectorY)}, exhaust direction with horizontal part {@code (exhaustX, exhaustZ)}. Until that
     * class and facing has been seen tilted, this is what CPS does itself (mirror up only).
     */
    public static boolean mirrored(Class<?> type, Direction facing, double vectorX, double vectorY,
                                   double exhaustX, double exhaustZ) {
        Boolean[] known = MIRRORED.get(type);
        Boolean value = known[facing.ordinal()];
        if (value == null) {
            double agreement = agreement(facing, vectorX, vectorY, exhaustX, exhaustZ);
            if (!(Math.abs(agreement) > MIN_AGREEMENT)) {
                return facing == Direction.UP;
            }
            value = agreement < 0;
            known[facing.ordinal()] = value;
        }
        return value;
    }

    /**
     * Positive when the unmirrored nozzle leans the same way as the exhaust. CPS turns the model (exhaust along +Z,
     * leaning toward {@code (vectorX, vectorY)}) by 90 degrees about X for up and -90 for down, so it leans toward
     * horizontal {@code (vectorX, vectorY)} or {@code (vectorX, -vectorY)}.
     */
    static double agreement(Direction facing, double vectorX, double vectorY, double exhaustX, double exhaustZ) {
        return vectorX * exhaustX + (facing == Direction.UP ? vectorY : -vectorY) * exhaustZ;
    }
}
