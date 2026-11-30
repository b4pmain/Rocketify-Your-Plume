package dev.rocketify.plume.style;

import com.mojang.serialization.Codec;
import io.netty.buffer.ByteBuf;
import java.util.Locale;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

/** The selectable plume looks, in cycle order. */
public enum PlumeStyle {
    PLASMA, TRADITIONAL, RCS, ION, VENT, NONE;

    private static final PlumeStyle[] VALUES = values();

    /** Persistent form: the lowercase name. An unknown name falls back to {@link #PLASMA} rather than failing. */
    public static final Codec<PlumeStyle> CODEC = Codec.STRING.xmap(PlumeStyle::byName,
            s -> s.name().toLowerCase(Locale.ROOT));

    /** Network form: the ordinal as a var-int. An out-of-range value falls back to {@link #PLASMA}. */
    public static final StreamCodec<ByteBuf, PlumeStyle> STREAM_CODEC = ByteBufCodecs.VAR_INT.map(
            PlumeStyle::byId, PlumeStyle::ordinal);

    public PlumeStyle next() {
        return VALUES[(ordinal() + 1) % VALUES.length];
    }

    public PlumeStyle prev() {
        return VALUES[(ordinal() + VALUES.length - 1) % VALUES.length];
    }

    /** Moves {@code steps} along the cycle, wrapping in either direction. */
    public static PlumeStyle cycle(PlumeStyle style, int steps) {
        return VALUES[Math.floorMod(style.ordinal() + steps, VALUES.length)];
    }

    public byte id() {
        return (byte) ordinal();
    }

    /** Out-of-range ids fall back to {@link #PLASMA}. */
    public static PlumeStyle byId(int id) {
        return id >= 0 && id < VALUES.length ? VALUES[id] : PLASMA;
    }

    private static PlumeStyle byName(String name) {
        for (PlumeStyle s : VALUES) {
            if (s.name().equalsIgnoreCase(name)) {
                return s;
            }
        }
        return PLASMA;
    }

    public String langKey() {
        return "rocketify_plume.style." + name().toLowerCase(Locale.ROOT);
    }
}
