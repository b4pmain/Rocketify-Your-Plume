package dev.rocketify.plume.client.render;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import dev.rocketify.plume.RocketifyPlume;
import dev.rocketify.plume.config.ClientConfig.RenderMode;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;

import java.util.Locale;

/**
 * Plume render types. Every type uses a <b>vanilla</b> core shader shard, so Iris redirects it to the
 * matching shaderpack program (beacon beam, spider eyes or lightning). Never a custom ShaderInstance.
 *
 * <p>Extends {@link RenderType} only to reach the protected state shards; never instantiated.
 */
public final class PlumeRenderTypes extends RenderType {
    public static final ResourceLocation STREAKS = texture("streaks");
    public static final ResourceLocation CLOUD = texture("cloud");
    /** Opaque white, so a shaderpack program that discards low alpha still writes the depth hull. */
    public static final ResourceLocation DEPTH = texture("depth");

    /** Indexed by [mode ordinal][0 = streaks, 1 = cloud]. */
    private static final RenderType[][] TYPES = new RenderType[RenderMode.values().length][2];
    /** Depth-only hull types, indexed by mode ordinal. */
    private static final RenderType[] DEPTH_TYPES = new RenderType[RenderMode.values().length];

    static {
        for (RenderMode mode : RenderMode.values()) {
            TYPES[mode.ordinal()][0] = create(mode, STREAKS, "streaks");
            TYPES[mode.ordinal()][1] = create(mode, CLOUD, "cloud");
            DEPTH_TYPES[mode.ordinal()] = createDepth(mode);
        }
    }

    @SuppressWarnings("DataFlowIssue")
    private PlumeRenderTypes() {
        super(null, null, null, 0, false, false, null, null);
        throw new UnsupportedOperationException();
    }

    /** The cached render type for this mode, textured with the cloud or the streak texture. */
    public static RenderType get(RenderMode mode, boolean cloud) {
        return TYPES[mode.ordinal()][cloud ? 1 : 0];
    }

    /**
     * The depth-only type for this mode's plume hull: the mode's shader and vertex format, so Iris redirects it to
     * the same shaderpack program, with colour writes masked off and no blending. The caller turns the depth
     * mask on (see {@link #createDepth}).
     */
    public static RenderType depth(RenderMode mode) {
        return DEPTH_TYPES[mode.ordinal()];
    }

    /**
     * Subtle hardware depth-buffer bias (-2 slope, -8 ULP) toward the camera so plumes win 24-bit Z-buffer
     * quantization ties against the rocket's sublevel hull behind them when SSRD extends the far plane to 200,000.
     * Close up, 8 ULP is sub-millimetre so foreground terrain and hulls still occlude the plume normally.
     */
    private static final LayeringStateShard PLUME_DEPTH_BIAS = new LayeringStateShard(
            "rocketify_plume_depth_bias",
            () -> {
                RenderSystem.polygonOffset(-2.0f, -8.0f);
                RenderSystem.enablePolygonOffset();
            },
            () -> {
                RenderSystem.polygonOffset(0.0f, 0.0f);
                RenderSystem.disablePolygonOffset();
            });

    private static RenderType create(RenderMode mode, ResourceLocation texture, String textureName) {
        CompositeState.CompositeStateBuilder state = CompositeState.builder()
                .setShaderState(shader(mode))
                .setTextureState(mode == RenderMode.LIGHTNING ? NO_TEXTURE : new TextureStateShard(texture, false, false))
                .setTransparencyState(LIGHTNING_TRANSPARENCY)
                .setCullState(NO_CULL)
                .setWriteMaskState(COLOR_WRITE)
                .setLayeringState(PLUME_DEPTH_BIAS)
                .setOutputState(TRANSLUCENT_TARGET);
        if (mode != RenderMode.EYES) {
            state.setLightmapState(NO_LIGHTMAP);
        }
        String name = "rocketify_plume_" + mode.name().toLowerCase(Locale.ROOT) + "_" + textureName;
        return RenderType.create(name, format(mode), VertexFormat.Mode.QUADS, 4096, false, true,
                state.createCompositeState(false));
    }

    /**
     * DEPTH_WRITE only masks colour; it does not turn depth writes on, so the caller must enable the depth mask
     * when the stage it draws in has it off (AFTER_WEATHER does).
     */
    private static RenderType createDepth(RenderMode mode) {
        CompositeState.CompositeStateBuilder state = CompositeState.builder()
                .setShaderState(shader(mode))
                .setTextureState(mode == RenderMode.LIGHTNING ? NO_TEXTURE : new TextureStateShard(DEPTH, false, false))
                .setTransparencyState(NO_TRANSPARENCY)
                .setCullState(NO_CULL)
                .setWriteMaskState(DEPTH_WRITE)
                .setOutputState(TRANSLUCENT_TARGET);
        if (mode != RenderMode.EYES) {
            state.setLightmapState(NO_LIGHTMAP);
        }
        String name = "rocketify_plume_" + mode.name().toLowerCase(Locale.ROOT) + "_depth";
        return RenderType.create(name, format(mode), VertexFormat.Mode.QUADS, 4096, false, false,
                state.createCompositeState(false));
    }

    private static VertexFormat format(RenderMode mode) {
        return switch (mode) {
            case BEACON -> DefaultVertexFormat.BLOCK;
            case EYES -> DefaultVertexFormat.NEW_ENTITY;
            case LIGHTNING -> DefaultVertexFormat.POSITION_COLOR;
        };
    }

    private static ShaderStateShard shader(RenderMode mode) {
        return switch (mode) {
            case BEACON -> RENDERTYPE_BEACON_BEAM_SHADER;
            case EYES -> RENDERTYPE_EYES_SHADER;
            case LIGHTNING -> RENDERTYPE_LIGHTNING_SHADER;
        };
    }

    private static ResourceLocation texture(String name) {
        return ResourceLocation.fromNamespaceAndPath(RocketifyPlume.MOD_ID, "textures/plume/" + name + ".png");
    }
}
