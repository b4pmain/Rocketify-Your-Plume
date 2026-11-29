package dev.rocketify.plume.mixin;

import dev.propulsionteam.propulsionsimulated.content.thruster.AbstractThrusterBlockEntity;
import dev.rocketify.plume.RocketifyPlume;
import dev.rocketify.plume.style.PlumeStyle;
import dev.rocketify.plume.style.RocketifyStyleHolder;
import dev.rocketify.plume.config.ServerConfig;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Stores the chosen plume style on every CPS thruster and persists it in saves and client sync; suppresses CPS
 * particles behind the override; forwards client ticks to {@link RocketifyPlume#clientThrusterTick}.
 */
@Mixin(value = AbstractThrusterBlockEntity.class, remap = false)
public abstract class AbstractThrusterBlockEntityMixin implements RocketifyStyleHolder {
    @Unique
    private static final String ROCKETIFY$KEY = "RocketifyStyle";

    /** -1 means unset. */
    @Unique
    private byte rocketify$style = -1;

    @Override
    @Nullable
    public PlumeStyle rocketify$explicitStyle() {
        return rocketify$style < 0 ? null : PlumeStyle.byId(rocketify$style);
    }

    @Override
    public void rocketify$setStyle(PlumeStyle style) {
        rocketify$style = style.id();
    }

    @Inject(method = "write", at = @At("TAIL"))
    private void rocketify$writeStyle(CompoundTag compound, HolderLookup.Provider registries, boolean clientPacket,
                                      CallbackInfo ci) {
        if (rocketify$style >= 0) {
            compound.putByte(ROCKETIFY$KEY, rocketify$style);
        }
    }

    @Inject(method = "read", at = @At("TAIL"))
    private void rocketify$readStyle(CompoundTag compound, HolderLookup.Provider registries, boolean clientPacket,
                                     CallbackInfo ci) {
        rocketify$style = compound.contains(ROCKETIFY$KEY) ? compound.getByte(ROCKETIFY$KEY) : -1;
    }

    /**
     * Hands every client-side thruster tick to the client plume tracker. RETURN rather than TAIL: on the client,
     * CPS {@code tick()} returns early right after its sound hook, so its final return is server-only.
     */
    @Inject(method = "tick", at = @At("RETURN"))
    private void rocketify$clientTick(CallbackInfo ci) {
        AbstractThrusterBlockEntity self = (AbstractThrusterBlockEntity) (Object) this;
        Level level = self.getLevel();
        if (level != null && level.isClientSide() && !self.isRemoved()) {
            RocketifyPlume.clientThrusterTick.accept(self);
        }
    }

    @Inject(method = "emitResolvedParticles", at = @At("HEAD"), cancellable = true)
    private void rocketify$suppressParticles(Level level, BlockPos pos, BlockState state, CallbackInfo ci) {
        if (ServerConfig.OVERRIDE_CPS_PLUMES.get()) {
            ci.cancel();
        }
    }
}
