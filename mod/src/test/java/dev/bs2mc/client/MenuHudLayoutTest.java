package dev.bs2mc.client;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class MenuHudLayoutTest {
    @Test void selectedShortcutKeyAndManaClearTheHeroAtBothEdges() {
        for (int w : new int[]{320, 355, 427, 447, 448, 600, 854}) {
            for (int scale : new int[]{70, 100, 140}) for (int y : new int[]{0, -1000}) {
                var hero = HudLayout.base(HudLayout.Group.HEALTH, w, 240);
                var bar = HudLayout.actual(HudLayout.base(HudLayout.Group.BAR, w, 240),
                        new HudLayout.Setting(0, y, scale), w, 240);
                var label = HudLayout.barLabel(bar, hero, 180 * scale / 100, 13 * scale / 100, w, 240);
                assertFalse(label.overlaps(hero));
                assertFalse(label.overlaps(bar));
                assertTrue(label.x() >= 0 && label.right() <= w && label.y() >= 0 && label.bottom() <= 240);
                assertTrue(label.width() >= 120);
            }
        }
    }

    @Test void relocatedBarCanMoveItsHintBelowWhenHeroBlocksTheTop() {
        var bar = new HudLayout.Box(68, 87, 206, 26);
        var hero = new HudLayout.Box(98, 50, 124, 37);
        var label = HudLayout.barLabel(bar, hero, 180, 13, 320, 240);
        assertTrue(label.y() >= bar.bottom());
        assertEquals(180, label.width());
    }

    @Test void openingTheLayoutShowsTheWholeRingAndTheCompactSkillSideBySide() {
        for (int w = 320; w <= 640; w++) {
            var ring = HudLayout.base(HudLayout.Group.RING, w, 240);
            assertFalse(ring.overlaps(HudLayout.base(HudLayout.Group.ART, w, 240)));
            assertFalse(ring.overlaps(HudLayout.base(HudLayout.Group.HEALTH, w, 240)));
            assertFalse(ring.overlaps(StatesHud.statusBounds(w, 240, 150, 3)));
            assertTrue(ring.x() >= 0);
        }
    }

    @Test void draggingPastTheEdgeAndResizingDoesNotLoseAnyGroup() {
        for (var group : HudLayout.Group.values()) {
            for (int percent : new int[]{70, 100, 140}) {
                var base = HudLayout.base(group, 640, 360);
                var offset = HudLayout.place(base, new HudLayout.Setting(0, 0, percent), 880, 480, 640, 360);
                var small = HudLayout.actual(HudLayout.base(group, 320, 240), offset, 320, 240);
                assertTrue(small.x() >= 0 && small.x() + small.width() <= 320);
                assertTrue(small.y() >= 0 && small.y() + small.height() <= 240);
                assertTrue(small.contains(small.x(), small.y()));
                assertFalse(small.contains(small.x() + small.width(), small.y() + small.height()));
                var origin = HudLayout.place(base, offset, -200, -50, 640, 360);
                var box = HudLayout.actual(base, origin, 640, 360);
                assertEquals(0, box.x());
                assertEquals(0, box.y());
                assertEquals(percent, origin.percent());
            }
        }
    }

    @Test void savedOffsetsAreRelativeToTheOriginalAnchor() {
        var base = HudLayout.base(HudLayout.Group.BAR, 640, 360);
        var saved = HudLayout.place(base, HudLayout.Setting.DEFAULT, base.x() - 64, base.y() - 90, 640, 360);
        assertEquals(-100, saved.dx());
        assertEquals(-250, saved.dy());
        var small = HudLayout.base(HudLayout.Group.BAR, 320, 240);
        var box = HudLayout.actual(small, saved, 320, 240);
        assertEquals(small.x() - 32, box.x());
        assertEquals(small.y() - 60, box.y());
    }

    @Test void editorControlsLeaveARelocatedGroupAccessible() {
        var upperRight = HudLayout.controls(600, 360, new HudLayout.Box[0]);
        assertTrue(upperRight.contains(570, 20));
        var controls = HudLayout.controls(600, 360, new HudLayout.Box[] {upperRight});
        assertFalse(controls.contains(570, 20));
        assertTrue(controls.contains(35, 20));
    }

    @Test void temporaryNameFollowsTheSkillIconEvenAtACorner() {
        for (int x : new int[]{0, 100, 275}) for (int y : new int[]{0, 90, 204}) {
            var icon = new HudLayout.Box(x, y, 45, 36);
            var label = HudLayout.skillLabel(icon, 140, 320, 240);
            assertTrue(label.x() >= 0 && label.x() + label.width() <= 320);
            assertTrue(label.y() >= 0 && label.y() + label.height() <= 240);
            assertTrue(label.y() + label.height() <= y || label.y() >= y + icon.height());
            assertTrue(label.x() <= x + icon.width() && label.x() + label.width() >= x);
        }
    }
}
