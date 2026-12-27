package dev.bs2mc.rpg;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import dev.bs2mc.data.GameFiles;
import dev.bs2mc.data.RObject;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;

class HeroFlaskTest {
    @Test
    void noSourceAndHealingBlocked() {
        assertEquals(1, Hero.pharmacology(null));
        assertEquals(0, Hero.itemRecovery(List.of(), 0));
        assertEquals(.8, Hero.itemRecovery(List.of(), .8));
    }

    @Test
    void flaskHealingAndCureWithRingsAndNod() throws IOException {
        var dir = Path.of(System.getProperty("bs2mc.gameDir", ""));
        assumeTrue(Files.isRegularFile(dir.resolve("Data/Items.rvdata2")));
        var game = GameFiles.open(dir, null);
        var armor = (List<?>) game.loadData("Armors");
        var nod = (RObject) ((List<?>) game.loadData("Actors")).get(17);
        var flask = (RObject) ((List<?>) game.loadData("Items")).get(1);
        var effects = flask.list("effects").stream().map(RObject.class::cast).toList();
        double hp = effects.stream().filter(e -> e.i("code") == 11).mapToDouble(e -> e.d("value1")).sum();
        assertEquals(.5, hp);
        assertTrue(effects.stream().anyMatch(e -> e.i("code") == 22 && e.i("data_id") == 61 && e.d("value1") == 1));
        var red = (RObject) armor.get(140);
        var toto = (RObject) armor.get(124);
        assertEquals(.25, hp * Hero.itemRecovery(List.of(red), 1));
        assertEquals(1, hp * Hero.itemRecovery(List.of(toto), 1));
        assertEquals(.5, hp * Hero.itemRecovery(List.of(red, nod), 1));
        assertEquals(1, hp * Hero.itemRecovery(List.of(red, nod, toto), 1));
        // REC has already been included by Skills.recoveryRate. Never count ring 111 twice.
        assertEquals(1, hp * Hero.itemRecovery(List.of((RObject) armor.get(111)), 2));
        assertEquals(0, hp * Hero.itemRecovery(List.of(nod, toto), 0));
    }
}
