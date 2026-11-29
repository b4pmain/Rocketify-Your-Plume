package dev.rocketify.plume.config;

import net.neoforged.neoforge.common.ModConfigSpec;

/** Server config, synced to clients. */
public final class ServerConfig {
    public static final ModConfigSpec SPEC;

    public static final ModConfigSpec.BooleanValue OVERRIDE_CPS_PLUMES;
    public static final ModConfigSpec.DoubleValue MIN_PLUME_LENGTH;
    public static final ModConfigSpec.DoubleValue MAX_PLUME_LENGTH;
    public static final ModConfigSpec.DoubleValue CLUSTER_LENGTH_GAIN;

    static {
        ModConfigSpec.Builder b = new ModConfigSpec.Builder();
        OVERRIDE_CPS_PLUMES = b
                .comment("Master switch. Off means stock Create Propulsion plumes.")
                .define("overrideCpsPlumes", true);
        MIN_PLUME_LENGTH = b
                .comment("Plume length in blocks at redstone level 1.")
                .defineInRange("minPlumeLength", 4.0, 1.0, 200.0);
        MAX_PLUME_LENGTH = b
                .comment("Plume length in blocks at redstone level 15. If min > max, they are swapped when read.")
                .defineInRange("maxPlumeLength", 20.0, 1.0, 200.0);
        CLUSTER_LENGTH_GAIN = b
                .comment("Extra plume length per additional thruster merged into a cluster (0.15 = +15%).")
                .defineInRange("clusterLengthGain", 0.15, 0.0, 2.0);
        SPEC = b.build();
    }

    private ServerConfig() {
    }
}
