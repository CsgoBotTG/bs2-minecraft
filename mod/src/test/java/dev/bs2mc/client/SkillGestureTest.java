package dev.bs2mc.client;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class SkillGestureTest {
    private final SkillGesture input = new SkillGesture();

    @Test void revealOnlyAfterHoldOrScrollAndDiscardOnCancel() {
        input.press(80);
        assertFalse(input.visible(279));
        assertTrue(input.visible(280));
        input.cancel();
        assertFalse(input.visible(300));
        input.scroll(-0.2, 400);
        assertTrue(input.visible(400));
        assertFalse(input.release(405));
        assertFalse(input.visible(406));
    }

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

    @Test void oneNotchInTenthsStepsOnceInEitherDirectionAndNeverCasts() {
        for (int sign : new int[]{-1, 1}) {
            input.press(0);
            for (int i = 0; i < 9; i++) assertEquals(0, input.scroll(.1 * sign, i));
            assertEquals(-sign, input.scroll(.1 * sign, 9));
            assertEquals(0, input.scroll(.1 * sign, 10));
            assertFalse(input.release(11));
        }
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
