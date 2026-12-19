package dev.rocketify.plume.client.picker;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class PickerMotionTest {
    @Test
    void viewFollowsToolAndAlt() {
        assertEquals(PickerMotion.View.HIDDEN, PickerMotion.view(false, true));
        assertEquals(PickerMotion.View.COMPACT, PickerMotion.view(true, false));
        assertEquals(PickerMotion.View.EXPANDED, PickerMotion.view(true, true));
    }

    @Test
    void opensWithExponentialEaseOutOverOneSecond() {
        PickerMotion m = new PickerMotion();
        m.advance(PickerMotion.View.EXPANDED, 0.1f);
        assertEquals(0.5f, m.openness(), 1e-3f); // easeOutExpo: half-way after a tenth of the time
        m.advance(PickerMotion.View.EXPANDED, 0.233f);
        assertEquals(0.9f, m.openness(), 2e-3f); // 90% after a third of a second
        PickerMotion full = new PickerMotion();
        for (int i = 0; i < 60; i++) {
            full.advance(PickerMotion.View.EXPANDED, 1f / 60f);
        }
        assertEquals(1f, full.openness(), 1e-6f); // settled (snapped) after 1 s
    }

    @Test
    void frameRateDoesNotChangeTheCurve() {
        PickerMotion fast = new PickerMotion();
        PickerMotion slow = new PickerMotion();
        for (int i = 0; i < 24; i++) {
            fast.advance(PickerMotion.View.EXPANDED, 1f / 240f);
        }
        for (int i = 0; i < 3; i++) {
            slow.advance(PickerMotion.View.EXPANDED, 1f / 30f);
        }
        assertEquals(fast.openness(), slow.openness(), 1e-4f);
    }

    @Test
    void releasingHalfWayReversesFromWhereItIs() {
        PickerMotion m = new PickerMotion();
        m.advance(PickerMotion.View.EXPANDED, 0.1f);
        float mid = m.openness();
        m.advance(PickerMotion.View.COMPACT, 0.01f);
        assertTrue(m.openness() < mid && m.openness() > mid - 0.1f, "no jump on reversal");
        m.advance(PickerMotion.View.COMPACT, 0.1f);
        assertTrue(m.openness() < mid / 2 + 0.05f);
    }

    @Test
    void hiddenSnapsShut() {
        PickerMotion m = new PickerMotion();
        m.advance(PickerMotion.View.EXPANDED, 1f);
        m.nudge(1);
        m.advance(PickerMotion.View.HIDDEN, 0.01f);
        assertEquals(0f, m.openness());
        assertEquals(0f, m.slide());
    }

    @Test
    void slideStartsOnTheIncomingSideAndSettles() {
        PickerMotion m = new PickerMotion();
        m.nudge(1);
        assertEquals(1f, m.slide());
        m.advance(PickerMotion.View.EXPANDED, 0.05f);
        assertTrue(m.slide() > 0f && m.slide() < 1f);
        for (int i = 0; i < 40; i++) {
            m.advance(PickerMotion.View.EXPANDED, 0.05f);
        }
        assertEquals(0f, m.slide());
    }

    @Test
    void fastSpinsAreClampedAndLongFramesDoNotJump() {
        PickerMotion m = new PickerMotion();
        for (int i = 0; i < 10; i++) {
            m.nudge(-1);
        }
        assertEquals(-PickerMotion.MAX_SLIDE, m.slide());
        m.advance(PickerMotion.View.EXPANDED, 5f); // a 5 s hitch is treated as 0.25 s, not a jump to the end
        assertTrue(m.openness() < 1f);
    }

    @Test
    void fadeAndMixColours() {
        assertEquals(0x80FFFFFF, PickerInput.fade(0xFFFFFFFF, 0.5f));
        assertEquals(0x00123456, PickerInput.fade(0xFF123456, 0f));
        assertEquals(0xFF123456, PickerInput.fade(0xFF123456, 2f));
        assertEquals(0xFF808080, PickerInput.mix(0xFF000000, 0xFFFFFFFF, 0.5f));
        assertEquals(0xFF112233, PickerInput.mix(0xFF112233, 0xFFFFFFFF, 0f));
    }
}
