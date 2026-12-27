package dev.bs2mc.combat.pressure;

import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import dev.bs2mc.combat.boss.decision.BossDecision;
import dev.bs2mc.data.EnemyData;
import dev.bs2mc.data.EnemyData.Action;
import dev.bs2mc.data.GameFiles;
import dev.bs2mc.data.SkillData;
import dev.bs2mc.data.StateData;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

class PatrolActionsTest {
    @Test
    void ignoreUnknownSkillsImpossibleTurnsAndUnsupportedConditions() {
        for (var a : List.of(new Action(77, 9, 0, 0, 0), new Action(1, 9, 1, 0, 0),
                new Action(1, 9, 1, 2, -1), new Action(1, 9, 2, .9, .3), new Action(1, 9, 4, 98, 0),
                new Action(1, 9, 5, 4, 0)))
            assertFalse(PatrolActions.valid(a, s -> s == 1, st -> st == 31));
        assertTrue(PatrolActions.valid(new Action(1, 9, 1, 1, 0), s -> true, st -> true));
        assertTrue(PatrolActions.valid(new Action(1, 9, 1, 0, 2), s -> true, st -> true));
    }

    @Test
    void chargesSoldierGuillotineAndMimicFollowTheirOwnTables() throws IOException {
        var path = Path.of(System.getProperty("bs2mc.gameDir", ""));
        assumeTrue(Files.isDirectory(path.resolve("Data")));
        var game = GameFiles.open(path, null);
        var enemies = EnemyData.loadAll(game);
        var skills = SkillData.loadAll(game);
        var states = StateData.loadAll(game);
        for (var enemy : enemies) if (enemy != null) for (var action : enemy.actions())
            assertTrue(PatrolActions.valid(action, id -> id < skills.size() && skills.get(id) != null,
                    id -> id < states.size() && states.get(id) != null), "E" + enemy.id() + " " + action);

        assertEquals(List.of(2, 54), pool(enemies.get(3), 1, Set.of()));
        assertEquals(List.of(55), pool(enemies.get(3), 2, Set.of(31)));
        assertEquals(List.of(58, 68), pool(enemies.get(12), 1, Set.of()));
        assertEquals(List.of(69), pool(enemies.get(12), 2, Set.of(31)));
        for (int turn = 1; turn <= 8; turn++) {
            assertEquals(List.of(turn % 2 == 1 ? 7 : 60), pool(enemies.get(8), turn, Set.of()));
            assertEquals(List.of(turn % 4 == 0 ? 218 : 219), pool(enemies.get(38), turn, Set.of()));
        }
        assertEquals(List.of(63), pool(enemies.get(410), 5, Set.of()));
        assertEquals(List.of(216), pool(enemies.get(410), 6, Set.of(32)));
        assertEquals(List.of(223), pool(enemies.get(410), 6, Set.of()));
        assertEquals(List.of(819), pool(enemies.get(526), 1, Set.of()));
        assertFalse(pool(enemies.get(526), 2, Set.of()).contains(819));
    }

    private static List<Integer> pool(EnemyData enemy, int turn, Set<Integer> states) {
        return BossDecision.pool(enemy.actions(), turn, states, 1, s -> false).stream().map(Action::skillId).toList();
    }
}
