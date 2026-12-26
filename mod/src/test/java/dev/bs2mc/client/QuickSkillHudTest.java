package dev.bs2mc.client;

import static org.junit.jupiter.api.Assertions.*;

import dev.bs2mc.client.QuickSkillHud.WheelText;
import org.junit.jupiter.api.Test;

class QuickSkillHudTest {
    @Test void longNamesAndArmedCaptionClearEverySectorOnPartialAndFullPages() {
        for (int r = 41; r <= 58; r++) for (int count = 1; count <= 8; count++) {
            for (boolean pages : new boolean[]{true, false}) for (int details : new int[]{1, 2}) {
                var layout = WheelText.layout(r, count, pages, 5, details);
                assertTrue(layout.names() >= 1 && layout.names() <= 3);
                assertEquals(details, layout.details());
                assertTrue(layout.top() >= -r + (pages ? 25 : 14));
                for (int i = 0; i < layout.names() + details; i++) {
                    int dy = layout.top() + i * 10 + (i < layout.names() ? 0 : 2);
                    int width = WheelText.rowWidth(r, count, dy);
                    assertTrue(width >= 30);
                    var line = new HudLayout.Box(-width / 2, dy, width, 9);
                    for (int k = 0; k < count; k++) {
                        double angle = 2 * Math.PI * k / count;
                        int x = (int) Math.round(Math.sin(angle) * r);
                        int y = -(int) Math.round(Math.cos(angle) * r);
                        assertFalse(line.overlaps(new HudLayout.Box(x - 12, y - 12, 24, 24)));
                    }
                }
            }
        }
    }

    @Test void twoArtsLeaveRoomForASingleLineInTheMiddle() {
        assertTrue(WheelText.rowWidth(41, 2, -10) >= 70);
        assertEquals(-10, WheelText.layout(41, 2, false, 1, 1).top());
    }
}
