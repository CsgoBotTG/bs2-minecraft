package dev.bs2mc.client;

import static org.junit.jupiter.api.Assertions.assertEquals;

import dev.bs2mc.net.MenuPayload.Entry;
import java.util.List;
import org.junit.jupiter.api.Test;

class MenuGridTest {
    private final Entry header = new Entry("Items", "", "", false, true);
    private final Entry item = new Entry("Item", "", "×1", true, false);
    private final Entry locked = new Entry("Locked", "", "×0", false, false);

    @Test void shopKeepsDisabledRowsAndWrapsByColumn() {
        var grid = new MenuGrid(List.of(item, locked, item, item), 0, 4);
        assertEquals(1, grid.vertical(3, 1));
        assertEquals(3, grid.vertical(1, -1));
        assertEquals(0, grid.vertical(2, -1));
    }

    @Test void bagSkipsHeadingsAndClampsOnShortRowsWithoutLeavingSectionRange() {
        var grid = new MenuGrid(List.of(item, header, item, item, header, header, item, item), 1, 7);
        assertEquals(5, grid.lines.size());
        assertEquals(6, grid.vertical(3, 1));
        assertEquals(2, grid.vertical(6, 1));
        assertEquals(-1, grid.lineOf(7));
        assertEquals(-1, new MenuGrid(List.of(header), 0, 1).vertical(-1, 1));
    }

    @Test void tabsKeepEmptyMagicBetweenBagAndEquipment() {
        var rows = List.of(item, header, item, header, header, locked);
        var tabs = MenuGrid.pages(rows, 1);
        assertEquals(List.of(new MenuGrid.Page(2, 3), new MenuGrid.Page(4, 4), new MenuGrid.Page(5, 6)), tabs);
    }

    @Test void openingFromBagDoesNotEquipAnIdenticallyNamedOrStaleAlternative() {
        var first = new Entry("Ring", "", "×1", true, false, 4, 10);
        var second = new Entry("Ring", "", "×1", true, false, 4, 14);
        var back = new Entry("Back", "", "", true, false);
        var offers = List.of(header, first, second, back);
        assertEquals(2, MenuGrid.replacement(offers, 1, 14));
        assertEquals(3, MenuGrid.replacement(offers, 1, 18));
        assertEquals(2, MenuGrid.replacement(List.of(header, first, back), 1, 14));
    }

    @Test void selectionFollowsTheItemWhenAnotherStackDisappears() {
        var remembered = new MenuGrid.Bookmark(item, 1, 0);
        var restocked = new Entry("Item", "", "×2", false, false);
        assertEquals(0, remembered.find(List.of(restocked, locked), 0, 2));
        assertEquals(1, remembered.find(List.of(header, locked), 1, 2));
        assertEquals(-1, remembered.find(List.of(header), 1, 1));
    }
}
