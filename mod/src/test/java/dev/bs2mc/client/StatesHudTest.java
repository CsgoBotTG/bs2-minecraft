package dev.bs2mc.client;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class StatesHudTest {
    @Test void longStatusStackStaysInsideViewportAfterDraggingToTheBottomRight() {
        for (int w : new int[]{320, 427, 640}) for (int h : new int[]{240, 360}) {
            var bounds = StatesHud.statusBounds(w, h, 450, 64);
            assertTrue(bounds.width() >= 102 && bounds.width() < w / 2);
            assertTrue(bounds.height() < h / 2);
            var placed = HudLayout.actual(bounds, new HudLayout.Setting(1000, 1000, 140), w, h);
            assertTrue(placed.x() >= 0 && placed.right() <= w);
            assertTrue(placed.y() >= 0 && placed.bottom() <= h);
        }
    }

    @Test void temporaryBossAndWheelSpaceDoesNotMoveTheSavedStatusPanel() {
        var boss = new HudLayout.Box(69, 0, 182, 20);
        var ring = HudLayout.base(HudLayout.Group.RING, 320, 240);
        var panel = StatesHud.statusBounds(320, 240, 120, 10);
        var space = StatesHud.statusSpace(panel, boss, ring, 240);
        assertFalse(space.overlaps(boss));
        assertFalse(space.overlaps(ring));
        assertTrue(space.height() >= 24);
        assertEquals(panel, StatesHud.statusSpace(panel, null, null, 240));
        var wide = new HudLayout.Box(229, 0, 182, 20);
        assertEquals(panel, StatesHud.statusSpace(panel, wide, null, 360));
    }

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
