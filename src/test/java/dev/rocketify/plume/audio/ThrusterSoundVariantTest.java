package dev.rocketify.plume.audio;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import com.google.gson.JsonPrimitive;
import com.mojang.serialization.JsonOps;
import dev.rocketify.plume.style.PlumeStyle;
import io.netty.buffer.Unpooled;
import java.util.Locale;
import net.minecraft.network.VarInt;
import org.junit.jupiter.api.Test;

class ThrusterSoundVariantTest {
    @Test
    void configuredCategoriesHaveDefaultVariantsOthersFallBackToCps() {
        assertEquals(ThrusterSoundVariant.METHALOX_1, ThrusterSoundVariant.defaultForStyle(PlumeStyle.METHALOX));
        assertEquals(ThrusterSoundVariant.RCS_1, ThrusterSoundVariant.defaultForStyle(PlumeStyle.RCS));
        assertEquals(ThrusterSoundVariant.TRADITIONAL_1, ThrusterSoundVariant.defaultForStyle(PlumeStyle.TRADITIONAL));
        assertEquals(ThrusterSoundVariant.PLASMA_1, ThrusterSoundVariant.defaultForStyle(PlumeStyle.PLASMA));
        assertEquals(ThrusterSoundVariant.SOLID_1, ThrusterSoundVariant.defaultForStyle(PlumeStyle.SOLID));
        assertEquals(ThrusterSoundVariant.ION_1, ThrusterSoundVariant.defaultForStyle(PlumeStyle.ION));
        assertEquals(ThrusterSoundVariant.VENT_1, ThrusterSoundVariant.defaultForStyle(PlumeStyle.VENT));
        assertEquals(ThrusterSoundVariant.NONE, ThrusterSoundVariant.defaultForStyle(PlumeStyle.NONE));
        assertNull(ThrusterSoundVariant.defaultForStyle(null));
    }

    @Test
    void cycleWrapsBothDirections() {
        assertEquals(ThrusterSoundVariant.PLASMA_1, ThrusterSoundVariant.cycle(ThrusterSoundVariant.AUTO, 1));
        assertEquals(ThrusterSoundVariant.NONE, ThrusterSoundVariant.cycle(ThrusterSoundVariant.AUTO, -1));
        assertEquals(ThrusterSoundVariant.AUTO, ThrusterSoundVariant.cycle(ThrusterSoundVariant.NONE, 1));
        assertEquals(ThrusterSoundVariant.NONE, ThrusterSoundVariant.cycle(ThrusterSoundVariant.VENT_1, 1));
        assertEquals(ThrusterSoundVariant.METHALOX_1, ThrusterSoundVariant.cycle(ThrusterSoundVariant.PLASMA_1, 1));
    }

    @Test
    void pickerOrderMatchesPlumePickerSlotForSlot() {
        ThrusterSoundVariant[] sounds = ThrusterSoundVariant.pickerOrder();
        PlumeStyle[] styles = PlumeStyle.pickerOrder();
        assertEquals(styles.length + 1, sounds.length);
        for (int i = 0; i < styles.length; i++) {
            assertEquals(styles[i], sounds[i].category(), "slot " + i);
        }
        assertEquals(ThrusterSoundVariant.AUTO, sounds[sounds.length - 1]);
        for (int i = 0; i < sounds.length; i++) {
            assertEquals(i, sounds[i].pickerIndex());
        }
    }

    @Test
    void onlyNoneIsSilent() {
        for (ThrusterSoundVariant v : ThrusterSoundVariant.values()) {
            assertEquals(v == ThrusterSoundVariant.NONE, v.silent(), v.name());
        }
    }

    @Test
    void persistedOrdinalsNeverMove() {
        // Saved thrusters and network packets store ordinals; the picker order must not change them.
        String[] expected = {"AUTO", "METHALOX_1", "RCS_1", "TRADITIONAL_1", "PLASMA_1", "SOLID_1", "ION_1", "VENT_1",
                "NONE"};
        for (int i = 0; i < expected.length; i++) {
            assertEquals(expected[i], ThrusterSoundVariant.byId(i).name());
        }
    }

    @Test
    void variantTimingsMatchFullClipLengths() {
        assertEquals(27, ThrusterSoundVariant.METHALOX_1.shutdownLifetimeTicks());
        assertEquals(30, ThrusterSoundVariant.RCS_1.shutdownLifetimeTicks());
        assertEquals(27, ThrusterSoundVariant.TRADITIONAL_1.shutdownLifetimeTicks());
        assertEquals(35, ThrusterSoundVariant.PLASMA_1.shutdownLifetimeTicks());
        assertEquals(35, ThrusterSoundVariant.SOLID_1.shutdownLifetimeTicks());
        assertEquals(23, ThrusterSoundVariant.ION_1.shutdownLifetimeTicks());
        assertEquals(30, ThrusterSoundVariant.VENT_1.shutdownLifetimeTicks());
        assertEquals(0, ThrusterSoundVariant.AUTO.startupLifetimeTicks());
        assertEquals(0, ThrusterSoundVariant.AUTO.shutdownLifetimeTicks());
    }

    @Test
    void codecAndStreamCodecRoundTrip() {
        for (ThrusterSoundVariant v : ThrusterSoundVariant.values()) {
            var json = ThrusterSoundVariant.CODEC.encodeStart(JsonOps.INSTANCE, v).getOrThrow();
            assertEquals(new JsonPrimitive(v.name().toLowerCase(Locale.ROOT)), json);
            assertEquals(v, ThrusterSoundVariant.CODEC.parse(JsonOps.INSTANCE, json).getOrThrow());

            var buf = Unpooled.buffer();
            ThrusterSoundVariant.STREAM_CODEC.encode(buf, v);
            assertEquals(v, ThrusterSoundVariant.STREAM_CODEC.decode(buf));
        }
        var bad = Unpooled.buffer();
        VarInt.write(bad, 99);
        assertEquals(ThrusterSoundVariant.AUTO, ThrusterSoundVariant.STREAM_CODEC.decode(bad));
    }
}
