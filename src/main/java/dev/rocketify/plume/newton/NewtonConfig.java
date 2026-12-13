package dev.rocketify.plume.newton;

import net.neoforged.fml.ModList;
import net.neoforged.neoforge.common.ModConfigSpec;

/**
 * Integrated NewtonThree plume-impingement physics config (Newton's 3rd law exhaust push onto other Sable sublevels).
 * Yields automatically if the standalone {@code newtonthree} mod is also installed so forces are never doubled.
 */
public final class NewtonConfig {
    private static final ModConfigSpec.Builder BUILDER = new ModConfigSpec.Builder();

    public static final ModConfigSpec.BooleanValue ENABLED = BUILDER
            .comment("Master switch for integrated NewtonThree exhaust plume push onto other Sable sublevels.")
            .define("enabled", true);
    public static final ModConfigSpec.DoubleValue PLUME_LENGTH = BUILDER
            .comment("Length of the exhaust push cone in blocks (when scaleConeWithPlume is false).")
            .defineInRange("plumeLength", 16.0, 1.0, 64.0);
    public static final ModConfigSpec.DoubleValue PLUME_HALF_ANGLE_DEG = BUILDER
            .comment("Half-angle of the exhaust push cone in degrees.")
            .defineInRange("plumeHalfAngleDeg", 10.0, 0.0, 45.0);
    public static final ModConfigSpec.IntValue SAMPLE_RAYS = BUILDER
            .comment("Rays sampled per thruster per sample.")
            .defineInRange("sampleRays", 9, 1, 32);
    public static final ModConfigSpec.DoubleValue FALLOFF_EXPONENT = BUILDER
            .comment("Exponent of the distance falloff: (1 - d/length)^k.")
            .defineInRange("falloffExponent", 2.0, 0.1, 8.0);
    public static final ModConfigSpec.DoubleValue PLUME_FORCE_MULTIPLIER = BUILDER
            .comment("Multiplier applied to the force pushed onto targets.")
            .defineInRange("plumeForceMultiplier", 1.0, 0.0, 10.0);
    public static final ModConfigSpec.IntValue SAMPLE_INTERVAL_TICKS = BUILDER
            .comment("Ticks between plume samples per thruster.")
            .defineInRange("sampleIntervalTicks", 2, 1, 20);
    public static final ModConfigSpec.IntValue MAX_RAYS_PER_TICK = BUILDER
            .comment("Global raycast budget per server tick (0 = no sampling).")
            .defineInRange("maxRaysPerTick", 512, 0, 8192);
    public static final ModConfigSpec.BooleanValue SCALE_CONE_WITH_PLUME = BUILDER
            .comment("Take push cone length/width from Rocketify Plume when its visual override is on.")
            .define("scaleConeWithPlume", true);
    public static final ModConfigSpec.BooleanValue SPLASH_PUSH_ENABLED = BUILDER
            .comment("Also push other Sable sublevels caught inside the radial collision disk/cylinder when exhaust hits a surface.")
            .define("splashPushEnabled", true);
    public static final ModConfigSpec.IntValue SPLASH_RAYS = BUILDER
            .comment("Radial rays sampled around the collision disk/cylinder when another sublevel is nearby.")
            .defineInRange("splashRays", 8, 4, 32);
    public static final ModConfigSpec.DoubleValue SPLASH_SPREAD = BUILDER
            .comment("How wide the collision push disk spreads per block of remaining plume length.")
            .defineInRange("splashSpread", 0.35, 0.0, 2.0);
    public static final ModConfigSpec.DoubleValue SPLASH_MAX_RADIUS = BUILDER
            .comment("Maximum outer radius, in blocks, of the radial collision push disk/cylinder.")
            .defineInRange("splashMaxRadius", 24.0, 1.0, 64.0);
    public static final ModConfigSpec.DoubleValue SPLASH_FORCE_MULTIPLIER = BUILDER
            .comment("Multiplier applied to radial collision-disk push relative to direct cone push.")
            .defineInRange("splashForceMultiplier", 0.75, 0.0, 5.0);
    public static final ModConfigSpec.BooleanValue DEBUG_CONE = BUILDER
            .comment("Draw each active thruster's push cone and collision disk gizmos (debug).")
            .define("debugCone", false);

    public static final ModConfigSpec SPEC = BUILDER.build();

    private static volatile Boolean standalonePresent;

    private NewtonConfig() {
    }

    /** True when the old standalone {@code newtonthree} mod is installed alongside Rocketify Plume. */
    public static boolean isStandalonePresent() {
        Boolean cached = standalonePresent;
        if (cached != null) {
            return cached;
        }
        ModList list = ModList.get();
        if (list == null) {
            return false;
        }
        boolean loaded = list.isLoaded("newtonthree");
        standalonePresent = loaded;
        return loaded;
    }

    /** True when integrated NewtonThree physics should run (enabled in config and standalone mod not loaded). */
    public static boolean isActive() {
        return ENABLED.get() && !isStandalonePresent();
    }
}
