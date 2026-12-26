package dev.rocketify.plume.config;

import static org.junit.jupiter.api.Assertions.assertEquals;

import net.neoforged.neoforge.common.ModConfigSpec;
import org.junit.jupiter.api.Test;

class ConfigRangeTest {
    private static Comparable<?> min(ModConfigSpec.ConfigValue<?> value) {
        return value.getSpec().getRange().getMin();
    }

    private static Comparable<?> max(ModConfigSpec.ConfigValue<?> value) {
        return value.getSpec().getRange().getMax();
    }

    @Test
    void renderDistanceRange() {
        assertEquals(16, min(ClientConfig.MAX_RENDER_DISTANCE));
        assertEquals(65536, max(ClientConfig.MAX_RENDER_DISTANCE));
        assertEquals(16384, ClientConfig.MAX_RENDER_DISTANCE.getDefault());
    }

    @Test
    void lodRanges() {
        assertEquals(8, min(ClientConfig.LOD_NEAR));
        assertEquals(4096, max(ClientConfig.LOD_NEAR));
        assertEquals(48, ClientConfig.LOD_NEAR.getDefault());
        assertEquals(16, min(ClientConfig.LOD_FAR));
        assertEquals(16384, max(ClientConfig.LOD_FAR));
        assertEquals(128, ClientConfig.LOD_FAR.getDefault());
    }

    @Test
    void maxRaysPerTickAllowsAtLeastOneCast() {
        assertEquals(5, min(ClientConfig.MAX_RAYS_PER_TICK));
    }

    @Test
    void splashMaxRadiusAllowsZero() {
        assertEquals(0, min(ClientConfig.SPLASH_MAX_RADIUS));
    }

    @Test
    void depthPassDefaultsOn() {
        assertEquals(true, ClientConfig.DEPTH_PASS.getDefault());
    }

    @Test
    void newLengthKeysHaveRanges() {
        assertEquals(1.0, min(ServerConfig.SINGLE_ENGINE_MAX_LENGTH));
        assertEquals(200.0, max(ServerConfig.SINGLE_ENGINE_MAX_LENGTH));
        assertEquals(20.0, ServerConfig.SINGLE_ENGINE_MAX_LENGTH.getDefault());
        assertEquals(1.0, min(ServerConfig.MULTIBLOCK_MAX_LENGTH));
        assertEquals(200.0, max(ServerConfig.MULTIBLOCK_MAX_LENGTH));
        assertEquals(40.0, ServerConfig.MULTIBLOCK_MAX_LENGTH.getDefault());
        assertEquals(1.0, min(ServerConfig.CLUSTER_MAX_LENGTH));
        assertEquals(200.0, max(ServerConfig.CLUSTER_MAX_LENGTH));
        assertEquals(200.0, ServerConfig.CLUSTER_MAX_LENGTH.getDefault());
    }

    @Test
    void fadeTicksRange() {
        assertEquals(0, min(ClientConfig.FADE_TICKS));
        assertEquals(40, max(ClientConfig.FADE_TICKS));
        assertEquals(10, ClientConfig.FADE_TICKS.getDefault());
    }

    @Test
    void bendConfig() {
        assertEquals(true, ClientConfig.PLUME_BEND.getDefault());
        assertEquals(60.0, ClientConfig.BEND_MAX_ANGLE_DEG.getDefault());
        assertEquals(0.0, min(ClientConfig.BEND_MAX_ANGLE_DEG));
        assertEquals(85.0, max(ClientConfig.BEND_MAX_ANGLE_DEG));
    }

    @Test
    void expansionAndSyncedDefaults() {
        assertEquals(true, ClientConfig.PLUME_EXPANSION.getDefault());
        assertEquals(5000.0, ClientConfig.EXPANSION_MIN_Y.getDefault());
        assertEquals(85000.0, ClientConfig.EXPANSION_MAX_Y.getDefault());
        assertEquals(1.4, ClientConfig.CLUSTER_RADIUS.getDefault());
        assertEquals(10, ClientConfig.COLLISION_RAYS_PER_SECOND.getDefault());
        assertEquals(24, ClientConfig.SPLASH_MAX_RADIUS.getDefault());
        assertEquals(true, ClientConfig.OVERRIDE_CPS_THRUSTER_AUDIO.getDefault());
    }
}
