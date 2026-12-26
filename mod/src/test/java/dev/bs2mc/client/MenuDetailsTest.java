package dev.bs2mc.client;

import static org.junit.jupiter.api.Assertions.*;

import dev.bs2mc.net.MenuPayload.Entry;
import org.junit.jupiter.api.Test;

class MenuDetailsTest {
    private static Entry offer(String about) {
        return new Entry("Кольцо с четырёхлистным клевером", about, "×1", true, false);
    }

    @Test void onlyTheExplicitlySelectedFingerCanOmitItsRepeatedLabel() {
        var ring = offer("Кольцо 4  LUK 10 → 210\nУвеличивает удачу.");
        var fourth = new Entry("Кольцо 4: —", "", "▶", true, false);
        var other = new Entry("Кольцо 2: Кольцо Лиф", "", "", true, false);
        assertEquals("LUK 10 → 210\nУвеличивает удачу.", MenuDetails.gearAbout(ring, fourth));
        assertEquals(ring.about(), MenuDetails.gearAbout(ring, other));
        assertEquals(ring.about(), MenuDetails.gearAbout(ring, null));
        assertEquals(ring.about(), MenuDetails.comparison(ring.about(), false, 200, String::length)
                .getString().replace("→", " → "));
    }

    @Test void allEightTotalsFitTwoLinesWithNoDanglingArrowOnSmallScreens() {
        String forecast = "HP 638 → 1638  MP 100 → 200  ATK 34 → 84  DEF 32 → 94  "
                + "MAT 10 → 60  MDF 20 → 70  AGI 36 → 81  LUK 10 → 60\nОписание.";
        String compact = MenuDetails.comparison(forecast, false, 270, text -> text.length() * 6).getString();
        assertEquals("HP 638→1638  MP 100→200  ATK 34→84  DEF 32→94\n"
                + "MAT 10→60  MDF 20→70  AGI 36→81  LUK 10→60\nОписание.", compact);
        String wide = MenuDetails.comparison(forecast, true, 80, String::length).getString();
        assertEquals("HP +1000  MP +100  ATK +50  DEF +62  MAT +50  MDF +50  AGI +45  LUK +50\nОписание.", wide);
    }

    @Test void noBaseStatChangeStillKeepsTheEffectAndUnknownSummariesRemainReadable() {
        String unchanged = "Базовые характеристики не изменятся\nПозволяет понять непонятный язык.";
        assertEquals(unchanged, MenuDetails.comparison(unchanged, true, 40, String::length).getString());
        String unknown = "ATK 2 → 3  ?\nТекст.";
        assertEquals(unknown, MenuDetails.comparison(unknown, true, 40, String::length).getString());
    }
}
