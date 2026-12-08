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
    AUTO(null),
    /** Methalox engine test variant 1 (startup + firing loop + shutdown). */
    METHALOX_1(PlumeStyle.METHALOX);

    private static final ThrusterSoundVariant[] BY_ID = values();

    public static final Codec<ThrusterSoundVariant> CODEC = Codec.STRING.xmap(
            ThrusterSoundVariant::byName,
            v -> v.name().toLowerCase(Locale.ROOT));

    public static final StreamCodec<ByteBuf, ThrusterSoundVariant> STREAM_CODEC =
            ByteBufCodecs.VAR_INT.map(ThrusterSoundVariant::byId, ThrusterSoundVariant::ordinal);

    @Nullable
    private final PlumeStyle category;

    ThrusterSoundVariant(@Nullable PlumeStyle category) {
        this.category = category;
    }

    public byte id() {
        return (byte) ordinal();
    }

    /** The plume category this sound belongs to, or null for {@link #AUTO}. */
    @Nullable
    public PlumeStyle category() {
        return category;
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
