package dev.rocketify.plume.client.audio;

import dev.createpropulsionsimulated.client.sound.ThrusterSoundProfile;
import dev.propulsionteam.propulsionsimulated.content.thruster.AbstractThrusterBlockEntity;
import dev.rocketify.plume.audio.ThrusterSoundVariant;
import dev.rocketify.plume.config.ClientConfig;
import dev.rocketify.plume.registry.ModSoundEvents;
import dev.rocketify.plume.style.PlumeStyle;
import dev.rocketify.plume.style.RocketifyStyleHolder;
import dev.rocketify.plume.style.ThrusterStyles;
import java.util.EnumMap;
import java.util.Map;
import org.jetbrains.annotations.Nullable;

/**
 * Client-side resolver mapping Rocketify thruster audio variants to cached CPS {@link ThrusterSoundProfile}
 * instances. Profiles are cached by identity because CPS's {@code ThrusterSoundState} compares profiles with
 * {@code !=} to detect switches.
 */
public final class ThrusterAudioProfiles {
    private static final Map<ThrusterSoundVariant, ThrusterSoundProfile> PROFILES =
            new EnumMap<>(ThrusterSoundVariant.class);

    static {
        PROFILES.put(ThrusterSoundVariant.METHALOX_1, new ThrusterSoundProfile(
                ModSoundEvents.METHALOX_START,
                ModSoundEvents.METHALOX_FIRE,
                ModSoundEvents.METHALOX_SHUTDOWN));
    }

    private ThrusterAudioProfiles() {
    }

    /**
     * Returns the Rocketify {@link ThrusterSoundProfile} for {@code thruster} when audio override is enabled and a
     * matching custom SFX variant exists; otherwise returns {@code original} (CPS's default profile).
     */
    public static ThrusterSoundProfile resolveProfile(AbstractThrusterBlockEntity thruster,
                                                      ThrusterSoundProfile original) {
        if (!ClientConfig.OVERRIDE_CPS_THRUSTER_AUDIO.get() || thruster == null) {
            return original;
        }
        ThrusterSoundVariant variant = resolveVariant(thruster);
        if (variant == null) {
            return original;
        }
        ThrusterSoundProfile custom = PROFILES.get(variant);
        return custom != null ? custom : original;
    }

    @Nullable
    public static ThrusterSoundVariant resolveVariant(AbstractThrusterBlockEntity thruster) {
        if (thruster instanceof RocketifyStyleHolder holder) {
            ThrusterSoundVariant explicit = holder.rocketify$explicitAudio();
            if (explicit != null && explicit != ThrusterSoundVariant.AUTO) {
                return explicit;
            }
        }
        PlumeStyle style = ThrusterStyles.effectiveStyle(thruster);
        return ThrusterSoundVariant.defaultForStyle(style);
    }
}
