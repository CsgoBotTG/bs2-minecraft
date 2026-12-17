package dev.bs2mc.rpg;

import static org.junit.jupiter.api.Assertions.*;

import dev.bs2mc.story.StoryState;
import java.util.List;
import org.junit.jupiter.api.Test;

class MenuTextTest {
    @Test
    void russianOnlyForRussianClients() {
        assertSame(MenuText.RU, MenuText.language("ru_ru"));
        for (String code : List.of("en_us", "de_de", "ja_jp", "uk_ua"))
            assertSame(MenuText.EN, MenuText.language(code));
        assertEquals("Кольцо 2", MenuText.RU.get("slot.bs2mc.accessory", 2));
        assertEquals("Ring 2", MenuText.EN.get("slot.bs2mc.accessory", 2));
    }

    @Test
    void twoRecipientsShareBagButNotLabels() {
        var bag = new StoryState();
        var hero = new Hero.Data();
        var ru = new Shop(List.of(), false, bag, MenuText.RU).open(bag, hero, true);
        var en = new Shop(List.of(), false, bag, MenuText.EN).open(bag, hero, true);
        assertEquals("Магазин", ru.title());
        assertEquals("Купить", ru.entries().getFirst().name());
        assertEquals("Shop", en.title());
        assertEquals("Buy", en.entries().getFirst().name());
    }
}
