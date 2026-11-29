package dev.rocketify.plume.mixin;

import dev.propulsionteam.propulsionsimulated.content.thruster.AbstractThrusterBlockEntity;
import net.minecraft.core.BlockPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Exposes CPS's protected controllerPos (null on the controller itself). */
@Mixin(value = AbstractThrusterBlockEntity.class, remap = false)
public interface ThrusterControllerAccessor {
    @Accessor("controllerPos")
    BlockPos rocketify$controllerPos();
}
