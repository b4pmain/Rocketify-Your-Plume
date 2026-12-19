package dev.rocketify.plume.client.audio;

import com.mojang.logging.LogUtils;
import dev.rocketify.plume.audio.ThrusterSoundReach;
import dev.rocketify.plume.mixin.client.ChannelAccessor;
import net.neoforged.neoforge.client.event.sound.PlaySoundSourceEvent;
import org.lwjgl.openal.AL10;
import org.lwjgl.openal.AL11;
import org.slf4j.Logger;

/**
 * Starts each Rocketify firing loop at a different point in its clip, so identical loops on neighbouring engines
 * never line up and sum into a hollow, phasey sound.
 *
 * <p>Start points follow the golden-ratio sequence {@code frac(k * 0.618)} over loop starts {@code k}: engines that
 * ignite together get consecutive {@code k} and land far apart in the clip. The clip's own length is read from its
 * OpenAL buffer, so replacing a sound file never needs a number updated. The seek happens on the sound thread
 * straight after {@code alSourcePlay}, in NeoForge's {@link PlaySoundSourceEvent}, before anything is heard. If
 * OpenAL rejects it, offsets switch off for the session and loops start at 0 as before.
 */
public final class LoopStartOffsets {
    /** Implemented by CPS's thruster sound instance (mixin): the start fraction, or negative for no offset. */
    public interface Carrier {
        float rocketify$loopStartFraction();
    }

    private static final Logger LOGGER = LogUtils.getLogger();
    /** Loop starts so far; client thread only. */
    private static long starts;
    private static volatile boolean failed;

    private LoopStartOffsets() {
    }

    /** The next start fraction in [0, 1). Client thread. */
    public static float next() {
        return ThrusterSoundReach.loopStartFraction(starts++);
    }

    /** Sound thread: seeks a just-started Rocketify loop to its assigned point. */
    public static void onPlaySoundSource(PlaySoundSourceEvent event) {
        if (failed || !(event.getSound() instanceof Carrier carrier)) {
            return;
        }
        float fraction = carrier.rocketify$loopStartFraction();
        if (!(fraction > 0f)) {
            return;
        }
        try {
            int source = ((ChannelAccessor) event.getChannel()).rocketify$source();
            int buffer = AL10.alGetSourcei(source, AL10.AL_BUFFER);
            if (buffer != 0) {
                double seconds = ThrusterSoundReach.clipSeconds(
                        AL10.alGetBufferi(buffer, AL10.AL_SIZE),
                        AL10.alGetBufferi(buffer, AL10.AL_BITS),
                        AL10.alGetBufferi(buffer, AL10.AL_CHANNELS),
                        AL10.alGetBufferi(buffer, AL10.AL_FREQUENCY));
                if (seconds > 0) {
                    AL10.alSourcef(source, AL11.AL_SEC_OFFSET, (float) (fraction * seconds));
                }
            }
            AL10.alGetError(); // keep vanilla's own error checks clean
        } catch (Throwable t) {
            failed = true;
            LOGGER.warn("Rocketify loop start offsets disabled: {}", t.toString());
        }
    }
}
