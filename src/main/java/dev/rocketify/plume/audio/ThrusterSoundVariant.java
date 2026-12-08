package dev.rocketify.plume.audio;

import com.mojang.serialization.Codec;
import dev.rocketify.plume.style.PlumeStyle;
import io.netty.buffer.ByteBuf;
import java.util.Locale;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import org.jetbrains.annotations.Nullable;

/**
 * Custom thruster audio variants grouped by {@link PlumeStyle} category.
 * {@link #AUTO} follows the thruster's active plume style; explicit variants override the audio manually via the
 * "Rocket-tify your Thruster" tool.
 *
 * <p>Enum ordinals are persisted in NBT on thrusters — never reorder existing entries; append new variants at the end.
 */
public enum ThrusterSoundVariant {
    /** Automatically matches the thruster's plume style (falls back to CPS default if that style has no SFX yet). */
    AUTO(null, 0, 0, 0),
    /**
     * Methalox engine variant 1:
     * start = 0.500s (10 ticks, transition at 8 for 2-tick crossfade),
     * shutdown = 1.285s (26 ticks -> 27 lifetime).
     */
    METHALOX_1(PlumeStyle.METHALOX, 10, 8, 27),
    /**
     * RCS cold-gas thruster variant 1:
     * start = 0.500s (10 ticks, transition at 8 for 2-tick crossfade),
     * shutdown = 1.418s (29 ticks -> 30 lifetime).
     */
    RCS_1(PlumeStyle.RCS, 10, 8, 30),
    /**
     * Traditional kerolox engine variant 1:
     * start = 0.500s (10 ticks, transition at 8 for 2-tick crossfade),
     * shutdown = 1.285s (26 ticks -> 27 lifetime).
     */
    TRADITIONAL_1(PlumeStyle.TRADITIONAL, 10, 8, 27),
    /**
     * Plasma engine variant 1:
     * start = 0.500s (10 ticks, transition at 8), shutdown = 1.685s (34 ticks -> 35 lifetime).
     */
    PLASMA_1(PlumeStyle.PLASMA, 10, 8, 35),
    /**
     * Solid rocket motor variant 1:
     * start = 0.500s (10 ticks, transition at 8), shutdown = 1.685s (34 ticks -> 35 lifetime).
     */
    SOLID_1(PlumeStyle.SOLID, 10, 8, 35),
    /**
     * Ion thruster variant 1:
     * start = 0.500s (10 ticks, transition at 8), shutdown = 1.051s (22 ticks -> 23 lifetime).
     */
    ION_1(PlumeStyle.ION, 10, 8, 23),
    /**
     * Cryo/steam vent variant 1:
     * start = 0.500s (10 ticks, transition at 8), shutdown = 1.418s (29 ticks -> 30 lifetime).
     */
    VENT_1(PlumeStyle.VENT, 10, 8, 30);

    private static final ThrusterSoundVariant[] BY_ID = values();

    public static final Codec<ThrusterSoundVariant> CODEC = Codec.STRING.xmap(
            ThrusterSoundVariant::byName,
            v -> v.name().toLowerCase(Locale.ROOT));

    public static final StreamCodec<ByteBuf, ThrusterSoundVariant> STREAM_CODEC =
            ByteBufCodecs.VAR_INT.map(ThrusterSoundVariant::byId, ThrusterSoundVariant::ordinal);

    @Nullable
    private final PlumeStyle category;
    private final int startupLifetimeTicks;
    private final int startupTransitionTicks;
    private final int shutdownLifetimeTicks;

    ThrusterSoundVariant(@Nullable PlumeStyle category,
                         int startupLifetimeTicks,
                         int startupTransitionTicks,
                         int shutdownLifetimeTicks) {
        this.category = category;
        this.startupLifetimeTicks = startupLifetimeTicks;
        this.startupTransitionTicks = startupTransitionTicks;
        this.shutdownLifetimeTicks = shutdownLifetimeTicks;
    }

    public byte id() {
        return (byte) ordinal();
    }

    /** The plume category this sound belongs to, or null for {@link #AUTO}. */
    @Nullable
    public PlumeStyle category() {
        return category;
    }

    /** Startup clip lifetime in ticks (0 = use CPS default). */
    public int startupLifetimeTicks() {
        return startupLifetimeTicks;
    }

    /** Tick at which startup transitions into the firing loop (0 = use CPS default). */
    public int startupTransitionTicks() {
        return startupTransitionTicks;
    }

    /** Shutdown clip lifetime in ticks (0 = use CPS default). */
    public int shutdownLifetimeTicks() {
        return shutdownLifetimeTicks;
    }

    public String langKey() {
        return "rocketify_plume.audio." + name().toLowerCase(Locale.ROOT);
    }

    public static ThrusterSoundVariant byId(int id) {
        return id >= 0 && id < BY_ID.length ? BY_ID[id] : AUTO;
    }

    public static ThrusterSoundVariant byName(String name) {
        for (ThrusterSoundVariant v : BY_ID) {
            if (v.name().equalsIgnoreCase(name)) {
                return v;
            }
        }
        return AUTO;
    }

    /** Moves {@code steps} positions through the picker order, wrapping in both directions. */
    public static ThrusterSoundVariant cycle(ThrusterSoundVariant current, int steps) {
        return BY_ID[Math.floorMod(current.ordinal() + steps, BY_ID.length)];
    }

    /**
     * Default custom audio variant for a plume style when the thruster is set to {@link #AUTO}, or {@code null} when
     * that category does not yet have custom SFX (falls back to CPS audio).
     */
    @Nullable
    public static ThrusterSoundVariant defaultForStyle(PlumeStyle style) {
        if (style == null) {
            return null;
        }
        for (ThrusterSoundVariant v : BY_ID) {
            if (v.category == style) {
                return v;
            }
        }
        return null;
    }
}
