package dev.rocketify.plume.mixin;

import dev.propulsionteam.propulsionsimulated.content.thruster.AbstractThrusterBlockEntity;
import dev.rocketify.plume.RocketifyPlume;
import dev.rocketify.plume.audio.SoundTravelDelay;
import dev.rocketify.plume.audio.ThrusterSoundVariant;
import dev.rocketify.plume.config.ServerConfig;
import dev.rocketify.plume.newton.plume.PlumeCache;
import dev.rocketify.plume.newton.plume.PlumeCacheHolder;
import dev.rocketify.plume.newton.plume.PlumeSampler;
import dev.rocketify.plume.style.PlumeStyle;
import dev.rocketify.plume.style.RocketifyStyleHolder;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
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
 * Stores the chosen plume style and audio variant on every CPS thruster and persists them in saves and client sync;
 * suppresses CPS particles behind the override; forwards client ticks to {@link RocketifyPlume#clientThrusterTick}
 * and server ticks to the integrated NewtonThree {@link PlumeSampler}.
 */
@Mixin(value = AbstractThrusterBlockEntity.class, remap = false)
public abstract class AbstractThrusterBlockEntityMixin implements RocketifyStyleHolder, PlumeCacheHolder,
        SoundTravelDelay.Holder {
    @Unique
    private static final String ROCKETIFY$KEY = "RocketifyStyle";
    @Unique
    private static final String ROCKETIFY$AUDIO_KEY = "RocketifyAudio";

    /** -1 means unset. */
    @Unique
    private byte rocketify$style = -1;
    /** -1 means unset (AUTO — follows plume style). */
    @Unique
    private byte rocketify$audio = -1;

    @Unique
    private final PlumeCache<ServerSubLevel> rocketify$newtonCache = new PlumeCache<>();

    @Override
    @Nullable
    public PlumeStyle rocketify$explicitStyle() {
        return rocketify$style < 0 ? null : PlumeStyle.byId(rocketify$style);
    }

    @Override
    public void rocketify$setStyle(PlumeStyle style) {
        rocketify$style = style.id();
    }

    @Override
    @Nullable
    public ThrusterSoundVariant rocketify$explicitAudio() {
        return rocketify$audio < 0 ? null : ThrusterSoundVariant.byId(rocketify$audio);
    }

    @Override
    public void rocketify$setAudio(@Nullable ThrusterSoundVariant variant) {
        rocketify$audio = variant == null ? -1 : variant.id();
    }

    @Override
    public PlumeCache<ServerSubLevel> rocketify$newtonCache() {
        return rocketify$newtonCache;
    }

    /** Client-only in practice: created on the first sound tick, never on the server. */
    @Unique
    private SoundTravelDelay rocketify$soundDelay;

    @Override
    public SoundTravelDelay rocketify$soundDelay() {
        if (rocketify$soundDelay == null) {
            rocketify$soundDelay = new SoundTravelDelay();
        }
        return rocketify$soundDelay;
    }

    @Override
    @Nullable
    public SoundTravelDelay rocketify$existingSoundDelay() {
        return rocketify$soundDelay;
    }

    @Inject(method = "write", at = @At("TAIL"))
    private void rocketify$writeStyle(CompoundTag compound, HolderLookup.Provider registries, boolean clientPacket,
                                      CallbackInfo ci) {
        if (rocketify$style >= 0) {
            compound.putByte(ROCKETIFY$KEY, rocketify$style);
        }
        if (rocketify$audio >= 0) {
            compound.putByte(ROCKETIFY$AUDIO_KEY, rocketify$audio);
        }
    }

    @Inject(method = "read", at = @At("TAIL"))
    private void rocketify$readStyle(CompoundTag compound, HolderLookup.Provider registries, boolean clientPacket,
                                     CallbackInfo ci) {
        rocketify$style = compound.contains(ROCKETIFY$KEY) ? compound.getByte(ROCKETIFY$KEY) : -1;
        rocketify$audio = compound.contains(ROCKETIFY$AUDIO_KEY) ? compound.getByte(ROCKETIFY$AUDIO_KEY) : -1;
    }

    /**
     * Hands client-side ticks to the client plume tracker and server-side ticks to integrated NewtonThree sampling.
     * RETURN rather than TAIL: on the client, CPS {@code tick()} returns early right after its sound hook.
     */
    @Inject(method = "tick", at = @At("RETURN"))
    private void rocketify$tick(CallbackInfo ci) {
        AbstractThrusterBlockEntity self = (AbstractThrusterBlockEntity) (Object) this;
        Level level = self.getLevel();
        if (level == null || self.isRemoved()) {
            return;
        }
        if (level.isClientSide()) {
            RocketifyPlume.clientThrusterTick.accept(self);
        } else {
            PlumeSampler.sample(self, rocketify$newtonCache);
        }
    }

    @Inject(method = "emitResolvedParticles", at = @At("HEAD"), cancellable = true)
    private void rocketify$suppressParticles(Level level, BlockPos pos, BlockState state, CallbackInfo ci) {
        if (ServerConfig.OVERRIDE_CPS_PLUMES.get()) {
            ci.cancel();
        }
    }
}
