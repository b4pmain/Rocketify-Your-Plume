package dev.rocketify.plume.newton.client;

import dev.propulsionteam.propulsionsimulated.content.thruster.AbstractThrusterBlockEntity;
import dev.ryanhcode.sable.Sable;
import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.WeakHashMap;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * Weak set of client-side thruster block entities, for the NewtonThree debug cone & collision-disk gizmo renderer.
 * Projects thruster positions out of Sable sublevels so ship-mounted thrusters are never rejected as plot-space far.
 */
public final class ClientThrusterTracker {
    public static final double MAX_DISTANCE = 256.0;
    private static final double MAX_DISTANCE_SQ = MAX_DISTANCE * MAX_DISTANCE;

    private static final WeakHashMap<AbstractThrusterBlockEntity, Boolean> MEMBERS = new WeakHashMap<>();
    private static final ArrayList<WeakReference<AbstractThrusterBlockEntity>> REFS = new ArrayList<>();

    private ClientThrusterTracker() {}

    public static void add(AbstractThrusterBlockEntity be, Vec3 camera) {
        if (be.isRemoved() || tooFar(be, camera)) return;
        if (MEMBERS.put(be, Boolean.TRUE) == null) REFS.add(new WeakReference<>(be));
    }

    public static int size() {
        return REFS.size();
    }

    public static AbstractThrusterBlockEntity get(int i) {
        return REFS.get(i).get();
    }

    public static void prune(Vec3 camera) {
        for (int i = REFS.size() - 1; i >= 0; i--) {
            AbstractThrusterBlockEntity be = REFS.get(i).get();
            if (be == null || be.isRemoved() || tooFar(be, camera)) {
                if (be != null) MEMBERS.remove(be);
                int last = REFS.size() - 1;
                REFS.set(i, REFS.get(last));
                REFS.remove(last);
            }
        }
    }

    public static void clear() {
        MEMBERS.clear();
        REFS.clear();
    }

    private static boolean tooFar(AbstractThrusterBlockEntity be, Vec3 camera) {
        Level level = be.getLevel();
        if (level == null) return true;
        Vec3 worldPos = Sable.HELPER.projectOutOfSubLevel(level, Vec3.atCenterOf(be.getBlockPos()));
        return worldPos.distanceToSqr(camera) > MAX_DISTANCE_SQ;
    }
}
