package dev.bs2mc.client;

import static org.junit.jupiter.api.Assertions.*;

import dev.bs2mc.net.MenuPayload;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;

class HeldItemViewTest {
    private static MenuPayload.Entry slot(String usage, boolean enabled, int binding) {
        return new MenuPayload.Entry("Flask", usage, "1", enabled, false, 635, binding);
    }

    @Test void onlyAnAvailableConsumableCanFillAnEmptyMainHand() {
        var flask = slot("consumable", true, 4);
        assertEquals(635, HeldItemView.choose(true, false, true, 398, 497, flask));
        assertEquals(-1, HeldItemView.choose(true, false, false, 398, 497, flask));
        assertEquals(-1, HeldItemView.choose(true, false, true, 398, 497, null));
        assertEquals(-1, HeldItemView.choose(true, false, true, 398, 497, slot("consumable", false, 4)));
        assertEquals(-1, HeldItemView.choose(true, false, true, 398, 497, slot("", true, 4)));
        for (int binding : new int[]{5, 6, 7})
            assertEquals(-1, HeldItemView.choose(true, false, true, 398, 497, slot("consumable", true, binding)));
    }

    @Test void aRealSwordAndOffhandTakePriorityOverAnyShortcut() {
        var flask = slot("consumable", true, 4);
        assertEquals(398, HeldItemView.choose(true, true, false, 398, 497, flask));
        assertEquals(0, HeldItemView.choose(true, true, false, 0, 497, flask));
        assertEquals(-1, HeldItemView.choose(true, true, false, -1, 497, flask));
        assertEquals(497, HeldItemView.choose(false, false, true, 398, 497, flask));
        assertEquals(-1, HeldItemView.choose(false, false, false, 398, 497, flask));
        assertEquals(-1, HeldItemView.choose(false, false, true, 398, 0, flask));
    }

    @Test void atlasCoordinatesStayInsideTheirOwnCellEvenWithAnIncompleteLastRow() {
        assertNull(HeldIcon.read(0, 48, 47, (x, y) -> -1));
        assertNull(HeldIcon.read(2, 48, 47, (x, y) -> -1));
        assertNull(HeldIcon.read(1, 48, 47, (x, y) -> 0));
        var icon = HeldIcon.read(1, 48, 47, (x, y) -> {
            assertTrue(x >= 24 && x < 48 && y >= 0 && y < 24);
            return -1;
        });
        assertEquals(96, icon.edges().size());
        for (var edge : icon.edges()) {
            assertTrue(edge.u() > .5 && edge.u() < 1);
            assertTrue(edge.v() > 0 && edge.v() < 24F / 47);
        }
    }

    @Test void anIconChangeOnTheSameStackDipsOnlyOnceAndGuardTracksElapsedTicks() {
        var motion = new HeldItemView.Motion();
        motion.update(3, 10, 398, false);
        assertEquals(0, motion.equip);
        motion.update(3, 11, 285, true);
        assertTrue(motion.equip > 0);
        motion.update(3, 11.5F, 285, true);
        assertEquals(.5F, motion.guard, 1e-5);
        motion.update(3, 15, 285, true);
        assertEquals(0, motion.equip);
        assertEquals(1, motion.guard);
        motion.update(3, 16, 285, false);
        assertEquals(2F / 3F, motion.guard, 1e-5);
        motion.update(4, 17, 398, false);
        assertEquals(0, motion.guard);
        assertEquals(0, motion.equip);
    }

    @Test void centreUsesVisibleBoundsAndSplitHandlesCannotFloatInTheGap() {
        var icon = HeldIcon.read(1, 48, 24, (x, y) -> (x == 26 || x == 34) && y < 16 ? -1 : 0);
        assertEquals(6.5F, icon.centerX());
        assertEquals(8F, icon.centerY());
        assertEquals(16, icon.span());
        assertTrue(icon.gripX() == 2.5F || icon.gripX() == 10.5F);
        assertTrue(icon.gripY() > 12 && icon.gripY() < 16);
    }

    @Test void originalKnightSwordAndStaffPointUpDespiteOppositeDiagonalArtwork() throws IOException {
        var file = Path.of(System.getProperty("bs2mc.gameDir", ""), "Graphics/System/IconSet.png");
        Assumptions.assumeTrue(Files.isRegularFile(file));
        var atlas = ImageIO.read(file.toFile());
        for (int id : new int[]{398, 385, 413, 411, 151, 403, 285, 661, 497, 635, 706, 707, 633, 634, 655, 669, 687, 427, 428, 779, 794}) {
            var icon = HeldIcon.read(id, atlas.getWidth(), atlas.getHeight(), atlas::getRGB);
            assertNotNull(icon);
            assertTrue(icon.gripX() > 0 && icon.gripX() < 24);
            assertTrue(icon.gripY() > 0 && icon.gripY() < 24);
            int pixel = atlas.getRGB(icon.left() + (int) icon.gripX(), icon.top() + (int) icon.gripY());
            assertTrue((pixel >>> 24) > 100, "grip misses painted pixels for " + id);
            if (id == 427 || id == 428) assertTrue(icon.gripX() < 10 && icon.gripY() < 10);
            if (id == 706 || id == 707) assertTrue(icon.gripX() > 12 && icon.gripY() > 9);
            if (id == 398) assertEquals(-45, icon.rotation());
            if (id == 413) assertEquals(45, icon.rotation());
        }
    }
}
