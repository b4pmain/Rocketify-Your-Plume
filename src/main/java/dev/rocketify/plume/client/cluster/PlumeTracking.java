package dev.rocketify.plume.client.cluster;

import dev.propulsionteam.propulsionsimulated.content.thruster.AbstractThrusterBlockEntity;
import dev.rocketify.plume.client.PlumeActivity;
import dev.rocketify.plume.config.SyncedServerValues;
import dev.rocketify.plume.style.PlumeStyle;
import dev.rocketify.plume.style.ThrusterStyles;
import net.minecraft.client.Minecraft;
import org.jetbrains.annotations.Nullable;

/**
 * Feeds CPS thrusters into {@link PlumeRegistries#instance()}, keyed by block entity identity. Kept out of the
 * registry so the registry stays free of Minecraft types. Client thread only.
 */
public final class PlumeTracking {
    private PlumeTracking() {
    }

    /**
     * Called from every client thruster tick. Only active thrusters in the client world (not Ponder scenes) with
     * the override on are tracked.
     */
    public static void track(AbstractThrusterBlockEntity be) {
        if (be.getLevel() != Minecraft.getInstance().level || !shouldTrack(SyncedServerValues.overrideActive(),
                PlumeActivity.isActive(be), ThrusterStyles.effectiveStyle(be))) {
            return;
        }
        PlumeRegistry registry = PlumeRegistries.instance();
        if (registry.sourceForKey(be) == null) {
            registry.add(be, new ThrusterPlumeSource(be));
        }
    }

    /** NONE thrusters are never tracked: no plume, no cluster membership, no collision. */
    public static boolean shouldTrack(boolean overrideOn, boolean active, PlumeStyle style) {
        return overrideOn && active && style != PlumeStyle.NONE;
    }

    @Nullable
    public static PlumeSource sourceFor(AbstractThrusterBlockEntity be) {
        return PlumeRegistries.instance().sourceForKey(be);
    }
}
