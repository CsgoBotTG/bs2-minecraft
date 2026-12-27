package dev.bs2mc.rpg;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import dev.bs2mc.data.GameFiles;
import dev.bs2mc.data.RObject;
import dev.bs2mc.data.StateData;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;

class HeroResistanceTest {
    @Test
    void immunityWinsOverWeaknessAndIsNotShared() {
        var vulnerable = new StateData(1, "", 0, 0, 0, 0, false, 0, "", "", List.of(
                new StateData.Feature(13, 6, 2), new StateData.Feature(11, 6, 0)));
        var immune = new StateData(2, "", 0, 0, 0, 0, false, 0, "", "", List.of(
                new StateData.Feature(14, 6, 0)));
        assertEquals(0, Hero.stateRate(List.of(), List.of(vulnerable, immune), 6));
        assertEquals(2, Hero.stateRate(List.of(), List.of(vulnerable), 6));
        assertEquals(1, Hero.stateRate(List.of(), List.of(immune), 2));
        assertEquals(1, Hero.stateRate(null, 1));
    }

    @Test
    void knightKitRingsStaffAndHatta() throws IOException {
        var dir = Path.of(System.getProperty("bs2mc.gameDir", ""));
        assumeTrue(Files.isRegularFile(dir.resolve("Data/Armors.rvdata2")));
        var game = GameFiles.open(dir, null);
        var armor = (List<?>) game.loadData("Armors");
        var actors = (List<?>) game.loadData("Actors");
        var weapons = (List<?>) game.loadData("Weapons");
        var knight = List.of((RObject) actors.get(2), (RObject) armor.get(17),
                (RObject) armor.get(25), (RObject) armor.get(51));
        assertEquals(.28, Hero.stateRate(knight, List.of(), 13), 1e-9);
        assertEquals(.01, Hero.stateRate(knight, List.of(), 7));
        assertEquals(0, Hero.stateRate(List.of((RObject) armor.get(89)), List.of(), 2));
        assertEquals(0, Hero.stateRate(List.of((RObject) armor.get(90)), List.of(), 26));
        assertEquals(0, Hero.stateRate(List.of((RObject) weapons.get(475)), List.of(), 29));
        assertEquals(0, Hero.stateRate(List.of((RObject) weapons.get(469)), List.of(), 38));
        assertEquals(1, Hero.stateRate(List.of((RObject) armor.get(215), (RObject) actors.get(43)), List.of(), 28));
        assertEquals(0, Hero.stateRate(List.of((RObject) armor.get(215), (RObject) actors.get(44)), List.of(), 28));
    }
}
