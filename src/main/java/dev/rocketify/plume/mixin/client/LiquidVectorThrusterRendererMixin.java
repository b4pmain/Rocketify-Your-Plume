package dev.rocketify.plume.mixin.client;

import dev.propulsionteam.propulsionsimulated.content.thruster.vector_thruster.liquid_vector_thruster.LiquidVectorThrusterRenderer;
import dev.rocketify.plume.config.RenderDistance;
import dev.rocketify.plume.config.SyncedServerValues;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.spongepowered.asm.mixin.Mixin;

/**
 * CPS's liquid vector thruster renderer, unlike the other thruster renderers, keeps the vanilla 64-block view
 * distance and section-visibility culling, which cut its plume off. While the override is on, it gets the same
 * values as the others (render off-screen, the configured max render distance).
 *
 * <p>These are added methods, not injections: their erased descriptors ({@code (BlockEntity)Z} and {@code ()I})
 * override {@code BlockEntityRenderer.shouldRenderOffScreen(T)} and {@code getViewDistance()}, which neither
 * this class nor its Create superclasses implement. NeoForge 1.21.1 runs on Mojang names, so no remapping.
 */
@Mixin(value = LiquidVectorThrusterRenderer.class, remap = false)
public abstract class LiquidVectorThrusterRendererMixin {
    private static final int ROCKETIFY$VANILLA_VIEW_DISTANCE = 64;

    public boolean shouldRenderOffScreen(BlockEntity be) {
        return SyncedServerValues.overrideActive();
    }

    public int getViewDistance() {
        return SyncedServerValues.overrideActive() ? RenderDistance.viewDistance() : ROCKETIFY$VANILLA_VIEW_DISTANCE;
    }
}
