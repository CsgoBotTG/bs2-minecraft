package dev.bs2mc.combat.pressure;

import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import dev.bs2mc.data.EnemyData;
import dev.bs2mc.data.EnemyData.Action;
import dev.bs2mc.data.GameFiles;
import dev.bs2mc.data.SkillData;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

class EnemyFlaskTest {
    @Test
    void bottleNeverBecomesTheOnlyChoice() {
        var bottle = new Action(372, 9, 0, 0, 0);
        var attack = new Action(1, 4, 0, 0, 0);
        assertTrue(pool(List.of(bottle), .3, false).isEmpty());
        assertEquals(List.of(1), pool(List.of(bottle, attack), .3, false));
    }

    @Test
    void gentlemanAndKnightRespectTheirOwnThresholdAndCanOnlyDrinkOnce() throws IOException {
        var path = Path.of(System.getProperty("bs2mc.gameDir", ""));
        assumeTrue(Files.isDirectory(path.resolve("Data")));
        var game = GameFiles.open(path, null);
        var enemies = EnemyData.loadAll(game);
        var skills = SkillData.loadAll(game);
        assertEquals(200, EnemyFlask.recovery(skills.get(372), 1000), .0001);
        var gentleman = enemies.get(13).actions();
        assertEquals(List.of(58), pool(gentleman, .51, false));
        assertEquals(List.of(58, 372), pool(gentleman, .5, false));
        assertEquals(List.of(58), pool(gentleman, .1, true));
        var knight = enemies.get(217).actions();
        assertFalse(pool(knight, .21, false).contains(372));
        assertTrue(pool(knight, .2, false).contains(372));
        for (var e : enemies) if (e != null) {
            assertFalse(pool(e.actions(), .1, true).contains(372), "E" + e.id());
            assertFalse(pool(e.actions(), .51, false).contains(372), "E" + e.id());
        }
    }

    private static List<Integer> pool(List<Action> actions, double hp, boolean used) {
        return EnemyFlask.pool(actions, 1, Set.of(), hp, s -> false, used).stream().map(Action::skillId).toList();
    }
}
