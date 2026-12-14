package dev.bs2mc.client;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class StatesHudTest {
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
