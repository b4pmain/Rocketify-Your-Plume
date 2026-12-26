package dev.rocketify.plume.config;

import net.neoforged.neoforge.common.ModConfigSpec;

/** Client-only rendering, clustering and collision settings. */
public final class ClientConfig {
    public enum RenderMode { BEACON, EYES, LIGHTNING }

    public static final ModConfigSpec SPEC;

    public static final ModConfigSpec.EnumValue<RenderMode> RENDER_MODE;
    public static final ModConfigSpec.IntValue MAX_RENDER_DISTANCE;
    public static final ModConfigSpec.IntValue LOD_NEAR;
    public static final ModConfigSpec.IntValue LOD_FAR;
    public static final ModConfigSpec.IntValue MAX_DIAMONDS;
    public static final ModConfigSpec.DoubleValue BRIGHTNESS;
    public static final ModConfigSpec.DoubleValue CLUSTER_RADIUS;
    public static final ModConfigSpec.DoubleValue CLUSTER_MAX_ANGLE_DEG;
    public static final ModConfigSpec.DoubleValue CLUSTER_WIDTH_SCALE;
    public static final ModConfigSpec.IntValue CLUSTER_REBUILD_TICKS;
    public static final ModConfigSpec.IntValue COLLISION_RAYS_PER_SECOND;
    public static final ModConfigSpec.IntValue MAX_RAYS_PER_TICK;
    public static final ModConfigSpec.DoubleValue SPLASH_SPREAD;
    public static final ModConfigSpec.IntValue SPLASH_MAX_RADIUS;
    public static final ModConfigSpec.BooleanValue DEPTH_PASS;
    public static final ModConfigSpec.IntValue FADE_TICKS;
    public static final ModConfigSpec.BooleanValue PLUME_BEND;
    public static final ModConfigSpec.DoubleValue BEND_MAX_ANGLE_DEG;
    public static final ModConfigSpec.BooleanValue PLUME_EXPANSION;
    public static final ModConfigSpec.DoubleValue EXPANSION_MIN_Y;
    public static final ModConfigSpec.DoubleValue EXPANSION_MAX_Y;
    public static final ModConfigSpec.BooleanValue OVERRIDE_CPS_THRUSTER_AUDIO;
    public static final ModConfigSpec.BooleanValue DOPPLER_EFFECT;
    public static final ModConfigSpec.BooleanValue DISTANCE_LOW_PASS;
    public static final ModConfigSpec.BooleanValue SOUND_TRAVEL_DELAY;

    static {
        ModConfigSpec.Builder b = new ModConfigSpec.Builder();
        RENDER_MODE = b
                .comment("Render type used for plume geometry: BEACON, EYES or LIGHTNING.")
                .defineEnum("renderMode", RenderMode.BEACON);
        MAX_RENDER_DISTANCE = b
                .comment("Maximum distance, in blocks, at which plumes are rendered. Thruster renderers' view distance is raised",
                        "to match while the override is on. Block entities still only exist inside loaded chunks or",
                        "sublevels, so plumes beyond that range cannot render.")
                .defineInRange("maxRenderDistance", 16384, 16, 65536);
        LOD_NEAR = b
                .comment("Level-of-detail near threshold, in blocks. Closer than this uses full detail.")
                .defineInRange("lodNear", 48, 8, 4096);
        LOD_FAR = b
                .comment("Level-of-detail far threshold, in blocks. Beyond this uses the lowest detail.")
                .defineInRange("lodFar", 128, 16, 16384);
        MAX_DIAMONDS = b
                .comment("Maximum number of shock diamonds drawn per plume.")
                .defineInRange("maxDiamonds", 8, 0, 32);
        BRIGHTNESS = b
                .comment("Global alpha/colour multiplier for plumes.")
                .defineInRange("brightness", 1.0, 0.0, 4.0);
        CLUSTER_RADIUS = b
                .comment("Merge radius as a multiplier on thruster width: thrusters whose nozzles are within",
                        "clusterRadius x width blocks of each other can merge into one cluster plume.")
                .defineInRange("clusterRadius", 1.4, 0.25, 8.0);
        CLUSTER_MAX_ANGLE_DEG = b
                .comment("Maximum angle, in degrees, between thruster directions for them to cluster.")
                .defineInRange("clusterMaxAngleDeg", 10.0, 0.0, 90.0);
        CLUSTER_WIDTH_SCALE = b
                .comment("Scale applied to the width of a clustered plume.")
                .defineInRange("clusterWidthScale", 1.0, 0.1, 4.0);
        CLUSTER_REBUILD_TICKS = b
                .comment("How often, in ticks, clusters are rebuilt.")
                .defineInRange("clusterRebuildTicks", 10, 1, 100);
        COLLISION_RAYS_PER_SECOND = b
                .comment("Collision ray casts per second for each plume (spread evenly, so 10 casts at 2-tick gaps).",
                        "0 disables plume collision.")
                .defineInRange("collisionRaysPerSecond", 10, 0, 20);
        MAX_RAYS_PER_TICK = b
                .comment("Global budget of collision rays cast per tick across all plumes. Each collision refresh casts",
                        "5 rays, so the minimum is 5. Use collisionRaysPerSecond = 0 to disable collision.")
                .defineInRange("maxRaysPerTick", 256, 5, 4096);
        SPLASH_SPREAD = b
                .comment("How strongly a plume spreads out when it hits a surface.")
                .defineInRange("splashSpread", 0.35, 0.0, 2.0);
        SPLASH_MAX_RADIUS = b
                .comment("Maximum radius, in blocks, of the splash where a plume hits a surface. 0 draws no splash.")
                .defineInRange("splashMaxRadius", 24, 0, 64);
        DEPTH_PASS = b
                .comment("Under an Iris shaderpack, also write each plume's outer hull to the depth buffer late in the frame,",
                        "so deferred packs do not paint the sky over plumes. No effect without a shaderpack.")
                .define("depthPass", true);
        FADE_TICKS = b
                .comment("Ticks a plume keeps fading out after its thruster shuts down, instead of vanishing at once.",
                        "0 removes the plume immediately.")
                .defineInRange("fadeTicks", 10, 0, 40);
        PLUME_BEND = b
                .comment("Bend the tail of a plume away from sideways motion.")
                .define("plumeBend", true);
        BEND_MAX_ANGLE_DEG = b
                .comment("Largest angle, in degrees, the tail of a plume can bend away from its axis.")
                .defineInRange("bendMaxAngleDeg", 60.0, 0.0, 85.0);
        PLUME_EXPANSION = b
                .comment("Expand plume diameter linearly with altitude (0 deg at expansionMinY to 45 deg at expansionMaxY),",
                        "fading out shock diamonds as the atmosphere thins.")
                .define("plumeExpansion", true);
        EXPANSION_MIN_Y = b
                .comment("World Y altitude where plume expansion begins (0 degrees).")
                .defineInRange("expansionMinY", 5000.0, -2048.0, 1_000_000.0);
        EXPANSION_MAX_Y = b
                .comment("World Y altitude where plume expansion reaches full 45 degrees outwards (vacuum).")
                .defineInRange("expansionMaxY", 85000.0, -2048.0, 1_000_000.0);
        OVERRIDE_CPS_THRUSTER_AUDIO = b
                .comment("Override CPS Thruster Audio with plume-matched or manually selected custom engine sounds",
                        "(startup, firing loop, and shutdown when available).")
                .define("overrideCpsThrusterAudio", true);
        DOPPLER_EFFECT = b
                .comment("Shift Rocketify engine sound pitch with relative motion (Doppler): higher while an engine closes in,",
                        "lower while it moves away.")
                .define("dopplerEffect", true);
        DISTANCE_LOW_PASS = b
                .comment("Muffle the treble of Plasma, Methalox, Traditional and Solid engine sounds with distance, so far",
                        "engines sound like a bassy rumble (OpenAL EFX low-pass; turns itself off if unsupported).")
                .define("distanceLowPass", true);
        SOUND_TRAVEL_DELAY = b
                .comment("Delay engine ignition and cutoff sounds by the time sound takes to reach you (343 blocks per",
                        "second), measured once at each ignition and cutoff. You see the flame at once and hear it later.")
                .define("soundTravelDelay", true);
        SPEC = b.build();
    }

    private ClientConfig() {
    }
}
