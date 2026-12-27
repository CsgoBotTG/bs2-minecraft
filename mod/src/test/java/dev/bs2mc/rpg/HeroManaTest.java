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

class HeroManaTest {
    private static StateData status(double rate) {
        return new StateData(15, "", 0, 0, 0, 0, false, 0, "", "", List.of(
                new StateData.Feature(22, 8, rate), new StateData.Feature(22, 7, .5),
                new StateData.Feature(23, 8, .5)));
    }

    @Test
    void sumBeforeTruncationAndNoHpCrossover() {
        assertEquals(0, Hero.manaTurn(200, List.of(), List.of()));
        assertEquals(1, Hero.manaTurn(11, List.of(), List.of(status(.06), status(.06))));
        assertEquals(-1, Hero.manaTurn(19, List.of(), List.of(status(-.1))));
        assertEquals(0, Hero.manaTurn(0, List.of(), List.of(status(.5))));
    }

    @Test
    void staffCovenantRingAndCurse() throws IOException {
        var dir = Path.of(System.getProperty("bs2mc.gameDir", ""));
        assumeTrue(Files.isRegularFile(dir.resolve("Data/Armors.rvdata2")));
        var game = GameFiles.open(dir, null);
        var ring = (RObject) ((List<?>) game.loadData("Armors")).get(95);
        var pact = (RObject) ((List<?>) game.loadData("Actors")).get(72);
        var weapons = (List<?>) game.loadData("Weapons");
        var rod = (RObject) weapons.get(427);
        var mace = (RObject) weapons.get(210);
        assertEquals(120, Hero.manaTurn(200, List.of(rod, ring, pact), List.of()));
        assertEquals(0, Hero.manaTurn(200, List.of(mace), List.of()));
        assertEquals(0, Hero.manaTurn(200, List.of(rod), List.of(status(-.5))));
        assertEquals(-10, Hero.manaTurn(200, List.of(ring), List.of(status(-.1))));
    }
}
