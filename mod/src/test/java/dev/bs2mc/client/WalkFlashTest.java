package dev.bs2mc.client;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class WalkFlashTest {
    @Test void reducedFlashesKeepBlackTransitionsAndNeverBoostDimPulses() {
        assertEquals(255, ScreenFx.flashOpacity(0xFFFFFF, 255, false));
        assertEquals(26, ScreenFx.flashOpacity(0xFFFFFF, 255, true));
        assertEquals(255, ScreenFx.flashOpacity(0, 255, true));
        assertEquals(6, ScreenFx.flashOpacity(0xFFFFFF, 64, true));
        assertEquals(0, ScreenFx.flashOpacity(0xFF0000, 0, true));
    }
}
