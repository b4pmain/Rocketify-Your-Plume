package dev.rocketify.plume.style;

import com.mojang.serialization.Codec;
import io.netty.buffer.ByteBuf;
import java.util.Locale;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

/** The selectable plume looks. Enum ordinals are persisted in NBT, so new styles are appended at the end. */
public enum PlumeStyle {
    PLASMA, TRADITIONAL, RCS, ION, VENT, NONE, METHALOX, SOLID;

    private static final PlumeStyle[] VALUES = values();
    /** Display and cycling order for the Alt+scroll picker. */
    private static final PlumeStyle[] PICKER_ORDER = {
            PLASMA, METHALOX, TRADITIONAL, SOLID, RCS, ION, VENT, NONE
    };
    private static final int[] PICKER_INDEX = new int[VALUES.length];

    static {
        for (int i = 0; i < PICKER_ORDER.length; i++) {
            PICKER_INDEX[PICKER_ORDER[i].ordinal()] = i;
        }
    }

    /** Persistent form: the lowercase name. An unknown name falls back to {@link #PLASMA} rather than failing. */
    public static final Codec<PlumeStyle> CODEC = Codec.STRING.xmap(PlumeStyle::byName,
            s -> s.name().toLowerCase(Locale.ROOT));

    /** Network form: the ordinal as a var-int. An out-of-range value falls back to {@link #PLASMA}. */
    public static final StreamCodec<ByteBuf, PlumeStyle> STREAM_CODEC = ByteBufCodecs.VAR_INT.map(
            PlumeStyle::byId, PlumeStyle::ordinal);

    /** Styles in Alt+scroll picker order. */
    public static PlumeStyle[] pickerOrder() {
        return PICKER_ORDER.clone();
    }

    /** Position of this style in {@link #pickerOrder()}. */
    public int pickerIndex() {
        return PICKER_INDEX[ordinal()];
    }

    /**
     * Cluster merge priority when different styles combine (lower wins):
     * Plasma (0) > Solid (1) > Methalox (2) > Traditional (3) > Vent (4) > RCS (5) > Ion (6) > None (7).
     */
    public int mergePriority() {
        return switch (this) {
            case PLASMA -> 0;
            case SOLID -> 1;
            case METHALOX -> 2;
            case TRADITIONAL -> 3;
            case VENT -> 4;
            case RCS -> 5;
            case ION -> 6;
            case NONE -> 7;
        };
    }

    public PlumeStyle next() {
        return cycle(this, 1);
    }

    public PlumeStyle prev() {
        return cycle(this, -1);
    }

    /** Moves {@code steps} along the picker order, wrapping in either direction. */
    public static PlumeStyle cycle(PlumeStyle style, int steps) {
        return PICKER_ORDER[Math.floorMod(style.pickerIndex() + steps, PICKER_ORDER.length)];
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
