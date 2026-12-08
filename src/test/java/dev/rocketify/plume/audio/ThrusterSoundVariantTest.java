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
        assertNull(ThrusterSoundVariant.defaultForStyle(PlumeStyle.PLASMA));
        assertNull(ThrusterSoundVariant.defaultForStyle(PlumeStyle.SOLID));
        assertNull(ThrusterSoundVariant.defaultForStyle(PlumeStyle.ION));
        assertNull(ThrusterSoundVariant.defaultForStyle(PlumeStyle.VENT));
        assertNull(ThrusterSoundVariant.defaultForStyle(PlumeStyle.NONE));
    }

    @Test
    void cycleWrapsBothDirections() {
        assertEquals(ThrusterSoundVariant.METHALOX_1, ThrusterSoundVariant.cycle(ThrusterSoundVariant.AUTO, 1));
        assertEquals(ThrusterSoundVariant.RCS_1, ThrusterSoundVariant.cycle(ThrusterSoundVariant.METHALOX_1, 1));
        assertEquals(ThrusterSoundVariant.TRADITIONAL_1, ThrusterSoundVariant.cycle(ThrusterSoundVariant.RCS_1, 1));
        assertEquals(ThrusterSoundVariant.AUTO, ThrusterSoundVariant.cycle(ThrusterSoundVariant.TRADITIONAL_1, 1));
        assertEquals(ThrusterSoundVariant.TRADITIONAL_1, ThrusterSoundVariant.cycle(ThrusterSoundVariant.AUTO, -1));
    }

    @Test
    void variantTimingsMatchFullClipLengths() {
        assertEquals(10, ThrusterSoundVariant.METHALOX_1.startupLifetimeTicks());
        assertEquals(8, ThrusterSoundVariant.METHALOX_1.startupTransitionTicks());
        assertEquals(27, ThrusterSoundVariant.METHALOX_1.shutdownLifetimeTicks());
        assertEquals(10, ThrusterSoundVariant.RCS_1.startupLifetimeTicks());
        assertEquals(8, ThrusterSoundVariant.RCS_1.startupTransitionTicks());
        assertEquals(30, ThrusterSoundVariant.RCS_1.shutdownLifetimeTicks());
        assertEquals(10, ThrusterSoundVariant.TRADITIONAL_1.startupLifetimeTicks());
        assertEquals(8, ThrusterSoundVariant.TRADITIONAL_1.startupTransitionTicks());
        assertEquals(27, ThrusterSoundVariant.TRADITIONAL_1.shutdownLifetimeTicks());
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
