package dev.rocketify.plume.mixin;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import dev.propulsionteam.propulsionsimulated.content.thruster.AbstractThrusterBlockEntity;
import dev.propulsionteam.propulsionsimulated.content.thruster.thruster.ThrusterBlockEntity;
import dev.rocketify.plume.newton.plume.PlumeForceApplier;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.joml.Vector3d;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Group;

/**
 * Integrated NewtonThree hook on {@code SimulatedThrustAdapter.applyImpulseAtPoint} during {@code sable$physicsTick}.
 * Supports both CPS 1.1.5 (3-arg) and CPS 1.1.6+ (4-arg) overloads.
 */
@Mixin(value = {AbstractThrusterBlockEntity.class, ThrusterBlockEntity.class}, remap = false)
public abstract class SimulatedThrustAdapterMixin {
    /** CPS 1.1.5. */
    @Group(name = "rocketify_newton_thrust", min = 1)
    @WrapWithCondition(
            method = "sable$physicsTick",
            require = 0,
            at = @At(value = "INVOKE",
                    target = "Ldev/propulsionteam/propulsionsimulated/content/thruster/SimulatedThrustAdapter;applyImpulseAtPoint(Ldev/ryanhcode/sable/sublevel/ServerSubLevel;Lorg/joml/Vector3d;Lorg/joml/Vector3d;)V"))
    private boolean rocketify$applyNewtonPlume(ServerSubLevel subLevel, Vector3d pointLocal, Vector3d impulseLocal) {
        PlumeForceApplier.apply(subLevel, impulseLocal, (BlockEntity) (Object) this);
        return true;
    }

    /** CPS 1.1.6+. */
    @Group(name = "rocketify_newton_thrust", min = 1)
    @WrapWithCondition(
            method = "sable$physicsTick",
            require = 0,
            at = @At(value = "INVOKE",
                    target = "Ldev/propulsionteam/propulsionsimulated/content/thruster/SimulatedThrustAdapter;applyImpulseAtPoint(Ldev/ryanhcode/sable/sublevel/ServerSubLevel;Lorg/joml/Vector3d;Lorg/joml/Vector3d;Lnet/minecraft/world/level/block/entity/BlockEntity;)V"))
    private boolean rocketify$applyNewtonPlumeWithThruster(ServerSubLevel subLevel, Vector3d pointLocal,
                                                           Vector3d impulseLocal, BlockEntity thruster) {
        PlumeForceApplier.apply(subLevel, impulseLocal, thruster);
        return true;
    }
}
