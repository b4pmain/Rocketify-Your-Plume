package dev.rocketify.plume;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class SmokeTest {
    @Test
    void modIdIsStable() {
        assertEquals("rocketify_plume", RocketifyPlume.MOD_ID);
    }
}
