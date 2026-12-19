package dev.rocketify.plume.client.audio;

import dev.propulsionteam.propulsionsimulated.content.thruster.AbstractThrusterBlockEntity;
import dev.rocketify.plume.audio.SoundTravelDelay;
import dev.rocketify.plume.config.ClientConfig;
import dev.ryanhcode.sable.Sable;
import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.Vec3;

/**
 * Decides, per thruster per tick, whether CPS's sound controller should treat it as firing: the real firing state,
 * silenced for the None sound, then delayed by sound travel time ({@link SoundTravelDelay}). With Rocketify audio off
 * CPS gets the real state untouched. Each client measures its own distance, so it is right for every player in
 * multiplayer and costs the server nothing.
 */
public final class ThrusterSoundTiming {
    private ThrusterSoundTiming() {
    }

    public static boolean audiblyFiring(AbstractThrusterBlockEntity thruster, boolean firing) {
        if (!ClientConfig.OVERRIDE_CPS_THRUSTER_AUDIO.get()) {
            // Keep any previously allocated delay line synced with the real state so toggling override off/on
            // never replays stale in-flight ignition/cutoff transitions.
            SoundTravelDelay existing = ((SoundTravelDelay.Holder) thruster).rocketify$existingSoundDelay();
            if (existing != null) {
                existing.reset(firing);
            }
            return firing;
        }
        boolean audible = firing && !ThrusterAudioProfiles.isSilenced(thruster);
        SoundTravelDelay delay = ((SoundTravelDelay.Holder) thruster).rocketify$soundDelay();
        if (!ClientConfig.SOUND_TRAVEL_DELAY.get()) {
            delay.reset(audible);
            return audible;
        }
        return delay.update(audible, () -> listenerDistance(thruster));
    }

    /** Distance from the local player to the thruster's world position (projected out of its Sable sublevel). */
    static double listenerDistance(AbstractThrusterBlockEntity thruster) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || thruster.getLevel() == null) {
            return 0;
        }
        Vec3 world = Sable.HELPER.projectOutOfSubLevel(thruster.getLevel(), Vec3.atCenterOf(thruster.getBlockPos()));
        return Math.sqrt(mc.player.distanceToSqr(world));
    }
}
