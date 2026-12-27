package dev.bs2mc.rpg;

import dev.bs2mc.data.GameFiles;
import dev.bs2mc.data.RObject;
import dev.bs2mc.data.StateData;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

class HeroSoulTest {
    @Test
    void noRecipientAndEmptyEnemyDoNotCreateSouls() {
        assertEquals(0, Hero.enemySouls(0, List.of()));
        assertEquals(300, Hero.enemySouls(300, List.of()));
        assertEquals(0, Hero.soulReward(0, true));
        assertEquals(600000, Hero.soulReward(600000, false));
        assertEquals(1200000, Hero.soulReward(600000, true));
        assertEquals(Hero.MAX_GOLD, Hero.soulReward(Integer.MAX_VALUE, true));
        assertFalse(Hero.doubleSouls(List.of(), List.of()));
        var passive = new StateData(99, "", 0, 0, 0, 0, false, 0, "", "", List.of(
                new StateData.Feature(64, 4, 0)));
        assertTrue(Hero.doubleSouls(List.of(), List.of(passive)));
    }

    @Test
    void silverRingAndPrickettGrantTheSameSinglePartyAbility() throws IOException {
        var dir = Path.of(System.getProperty("bs2mc.gameDir", ""));
        assumeTrue(Files.isRegularFile(dir.resolve("Data/Armors.rvdata2")));
        var game = GameFiles.open(dir, null);
        var armor = (List<?>) game.loadData("Armors");
        var actors = (List<?>) game.loadData("Actors");
        RObject silver = (RObject) armor.get(87), gold = (RObject) armor.get(88);
        RObject pact = (RObject) actors.get(Hero.spiritActor(60));
        assertTrue(Hero.doubleSouls(List.of(silver), List.of()));
        assertFalse(Hero.doubleSouls(List.of(gold), List.of()));
        assertTrue(Hero.doubleSouls(List.of(pact), List.of()));
        assertTrue(Hero.doubleSouls(List.of(silver, pact), List.of()));
        assertFalse(Hero.doubleSouls(List.of(gold, (RObject) actors.get(98)), List.of()));
    }
}
