package dev.rocketify.plume.mixin.client;

import dev.propulsionteam.propulsionsimulated.content.thruster.vector_thruster.VectorThrusterBlockEntity;
import dev.propulsionteam.propulsionsimulated.content.thruster.vector_thruster.VectorThrusterRenderer;
import dev.rocketify.plume.client.render.VectorNozzle;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Makes the nozzle of vertical vector thrusters tilt with their exhaust on every CPS version (see
 * {@link VectorNozzle}). CPS mirrors the nozzle {@code if (facing == Direction.UP)}; this replaces that
 * {@code Direction.UP}, so returning the thruster's own facing mirrors it and any other direction does not.
 * Cosmetic, hence {@code require = 0}: if CPS rewrites the check, its own rendering is used.
 */
@Mixin(value = VectorThrusterRenderer.class, remap = false)
public abstract class VectorThrusterRendererMixin {
    @Redirect(
            method = "renderThruster(Ldev/propulsionteam/propulsionsimulated/content/thruster/vector_thruster/VectorThrusterBlockEntity;FLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;IILnet/minecraft/world/level/block/state/BlockState;Ldev/engine_room/flywheel/lib/model/baked/PartialModel;Ldev/engine_room/flywheel/lib/model/baked/PartialModel;Ldev/engine_room/flywheel/lib/model/baked/PartialModel;Ldev/engine_room/flywheel/lib/model/baked/PartialModel;Ldev/engine_room/flywheel/lib/model/baked/PartialModel;)V",
            at = @At(value = "FIELD", target = "Lnet/minecraft/core/Direction;UP:Lnet/minecraft/core/Direction;",
                    opcode = Opcodes.GETSTATIC),
            require = 0)
    private static Direction rocketify$mirrorNozzleWithExhaust(VectorThrusterBlockEntity be) {
        Direction facing = be.getFacing();
        if (facing.getAxis() != Direction.Axis.Y) {
            return Direction.UP;
        }
        Vec3 exhaust = be.getParticleDebugExhaustDirectionLocal();
        return VectorNozzle.mirrored(be.getClass(), facing, be.getCurrentVectorX(), be.getCurrentVectorY(),
                exhaust.x, exhaust.z) ? facing : facing.getOpposite();
    }
}
