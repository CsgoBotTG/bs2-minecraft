package dev.bs2mc.client;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class Walk2_5BTest {
    @Test void filmGrainAdvancesAtSixtyFramesPerSecondAcrossRefreshRates() {
        long tick = 30_000_000L;
        for (int draw = 0; draw < 144; draw++) {
            float partial = (draw * 20 % 144) / 144F;
            assertEquals(3 * tick + draw * 60 / 144, ScreenFx.filmFrame(tick + draw * 20 / 144, partial));
        }
        assertEquals(3 * tick + 2, ScreenFx.filmFrame(tick, 1));
    }

    @Test void whiteBattleToneRampsWithoutHidingColourSignals() {
        int previous = 0;
        for (int tick = 0; tick <= 10; tick++) {
            float white = 255 * tick / 10F;
            assertEquals((int)(white * .5F), ScreenFx.lightToneOpacity(white, white, white, false));
            int gentle = ScreenFx.lightToneOpacity(white, white, white, true);
            assertTrue(gentle >= previous);
            assertEquals((int)(white * .125F), gentle);
            previous = gentle;
        }
        assertEquals(31, previous);
        assertEquals(127, ScreenFx.lightToneOpacity(255, 80, 0, true));
        assertEquals(0, ScreenFx.lightToneOpacity(0, 0, 0, true));
    }
}
