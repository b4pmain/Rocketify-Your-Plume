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
import java.util.IdentityHashMap;
import java.util.Map;
import org.jetbrains.annotations.Nullable;

/**
 * Client-side resolver mapping Rocketify thruster audio variants to cached CPS {@link ThrusterSoundProfile}
 * instances and their clip-matched tick durations. Profiles are cached by identity because CPS's
 * {@code ThrusterSoundState} compares profiles with {@code !=} to detect switches.
 */
public final class ThrusterAudioProfiles {
    private static final Map<ThrusterSoundVariant, ThrusterSoundProfile> PROFILES =
            new EnumMap<>(ThrusterSoundVariant.class);
    private static final Map<ThrusterSoundProfile, ThrusterSoundVariant> VARIANTS = new IdentityHashMap<>();

    static {
        register(ThrusterSoundVariant.METHALOX_1, new ThrusterSoundProfile(
                ModSoundEvents.METHALOX_START,
                ModSoundEvents.METHALOX_FIRE,
                ModSoundEvents.METHALOX_SHUTDOWN));
        register(ThrusterSoundVariant.RCS_1, new ThrusterSoundProfile(
                ModSoundEvents.RCS_START,
                ModSoundEvents.RCS_FIRE,
                ModSoundEvents.RCS_SHUTDOWN));
        register(ThrusterSoundVariant.TRADITIONAL_1, new ThrusterSoundProfile(
                ModSoundEvents.TRADITIONAL_START,
                ModSoundEvents.TRADITIONAL_FIRE,
                ModSoundEvents.TRADITIONAL_SHUTDOWN));
        register(ThrusterSoundVariant.PLASMA_1, new ThrusterSoundProfile(
                ModSoundEvents.PLASMA_START,
                ModSoundEvents.PLASMA_FIRE,
                ModSoundEvents.PLASMA_SHUTDOWN));
        register(ThrusterSoundVariant.SOLID_1, new ThrusterSoundProfile(
                ModSoundEvents.SOLID_START,
                ModSoundEvents.SOLID_FIRE,
                ModSoundEvents.SOLID_SHUTDOWN));
        register(ThrusterSoundVariant.ION_1, new ThrusterSoundProfile(
                ModSoundEvents.ION_START,
                ModSoundEvents.ION_FIRE,
                ModSoundEvents.ION_SHUTDOWN));
        register(ThrusterSoundVariant.VENT_1, new ThrusterSoundProfile(
                ModSoundEvents.VENT_START,
                ModSoundEvents.VENT_FIRE,
                ModSoundEvents.VENT_SHUTDOWN));
    }

    private ThrusterAudioProfiles() {
    }

    private static void register(ThrusterSoundVariant variant, ThrusterSoundProfile profile) {
        PROFILES.put(variant, profile);
        VARIANTS.put(profile, variant);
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

    /**
     * True when Rocketify audio is on and the thruster resolves to {@link ThrusterSoundVariant#NONE} (chosen
     * explicitly, or {@code AUTO} on a None plume): CPS is then told the thruster is not firing, so it plays nothing.
     */
    public static boolean isSilenced(AbstractThrusterBlockEntity thruster) {
        if (!ClientConfig.OVERRIDE_CPS_THRUSTER_AUDIO.get() || thruster == null) {
            return false;
        }
        ThrusterSoundVariant variant = resolveVariant(thruster);
        return variant != null && variant.silent();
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

    public static int startupLifetimeTicks(@Nullable ThrusterSoundProfile profile, int fallback) {
        ThrusterSoundVariant v = profile == null ? null : VARIANTS.get(profile);
        return v != null && v.startupLifetimeTicks() > 0 ? v.startupLifetimeTicks() : fallback;
    }

    public static int startupTransitionTicks(@Nullable ThrusterSoundProfile profile, int fallback) {
        ThrusterSoundVariant v = profile == null ? null : VARIANTS.get(profile);
        return v != null && v.startupTransitionTicks() > 0 ? v.startupTransitionTicks() : fallback;
    }

    public static int shutdownLifetimeTicks(@Nullable ThrusterSoundProfile profile, int fallback) {
        ThrusterSoundVariant v = profile == null ? null : VARIANTS.get(profile);
        return v != null && v.shutdownLifetimeTicks() > 0 ? v.shutdownLifetimeTicks() : fallback;
    }
}
