package dev.bs2mc.client;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import org.junit.jupiter.api.Test;

class MenuGearTest {
    @Test void narrowCaptionsDoNotOrphanAPrepositionOrTheUpgradeSuffix() {
        String clover = "с четырёхлистным клевером";
        assertEquals("с четырёхлистным", clover.substring(0, MenuGear.captionBreak(clover, 9)));
        String staff = "Демонический катализатор +3";
        assertEquals("Демонический", staff.substring(0, MenuGear.captionBreak(staff, 8)));
        assertEquals("катализатор +3".length(), MenuGear.captionBreak("катализатор +3", 11));
        assertEquals(8, MenuGear.captionBreak("Меч-пила охотника на демонических зверей", 8));
    }

    @Test void fingerLabelsSurviveASwapAndTheCaptionCanUseTheDistinctivePartOfTheName() {
        for (int finger = 1; finger <= 4; finger++) {
            String label = "Кольцо " + finger;
            var empty = MenuGear.Slot.parse(label + ": —");
            assertTrue(empty.empty());
            assertEquals(label, empty.label());
            var occupied = MenuGear.Slot.parse(label + ": Кольцо с четырёхлистным клевером");
            assertEquals(label, occupied.label());
            assertEquals("с четырёхлистным клевером", occupied.caption(finger + 3));
            assertEquals("Кольцо с четырёхлистным клевером", occupied.name());
            assertFalse(occupied.empty());
        }
        assertEquals("Кольцо Лиф", MenuGear.Slot.parse("Ring 2: Кольцо Лиф").caption(5));
        assertEquals("Меч: пламя +1", MenuGear.Slot.parse("Оружие: Меч: пламя +1").caption(0));
    }

    @Test void previewOnlyReadsTheAuthoritativeSummaryAndShowsLossAsWellAsGain() {
        var changes = MenuGear.changes("Кольцо 4  ATK 95 → 45  DEF 10 → 60\nAGI 7 → 99");
        assertEquals(List.of(new MenuGear.Change("ATK", 95, 45), new MenuGear.Change("DEF", 10, 60)), changes);
        assertEquals(MenuSkin.LOSS, changes.getFirst().color());
        assertEquals("ATK -50", changes.getFirst().delta());
        assertEquals(MenuSkin.GAIN, changes.getLast().color());
        assertEquals("DEF +50", changes.getLast().delta());
        assertTrue(MenuGear.changes("ATK 95 → 45").isEmpty());
        assertTrue(MenuGear.changes("MP 100 → 99999999999\n").isEmpty());
        assertTrue(MenuGear.changes("Базовые характеристики не изменятся\nHP 100 → 200").isEmpty());
    }
}
