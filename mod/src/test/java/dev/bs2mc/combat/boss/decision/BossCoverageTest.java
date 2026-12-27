package dev.bs2mc.combat.boss.decision;

import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import dev.bs2mc.data.EnemyData;
import dev.bs2mc.data.GameFiles;
import dev.bs2mc.data.SkillData;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.Test;

class BossCoverageTest {
    @Test void emptySlotsWithNoStatesOrSwitchesAreExplicit() throws Exception {
        var root = Path.of(System.getProperty("bs2mc.gameDir", ""));
        assumeTrue(Files.isDirectory(root.resolve("Data")));
        var files = GameFiles.open(root, null);
        var skills = SkillData.loadAll(files);
        var empty = new HashSet<String>();
        int actions = 0;
        for (var enemy : EnemyData.loadAll(files)) {
            if (enemy == null || enemy.actions().isEmpty()) continue;
            for (var action : enemy.actions()) {
                actions++;
                assertNotNull(skills.get(action.skillId()));
                assertTrue(Set.of(0, 1, 2, 4, 6).contains(action.conditionType()));
            }
            for (int turn = 1; turn <= 12; turn++) {
                for (double hp : new double[]{1, .7, .5, .3, .01}) {
                    var pool = BossDecision.pool(enemy.actions(), turn, Set.of(), hp, id -> false);
                    if (pool.isEmpty()) empty.add(enemy.id() + "/" + turn);
                }
            }
        }
        assertEquals(1887, actions);
        assertEquals(Set.of("286/2", "286/5", "286/8", "286/11", "568/12"), empty);
    }
}
