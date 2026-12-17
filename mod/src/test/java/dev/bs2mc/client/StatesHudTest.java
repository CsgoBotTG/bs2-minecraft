package dev.bs2mc.client;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class StatesHudTest {
    @Test void menuZoomLeavesRoomForRowsAndHotbar() {
        assertEquals(1F, ScaledMenu.factor(140, 320, 240));
        assertEquals(1.2F, ScaledMenu.factor(140, 427, 240));
        assertEquals(0.7F, ScaledMenu.factor(70, 854, 480));
    }

    @Test void lowerSectorClearsTheSoulCounterOnCompactScreens() {
        for (int w : new int[]{320, 427, 448, 600, 854}) {
            int r = Math.clamp(w / 8, 41, 58);
            int y = HudLayout.ringY(w, 240, r);
            assertTrue(y - r >= 14);
            assertTrue(y + r + 14 < 240 - 43 - StatesHud.lift(w));
        }
    }

    @Test void panelsStayClearOfTheHotbarAndOffhandAtNarrowGuiScales() {
        for (int width = 320; width < 1000; width++) {
            int lift = StatesHud.lift(width);
            assertTrue(lift >= 26 || (width / 2 - 92 >= 128 && width / 2 + 114 <= width - 109));
        }
    }

    @Test void backgroundChatClearsTheFlaskCounterAtEachScale() {
        for (int height : new int[]{240, 360, 720}) {
            int vanilla = height - 40;
            for (double scale : new double[]{0.5, 0.8, 1.0}) {
                int y = StatesHud.chatY(height, vanilla, scale);
                assertTrue(vanilla + (y - vanilla) / scale <= height - 58);
                assertEquals(height - 90, StatesHud.chatY(height, height - 90, scale));
            }
        }
    }
}
