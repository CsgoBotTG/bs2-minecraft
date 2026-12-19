package dev.bs2mc.net;

import static org.junit.jupiter.api.Assertions.*;

import java.util.Collections;
import org.junit.jupiter.api.Test;

class MenuHandsTest {
    @Test void oldAndNewHotbarsBothKeepNineCellsAndNeverOpenAMenu() {
        var bar = Collections.nCopies(9, new MenuPayload.Entry("", "", "", false, false));
        var previous = MenuPayload.receiver;
        MenuPayload.receiver = packet -> fail("Unexpected menu " + packet.kind());
        try {
            MenuPayload.handle(MenuPayload.hotbar(398, 497, bar), null);
            assertEquals(398, MenuPayload.weaponIcon);
            assertEquals(497, MenuPayload.offhandIcon);
            assertEquals(bar, MenuPayload.hotbar);
            MenuPayload.handle(MenuPayload.hotbar(0, 0, bar), null);
            assertEquals(0, MenuPayload.weaponIcon);
            assertEquals(0, MenuPayload.offhandIcon);
            MenuPayload.handle(new MenuPayload("hotbar", "", "", bar), null);
            assertEquals(-1, MenuPayload.weaponIcon);
            assertEquals(-1, MenuPayload.offhandIcon);
            assertEquals(bar, MenuPayload.hotbar);
        } finally {
            MenuPayload.receiver = previous;
            MenuPayload.clearHotbar();
        }
    }
}
