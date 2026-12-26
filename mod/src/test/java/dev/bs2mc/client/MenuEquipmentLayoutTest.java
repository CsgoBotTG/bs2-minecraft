package dev.bs2mc.client;

import static org.junit.jupiter.api.Assertions.*;

import dev.bs2mc.net.MenuPayload;
import java.util.List;
import org.junit.jupiter.api.Test;

class MenuEquipmentLayoutTest {
    @Test void offersAndActionsStayOutsideAllEightHitBoxes() {
        for (int w = 288; w <= 620; w++) for (int h = 151; h <= 272; h++) {
            var layout = MenuEquipmentLayout.fit(w, h, true);
            int left = layout.stats() == 0 ? 0 : layout.stats() + 6;
            int edge = left + layout.gridWidth();
            int bottom = layout.description() + 4 + 2 * layout.cellHeight();
            assertTrue(edge <= w && bottom <= h);
            assertTrue((layout.gridWidth() - 6) / 4 - 1 >= 65);
            assertTrue(layout.cellHeight() >= 25 && layout.description() >= 40);
            assertTrue(layout.listX() >= edge || layout.listY() >= bottom);
            assertEquals(w, layout.listX() + layout.listWidth());
            assertEquals(h, layout.listY() + layout.listHeight());
            assertTrue(layout.listHeight() >= 22 + 8 + 16);
            assertTrue(layout.listWidth() >= 202);
        }
    }

    @Test void lowResolutionKeepsThreeOffersWhileWidescreenHasASeparateColumn() {
        var small = MenuEquipmentLayout.fit(320 - 32, 240 - 49, true);
        assertFalse(small.beside());
        assertTrue(small.listHeight() >= 22 + 8 + 3 * 16);
        assertTrue(MenuEquipmentLayout.fit(427 - 32, 240 - 49, false).stats() > 0);
        var wide = MenuEquipmentLayout.fit(640 - 32, 272, true);
        assertTrue(wide.beside());
        assertTrue(wide.stats() > 0);
        assertEquals(0, MenuEquipmentLayout.fit(608, 272, false).listWidth());
    }

    @Test void skipTheAlreadyWornCopyAndKeepBackAccessibleWithoutOffers() {
        var heading = new MenuPayload.Entry("Кольцо 4", "", "", false, true);
        var worn = new MenuPayload.Entry("Кольцо Лиф", "", "×1", false, false);
        var ring = new MenuPayload.Entry("Кольцо Прикетт", "", "×1", true, false);
        var back = new MenuPayload.Entry("Назад", "", "", true, false);
        assertEquals(2, MenuEquipmentLayout.initialChoice(List.of(heading, worn, ring, back), 1));
        assertEquals(2, MenuEquipmentLayout.initialChoice(List.of(heading, worn, back), 1));
        assertEquals(1, MenuEquipmentLayout.initialChoice(List.of(heading, back), 1));
    }
}
