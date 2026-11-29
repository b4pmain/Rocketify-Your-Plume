package dev.rocketify.plume.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

/** The server config is never loaded in unit tests, so the fallback path is the "not loaded" one. */
class SyncedServerValuesTest {
    @AfterEach
    void reset() {
        SyncedServerValues.setChangeListener(null);
        SyncedServerValues.clear();
    }

    @Test
    void withoutMirrorOrLoadedConfigOverrideIsOff() {
        assertFalse(ServerConfig.SPEC.isLoaded());
        assertFalse(SyncedServerValues.hasMirror());
        assertFalse(SyncedServerValues.overrideActive());
    }

    @Test
    void withoutMirrorOrLoadedConfigLengthsAreDefaults() {
        assertEquals(4.0, SyncedServerValues.minPlumeLength(), 1e-9);
        assertEquals(20.0, SyncedServerValues.maxPlumeLength(), 1e-9);
        assertEquals(0.15, SyncedServerValues.clusterLengthGain(), 1e-9);
    }

    @Test
    void mirrorWins() {
        SyncedServerValues.set(true, 6.0, 40.0, 0.5);
        assertTrue(SyncedServerValues.hasMirror());
        assertTrue(SyncedServerValues.overrideActive());
        assertEquals(6.0, SyncedServerValues.minPlumeLength(), 1e-9);
        assertEquals(40.0, SyncedServerValues.maxPlumeLength(), 1e-9);
        assertEquals(0.5, SyncedServerValues.clusterLengthGain(), 1e-9);

        SyncedServerValues.set(false, 6.0, 40.0, 0.5);
        assertFalse(SyncedServerValues.overrideActive());
    }

    @Test
    void clearFallsBack() {
        SyncedServerValues.set(true, 6.0, 40.0, 0.5);
        SyncedServerValues.clear();
        assertFalse(SyncedServerValues.hasMirror());
        assertFalse(SyncedServerValues.overrideActive());
        assertEquals(20.0, SyncedServerValues.maxPlumeLength(), 1e-9);
    }

    @Test
    void listenerFiresOnlyOnChange() {
        AtomicInteger calls = new AtomicInteger();
        SyncedServerValues.setChangeListener(calls::incrementAndGet);
        SyncedServerValues.set(true, 4.0, 20.0, 0.15);
        assertEquals(1, calls.get());
        SyncedServerValues.set(true, 4.0, 20.0, 0.15);
        assertEquals(1, calls.get(), "identical values are not a change");
        SyncedServerValues.set(false, 4.0, 20.0, 0.15);
        assertEquals(2, calls.get());
        SyncedServerValues.clear();
        assertEquals(2, calls.get(), "logout clear does not notify");
    }
}
