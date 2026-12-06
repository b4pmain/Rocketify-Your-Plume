package dev.rocketify.plume.config;

import net.neoforged.neoforge.common.ModConfigSpec;

/**
 * Server config. NeoForge syncs it to clients at login; later reloads reach clients through
 * {@link SyncedServerValues}. Client code reads these values through that class, never directly.
 */
public final class ServerConfig {
    public static final ModConfigSpec SPEC;

    public static final ModConfigSpec.BooleanValue OVERRIDE_CPS_PLUMES;
    public static final ModConfigSpec.DoubleValue MIN_PLUME_LENGTH;
    public static final ModConfigSpec.DoubleValue SINGLE_ENGINE_MAX_LENGTH;
    public static final ModConfigSpec.DoubleValue MULTIBLOCK_MAX_LENGTH;
    public static final ModConfigSpec.DoubleValue CLUSTER_MAX_LENGTH;

    static {
        ModConfigSpec.Builder b = new ModConfigSpec.Builder();
        OVERRIDE_CPS_PLUMES = b
                .comment("Master switch. Off means stock Create Propulsion plumes.")
                .define("overrideCpsPlumes", true);
        MIN_PLUME_LENGTH = b
                .comment("Plume length in blocks at redstone level 1.")
                .defineInRange("minPlumeLength", 4.0, 1.0, 200.0);
        SINGLE_ENGINE_MAX_LENGTH = b
                .comment("Plume length in blocks at redstone level 15 for one 1x1 engine.")
                .defineInRange("singleEngineMaxLength", 20.0, 1.0, 200.0);
        MULTIBLOCK_MAX_LENGTH = b
                .comment("Plume length in blocks at redstone level 15 for one multiblock engine (2x2 or 3x3) on its own.")
                .defineInRange("multiblockMaxLength", 40.0, 1.0, 200.0);
        CLUSTER_MAX_LENGTH = b
                .comment("Plume length in blocks at redstone level 15 that a merged cluster grows toward, logarithmically,",
                        "reaching it at 33 engine-equivalents (a 2x2 counts as 4, a 3x3 as 9). A value below the engine's",
                        "own maximum is ignored. Clusters of only 1x1 engines grow more slowly (so a 2x2 of singles stays",
                        "shorter than one multiblock engine). No plume is ever longer than 200 blocks.")
                .defineInRange("clusterMaxLength", 200.0, 1.0, 200.0);
        SPEC = b.build();
    }

    private ServerConfig() {
    }
}
