package dev.rocketify.plume.client.render;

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

    /** Indexed by [mode ordinal][0 = streaks, 1 = cloud]. */
    private static final RenderType[][] TYPES = new RenderType[RenderMode.values().length][2];

    static {
        for (RenderMode mode : RenderMode.values()) {
            TYPES[mode.ordinal()][0] = create(mode, STREAKS, "streaks");
            TYPES[mode.ordinal()][1] = create(mode, CLOUD, "cloud");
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

    private static RenderType create(RenderMode mode, ResourceLocation texture, String textureName) {
        VertexFormat format = switch (mode) {
            case BEACON -> DefaultVertexFormat.BLOCK;
            case EYES -> DefaultVertexFormat.NEW_ENTITY;
            case LIGHTNING -> DefaultVertexFormat.POSITION_COLOR;
        };
        ShaderStateShard shader = switch (mode) {
            case BEACON -> RENDERTYPE_BEACON_BEAM_SHADER;
            case EYES -> RENDERTYPE_EYES_SHADER;
            case LIGHTNING -> RENDERTYPE_LIGHTNING_SHADER;
        };
        CompositeState.CompositeStateBuilder state = CompositeState.builder()
                .setShaderState(shader)
                .setTextureState(mode == RenderMode.LIGHTNING ? NO_TEXTURE : new TextureStateShard(texture, false, false))
                .setTransparencyState(LIGHTNING_TRANSPARENCY)
                .setCullState(NO_CULL)
                .setWriteMaskState(COLOR_WRITE)
                .setOutputState(TRANSLUCENT_TARGET);
        if (mode != RenderMode.EYES) {
            state.setLightmapState(NO_LIGHTMAP);
        }
        String name = "rocketify_plume_" + mode.name().toLowerCase(Locale.ROOT) + "_" + textureName;
        return RenderType.create(name, format, VertexFormat.Mode.QUADS, 4096, false, true,
                state.createCompositeState(false));
    }

    private static ResourceLocation texture(String name) {
        return ResourceLocation.fromNamespaceAndPath(RocketifyPlume.MOD_ID, "textures/plume/" + name + ".png");
    }
}
