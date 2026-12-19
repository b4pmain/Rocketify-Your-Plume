package dev.rocketify.plume.audio;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.rocketify.plume.style.PlumeStyle;
import org.junit.jupiter.api.Test;

class ThrusterSoundTraitsTest {
    private static final String MOD = "rocketify_plume";

    @Test
    void cpsAndForeignSoundsAreLeftAlone() {
        assertSame(ThrusterSoundTraits.NOT_OURS, ThrusterSoundTraits.of(MOD, "create_propulsion", "thruster.loop"));
        assertSame(ThrusterSoundTraits.NOT_OURS, ThrusterSoundTraits.of(MOD, "minecraft", "thruster.methalox.fire"));
        assertSame(ThrusterSoundTraits.NOT_OURS, ThrusterSoundTraits.of(MOD, MOD, "ui.click"));
        assertFalse(ThrusterSoundTraits.NOT_OURS.ours());
        assertFalse(ThrusterSoundTraits.NOT_OURS.extendsRange());
        assertEquals(1f, ThrusterSoundTraits.NOT_OURS.reach());
    }

    @Test
    void mainEngineSoundsGetRangeAndLowPass() {
        ThrusterSoundTraits t = ThrusterSoundTraits.of(MOD, MOD, "thruster.solid.fire");
        assertEquals(PlumeStyle.SOLID, t.style());
        assertTrue(t.ours() && t.extendsRange() && t.lowPass());
        assertEquals(144f, t.reach());
    }

    @Test
    void ventAndRcsExtendWithoutLowPassIonOnlyPitch() {
        ThrusterSoundTraits vent = ThrusterSoundTraits.of(MOD, MOD, "thruster.vent.start");
        assertTrue(vent.extendsRange() && !vent.lowPass());
        ThrusterSoundTraits ion = ThrusterSoundTraits.of(MOD, MOD, "thruster.ion.fire");
        assertTrue(ion.ours());
        assertFalse(ion.extendsRange() || ion.lowPass());
    }
}
