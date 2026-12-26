package dev.bs2mc.client;

import static org.junit.jupiter.api.Assertions.*;

import dev.bs2mc.net.MenuPayload;
import org.junit.jupiter.api.Test;

class MenuDragTest {
    private final MenuPayload.Entry spell = new MenuPayload.Entry("Иней", "", "7 MP", true, false, 89, 31);
    private final MenuDrag row = new MenuDrag(12, 20, 10, -1, spell, true);
    private final MenuDrag slot = new MenuDrag(80, 90, -1, 6, spell, false);

    @Test void jitterKeepsClickButReturningToTheRowAfterADragCannotCast() {
        row.move(13, 22);
        assertFalse(row.moving());
        assertEquals(new MenuDrag.Drop(10, -1, 0), row.release(10, -1, true, 0, -1));
        row.move(12, 23);
        row.move(12, 20);
        assertTrue(row.moving());
        assertEquals(MenuDrag.CANCEL, row.release(10, -1, true, 0, -1));
        assertEquals(MenuDrag.CANCEL, row.release(11, -1, true, 0, -1));
        assertEquals(MenuDrag.CANCEL, row.release(-1, -1, false, 0, -1));
        assertEquals(new MenuDrag.Drop(-1, 5, 31), row.release(-1, 5, false, 0, -1));
    }

    @Test void movingAShortcutIsOnlyAnEditAndStaleSourcesCancel() {
        assertEquals(MenuDrag.CANCEL, slot.release(-1, 6, false, 31, -1));
        slot.move(88, 52);
        assertEquals(MenuDrag.CANCEL, slot.release(-1, 6, false, 31, -1));
        assertEquals(MenuDrag.CANCEL, slot.release(-1, -1, false, 31, -1));
        assertEquals(MenuDrag.CANCEL, slot.release(-1, 7, false, 32, -1));
        assertEquals(MenuDrag.CANCEL, slot.release(10, -1, true, 0, -1));
        assertEquals(new MenuDrag.Drop(-1, 7, 31), slot.release(-1, 7, false, 31, -1));
        assertEquals(new MenuDrag.Drop(-1, 6, 0), slot.release(10, -1, true, 31, -1));
        assertEquals(new MenuDrag.Drop(-1, 6, 0), slot.release(-1, -1, true, 31, -1));
    }

    @Test void touchingAnUnselectedRowDoesNotUseItAndOnlyTheChosenFingerAcceptsItsRing() {
        var ring = new MenuPayload.Entry("Кольцо", "", "×1", true, false, 56);
        var drag = new MenuDrag(12, 20, 11, -1, ring, false);
        assertEquals(MenuDrag.CANCEL, drag.release(11, -1, true, 0, 7));
        drag.move(80, 95);
        assertEquals(MenuDrag.CANCEL, drag.release(8, -1, false, 0, 7));
        assertEquals(MenuDrag.CANCEL, drag.release(-1, 4, false, 0, 7));
        assertEquals(new MenuDrag.Drop(11, -1, 0), drag.release(7, -1, false, 0, 7));
    }

    @Test void droppingOverTheRemoveButtonStillTargetsTheWholeSlotWithoutActivatingIt() {
        var ring = new MenuPayload.Entry("Кольцо Прикетт", "", "×1", true, false, 512);
        var drag = new MenuDrag(12, 20, 10, -1, ring, true);
        assertEquals(-10, drag.target(-10));
        drag.move(80, 95);
        for (int i = 1; i <= 8; i++) {
            assertEquals(i, drag.target(-9 - i));
            assertEquals(i, drag.target(i));
        }
        for (int other : new int[]{-100, -18, -9, -1, 0, 9}) assertEquals(other, drag.target(other));
        assertEquals(new MenuDrag.Drop(10, -1, 0), drag.release(drag.target(-17), -1, false, 0, 8));
        assertEquals(MenuDrag.CANCEL, drag.release(drag.target(-16), -1, false, 0, 8));
    }

    @Test void aWornRingMayMoveToEachOtherFingerButNeverToAnotherRowOrItself() {
        var ring = new MenuPayload.Entry("Кольцо 1: Кольцо Лиф", "", "", true, false, 512);
        var fingers = java.util.Set.of(5, 6, 7, 8);
        for (int from = 1; from <= 10; from++) {
            var drag = new MenuDrag(20, 20, from, -1, ring, true);
            assertFalse(drag.canSwap(6));
            drag.move(35, 40);
            for (int to = 1; to <= 10; to++)
                assertEquals(fingers.contains(from) && fingers.contains(to) && from != to, drag.canSwap(to));
        }
    }
}
