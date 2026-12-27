package dev.bs2mc.story;

import static org.junit.jupiter.api.Assertions.*;
import dev.bs2mc.net.StoryPayload;
import java.util.List;
import org.junit.jupiter.api.Test;

class SoulWindowTest {
    @Test void showBalanceOnlyToTheCurrentBuyerAndRefreshItOnHandoff() {
        var line = new StoryPayload("", 0, 2, "За \\$5000 душ", List.of("Да", "Нет"), 2, false, false, false, 92);
        var buyer = StoryRunner.reader(line, true, () -> 5003);
        assertTrue(buyer.text().contains("За 5000 душ"));
        assertTrue(buyer.text().contains("5003"));
        assertEquals(line.choices(), buyer.choices());
        assertEquals(92, buyer.prompt());
        assertTrue(buyer.canAnswer());
        var guest = StoryRunner.reader(line, false, () -> fail("spectator wallet"));
        assertFalse(guest.canAnswer());
        assertFalse(guest.text().contains("5003"));
        var next = StoryRunner.reader(line.forReader(false, 93), true, () -> 80);
        assertTrue(next.text().contains("80"));
        assertFalse(next.text().contains("5003"));
        assertEquals(93, next.prompt());
        assertEquals(buyer, StoryRunner.reader(buyer, true, () -> fail("duplicate")));
    }
}
