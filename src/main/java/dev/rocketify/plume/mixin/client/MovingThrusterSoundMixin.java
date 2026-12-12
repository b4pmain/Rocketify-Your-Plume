package dev.rocketify.plume.mixin.client;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.propulsionteam.propulsionsimulated.content.thruster.AbstractThrusterBlockEntity;
import dev.rocketify.plume.RocketifyPlume;
import dev.rocketify.plume.audio.ThrusterSoundReach;
import dev.rocketify.plume.audio.ThrusterSoundTraits;
import dev.rocketify.plume.client.audio.DistanceLowPass;
import dev.rocketify.plume.client.audio.LoopStartOffsets;
import dev.rocketify.plume.client.audio.ThrusterDoppler;
import dev.rocketify.plume.config.ClientConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Extends CPS's per-tick thruster sound volume/pitch update for Rocketify engine sounds only (CPS's own sounds are
 * untouched):
 * <ul>
 *   <li>audible range x144 (14.4 km) for Plasma/Methalox/Traditional/Solid and x12 (1.2 km) for RCS/Vent (Ion unchanged),</li>
 *   <li>a soft smoothstep falloff over that range instead of CPS's linear one, and</li>
 *   <li>a Doppler pitch shift from the rate the listener distance changes,</li>
 *   <li>a golden-ratio start point for each firing loop ({@link LoopStartOffsets}), so engines don't phase, and</li>
 *   <li>a distance low-pass on main engines (not Ion, RCS or Vent) so far engines sound bassy.</li>
 * </ul>
 */
@Mixin(targets = "dev.createpropulsionsimulated.client.sound.ThrusterLoopSoundController$MovingThrusterSound",
        remap = false)
public abstract class MovingThrusterSoundMixin extends AbstractTickableSoundInstance
        implements LoopStartOffsets.Carrier {
    @Shadow
    @Final
    private AbstractThrusterBlockEntity blockEntity;

    /** Resolved on first use from the sound event id; null until then. */
    @Unique
    private ThrusterSoundTraits rocketify$traits;
    /** High-frequency gain last sent to the channel; meaningful only once {@link #rocketify$filterSent} is true. */
    @Unique
    private float rocketify$sentGainHf;
    @Unique
    private boolean rocketify$filterSent;
    /** Where this loop starts in its clip (0..1), or negative for no offset; set on the client thread before play. */
    @Unique
    private float rocketify$loopFraction = -1f;
    @Unique
    private boolean rocketify$loopFractionSet;

    protected MovingThrusterSoundMixin(SoundEvent event, SoundSource source, RandomSource random) {
        super(event, source, random);
    }

    @Unique
    private ThrusterSoundTraits rocketify$traits() {
        if (rocketify$traits == null) {
            ResourceLocation id = this.location;
            rocketify$traits = id == null ? ThrusterSoundTraits.NOT_OURS
                    : ThrusterSoundTraits.of(RocketifyPlume.MOD_ID, id.getNamespace(), id.getPath());
        }
        return rocketify$traits;
    }

    @Override
    public float rocketify$loopStartFraction() {
        return rocketify$loopFraction;
    }

    @ModifyConstant(method = "updateFromBlockEntity", constant = @Constant(floatValue = 100.0F))
    private float rocketify$extendRange(float original) {
        return original * rocketify$traits().reach();
    }

    @WrapOperation(method = "updateFromBlockEntity",
            at = @At(value = "INVOKE", target = "Ljava/lang/Math;max(DD)D"))
    private double rocketify$softFalloff(double a, double b, Operation<Double> original) {
        // CPS computes max(0, 1 - distance / range); recover distance / range and apply the soft curve instead.
        if (rocketify$traits().extendsRange()) {
            return ThrusterSoundReach.softFalloff(1.0 - b);
        }
        return original.call(a, b);
    }

    @Inject(method = "updateFromBlockEntity", at = @At("TAIL"))
    private void rocketify$pitchAndFilter(CallbackInfo ci) {
        ThrusterSoundTraits traits = rocketify$traits();
        if (!rocketify$loopFractionSet) {
            // First call runs inside CPS's constructor, before the sound is played: pick this loop's start point.
            rocketify$loopFractionSet = true;
            rocketify$loopFraction = this.looping && traits.ours() ? LoopStartOffsets.next() : -1f;
        }
        if (!traits.ours()) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) {
            return;
        }
        double distance = Math.sqrt(mc.player.distanceToSqr(this.x, this.y, this.z));
        if (ClientConfig.DOPPLER_EFFECT.get()) {
            this.pitch = ThrusterDoppler.pitch(blockEntity, distance, mc.level.getGameTime());
        }

        // Wanted gain: the distance curve when the low-pass applies, otherwise fully open (also undoes a filter left
        // on when the setting is switched off mid-sound). Only changes worth hearing are sent to the sound thread.
        boolean filtering = traits.lowPass() && ClientConfig.DISTANCE_LOW_PASS.get();
        if (!filtering && !rocketify$filterSent) {
            return;
        }
        float gain = filtering ? ThrusterSoundReach.highFrequencyGain(distance) : 1f;
        boolean changed = !rocketify$filterSent || Math.abs(gain - rocketify$sentGainHf) > 0.01f;
        if (changed && (filtering || rocketify$sentGainHf != 1f) && DistanceLowPass.schedule(this, gain)) {
            rocketify$sentGainHf = gain;
            rocketify$filterSent = true;
        }
    }
}
