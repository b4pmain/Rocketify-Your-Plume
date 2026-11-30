package dev.rocketify.plume.api;

import static org.junit.jupiter.api.Assertions.assertEquals;

import dev.rocketify.plume.style.PlumeStyle;
import org.junit.jupiter.api.Test;

class ApiMathTest {
    @Test void plasmaFullPowerIsSingleMax() { assertEquals(20, RocketifyPlumeApi.length(1f, PlumeStyle.PLASMA, 1, 4, 20, 40), 1e-9); }
    @Test void multiblockUsesMultiMax()     { assertEquals(40, RocketifyPlumeApi.length(1f, PlumeStyle.PLASMA, 3, 4, 20, 40), 1e-9); }
    @Test void rcsHalvesLength()            { assertEquals(10, RocketifyPlumeApi.length(1f, PlumeStyle.RCS, 1, 4, 20, 40), 1e-9); }
    @Test void plasmaRadius()         { assertEquals(0.4 * 1.4, RocketifyPlumeApi.maxRadius(PlumeStyle.PLASMA, 1), 1e-6); }
    @Test void plasmaRadiusWidth2()   { assertEquals(1.12, RocketifyPlumeApi.maxRadius(PlumeStyle.PLASMA, 2), 1e-6); }
    @Test void ionRadius()            { assertEquals(0.48, RocketifyPlumeApi.maxRadius(PlumeStyle.ION, 1), 1e-6); }
    @Test void noneHasNoPlume() {
        assertEquals(0, RocketifyPlumeApi.length(1f, PlumeStyle.NONE, 1, 4, 20, 40), 1e-9);
        assertEquals(0, RocketifyPlumeApi.maxRadius(PlumeStyle.NONE, 1), 1e-9);
    }
}
