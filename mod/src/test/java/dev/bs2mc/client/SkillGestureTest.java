package dev.bs2mc.client;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class SkillGestureTest {
    private final SkillGesture input = new SkillGesture();

    @Test void onlyOneShortTapCasts() {
        input.press(0);
        assertTrue(input.release(199));
        assertFalse(input.release(199));
        input.press(1000);
        input.press(1150);
        assertFalse(input.release(1200));
        input.press(2000);
        input.cancel();
        assertFalse(input.release(2010));
    }

    @Test void discardExcessAndResetFractionOnReversalOrCancel() {
        assertEquals(-1, input.scroll(20.7, 0));
        assertEquals(0, input.scroll(0.5, 1));
        assertEquals(0, input.scroll(-0.5, 2));
        assertEquals(1, input.scroll(-0.5, 3));
        assertFalse(input.release(4));
        assertEquals(0, input.scroll(0.6, 10));
        input.cancel();
        assertEquals(0, input.scroll(0.6, 11));
        assertFalse(input.release(12));
    }
}
