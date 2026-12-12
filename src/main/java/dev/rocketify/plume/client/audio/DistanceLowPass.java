package dev.rocketify.plume.client.audio;

import com.mojang.logging.LogUtils;
import dev.rocketify.plume.mixin.client.ChannelAccessor;
import dev.rocketify.plume.mixin.client.SoundEngineAccessor;
import dev.rocketify.plume.mixin.client.SoundManagerAccessor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.ChannelAccess;
import org.lwjgl.openal.AL10;
import org.lwjgl.openal.ALC10;
import org.lwjgl.openal.EXTEfx;
import org.slf4j.Logger;

/**
 * Distance low-pass for engine sounds: an OpenAL EFX low-pass direct filter on the sound's source, whose
 * high-frequency gain drops with distance so far engines turn into a bassy rumble.
 *
 * <p>Filter work runs on Minecraft's sound thread, through the channel's own executor, so it never races the sound
 * engine. One shared filter object is enough: OpenAL copies a filter's settings into the source when it is attached.
 * Minecraft deletes a source when its sound ends, so the filter never leaks onto other sounds. If EFX is missing or
 * anything fails, the low-pass turns itself off for the session and sounds play unfiltered.
 */
public final class DistanceLowPass {
    private static final Logger LOGGER = LogUtils.getLogger();

    /** {@code UNKNOWN -> READY} on the first filter, or {@code -> UNSUPPORTED} for the rest of the session. */
    public enum Support { UNKNOWN, READY, UNSUPPORTED }

    private static volatile Support support = Support.UNKNOWN;
    // Sound-thread state: the context the filter belongs to (a sound-engine reload makes a new one).
    private static long context;
    private static int filter;

    private DistanceLowPass() {
    }

    /** Whether the low-pass works on this machine, as far as known yet. */
    public static Support support() {
        return support;
    }

    /**
     * Queues the low-pass at {@code gainHf} for {@code sound}. Returns false when the sound has no channel yet (not
     * started) or the low-pass is unavailable, so the caller retries next tick.
     */
    public static boolean schedule(SoundInstance sound, float gainHf) {
        if (support == Support.UNSUPPORTED) {
            return false;
        }
        var engine = ((SoundManagerAccessor) Minecraft.getInstance().getSoundManager()).rocketify$soundEngine();
        ChannelAccess.ChannelHandle handle = ((SoundEngineAccessor) engine).rocketify$instanceToChannel().get(sound);
        if (handle == null || handle.isStopped()) {
            return false;
        }
        handle.execute(channel -> apply(((ChannelAccessor) channel).rocketify$source(), gainHf));
        return true;
    }

    private static void apply(int source, float gainHf) {
        if (support == Support.UNSUPPORTED) {
            return;
        }
        try {
            long ctx = ALC10.alcGetCurrentContext();
            if (ctx == 0) {
                return;
            }
            if (ctx != context || filter == 0) {
                // New or reloaded sound engine: the old filter died with the old context.
                context = ctx;
                filter = 0;
                if (!ALC10.alcIsExtensionPresent(ALC10.alcGetContextsDevice(ctx), "ALC_EXT_EFX")) {
                    disable("OpenAL device has no EFX support");
                    return;
                }
                int f = EXTEfx.alGenFilters();
                EXTEfx.alFilteri(f, EXTEfx.AL_FILTER_TYPE, EXTEfx.AL_FILTER_LOWPASS);
                if (AL10.alGetError() != AL10.AL_NO_ERROR) {
                    disable("could not create an EFX low-pass filter");
                    return;
                }
                filter = f;
                support = Support.READY;
            }
            EXTEfx.alFilterf(filter, EXTEfx.AL_LOWPASS_GAIN, 1f);
            EXTEfx.alFilterf(filter, EXTEfx.AL_LOWPASS_GAINHF, gainHf);
            AL10.alSourcei(source, EXTEfx.AL_DIRECT_FILTER, filter);
            // Swallow any error from a source that just ended, so vanilla's own error checks don't report it.
            AL10.alGetError();
        } catch (Throwable t) {
            support = Support.UNSUPPORTED;
            LOGGER.warn("Rocketify distance low-pass disabled: {}", t.toString());
        }
    }

    private static void disable(String reason) {
        support = Support.UNSUPPORTED;
        LOGGER.info("Rocketify distance low-pass disabled: {}", reason);
    }
}
