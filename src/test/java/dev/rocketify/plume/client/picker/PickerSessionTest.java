package dev.rocketify.plume.client.picker;

import static org.junit.jupiter.api.Assertions.assertEquals;

import dev.rocketify.plume.style.PlumeStyle;
import org.junit.jupiter.api.Test;

class PickerSessionTest {
    @Test
    void startsSyncedOnTheStackValue() {
        PickerSession<PlumeStyle> s = new PickerSession<>();
        assertEquals(PlumeStyle.RCS, s.shown(PlumeStyle.RCS, 0));
        assertEquals(PickerSession.Echo.SYNCED, s.echo(PlumeStyle.RCS, 0));
    }

    @Test
    void pickAwaitsEchoThenSyncsWhenTheStackCatchesUp() {
        PickerSession<PlumeStyle> s = new PickerSession<>();
        PlumeStyle next = s.pick(PlumeStyle.PLASMA, 1, 100, PlumeStyle::cycle);
        assertEquals(PlumeStyle.METHALOX, next);
        assertEquals(PlumeStyle.METHALOX, s.shown(PlumeStyle.PLASMA, 150));
        assertEquals(PickerSession.Echo.AWAITING_ECHO, s.echo(PlumeStyle.PLASMA, 150));
        assertEquals(PickerSession.Echo.SYNCED, s.echo(PlumeStyle.METHALOX, 200));
    }

    @Test
    void rapidPicksCycleFromThePendingValue() {
        PickerSession<PlumeStyle> s = new PickerSession<>();
        s.pick(PlumeStyle.PLASMA, 1, 0, PlumeStyle::cycle);
        assertEquals(PlumeStyle.TRADITIONAL, s.pick(PlumeStyle.PLASMA, 1, 50, PlumeStyle::cycle));
    }

    @Test
    void unechoedPickTimesOutBackToTheStack() {
        PickerSession<PlumeStyle> s = new PickerSession<>();
        s.pick(PlumeStyle.PLASMA, 1, 0, PlumeStyle::cycle);
        assertEquals(PlumeStyle.PLASMA, s.shown(PlumeStyle.PLASMA, PickerInput.PENDING_MS));
        assertEquals(PickerSession.Echo.SYNCED, s.echo(PlumeStyle.PLASMA, PickerInput.PENDING_MS));
    }

    @Test
    void clearDropsPendingImmediately() {
        PickerSession<PlumeStyle> s = new PickerSession<>();
        s.pick(PlumeStyle.PLASMA, 1, 0, PlumeStyle::cycle);
        assertEquals(PickerSession.Echo.AWAITING_ECHO, s.echo(PlumeStyle.PLASMA, 10));
        s.clear();
        assertEquals(PlumeStyle.SOLID, s.shown(PlumeStyle.SOLID, 20));
        assertEquals(PickerSession.Echo.SYNCED, s.echo(PlumeStyle.SOLID, 20));
    }
}
