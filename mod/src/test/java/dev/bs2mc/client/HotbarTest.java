package dev.bs2mc.client;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class HotbarTest {
    @Test void allNineDropTargetsIncludeTheHighlightAndStayInTheMenuFooter() {
        for (int width : new int[]{320, 355, 427, 640, 854}) for (int height : new int[]{200, 240, 360}) {
            int left = width / 2 - 90;
            assertEquals(-1, Hotbar.hit(left, height - 24, width, height));
            assertEquals(-1, Hotbar.hit(left - 0.1, height - 10, width, height));
            assertEquals(-1, Hotbar.hit(left + 180, height - 10, width, height));
            assertEquals(-1, Hotbar.hit(left, height, width, height));
            for (int i = 0; i < 9; i++) {
                assertEquals(i, Hotbar.hit(left + i * 20, height - 23, width, height));
                assertEquals(i, Hotbar.hit(left + i * 20 + 19.9, height - 0.1, width, height));
            }
        }
    }
}
