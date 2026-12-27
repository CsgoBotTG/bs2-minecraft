package dev.bs2mc.combat.boss.decision;

import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import dev.bs2mc.data.EnemyData;
import dev.bs2mc.data.EnemyData.Action;
import dev.bs2mc.data.GameFiles;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

class BossDecisionTest {
    @Test void exactAndPeriodicTurns() {
        var once = new Action(1, 5, 1, 2, 0);
        assertTrue(BossDecision.onTurn(once, 2, Set.of()));
        assertFalse(BossDecision.onTurn(once, 3, Set.of()));
        var every = new Action(2, 5, 1, 0, 3);
        assertFalse(BossDecision.onTurn(every, 0, Set.of()));
        assertTrue(BossDecision.onTurn(every, 3, Set.of()));
    }

    @Test void pendingMustStillBeInTheWeightedPool() {
        var actions = List.of(new Action(59, 5, 0, 0, 0), new Action(53, 9, 6, 24, 0));
        var charged = BossDecision.pool(actions, 1, Set.of(), 1, id -> id == 24);
        assertFalse(BossDecision.retain(charged, 59));
        assertTrue(BossDecision.retain(charged, 53));
        assertFalse(BossDecision.retain(BossDecision.pool(actions, 1, Set.of(), 1, id -> false), 53));
        assertTrue(BossDecision.retain(List.of(), 1));
    }

    private List<Integer> ids(EnemyData enemy, int turn, double hp, Integer... states) {
        return BossDecision.pool(enemy.actions(), turn, Set.of(states), hp, id -> false)
                .stream().map(Action::skillId).toList();
    }

    @Test void actualCyclesAndForms() throws Exception {
        Path root = Path.of(System.getProperty("bs2mc.gameDir", ""));
        assumeTrue(Files.isDirectory(root.resolve("Data")));
        var enemies = EnemyData.loadAll(GameFiles.open(root, null));
        for (int id : List.of(268, 269)) {
            var e = enemies.get(id);
            assertEquals(List.of(12), ids(e, 3, 1));
            assertEquals(List.of(520), ids(e, 3, 1, 34));
            assertEquals(List.of(518), ids(e, 7, 1));
        }
        var boss = enemies.get(489);
        int[] cycle = {772, 773, 774, 775, 776, 777, 773, 772};
        for (int i = 0; i < cycle.length; i++) assertEquals(List.of(cycle[i]), ids(boss, i + 1, 1));
        assertEquals(List.of(778), ids(boss, 7, 1, 34));
        for (int id : List.of(556, 557, 565)) {
            assertEquals(List.of(979, 983), ids(enemies.get(id), 2, 1));
            assertEquals(List.of(977), ids(enemies.get(id), 2, 1, 31));
        }
        for (int id : List.of(558, 564)) {
            var e = enemies.get(id);
            assertEquals(List.of(988), ids(e, 3, .501));
            assertEquals(List.of(991), ids(e, 3, .5));
            assertEquals(List.of(991), ids(e, 3, 1, 213));
            assertEquals(List.of(991, 991), ids(e, 3, .5, 213));
        }
        assertEquals(List.of(21, 2, 12), ids(enemies.get(271), 4, .5));
        assertEquals(List.of(431), ids(enemies.get(560), 5, 1));
        assertEquals(List.of(431), ids(enemies.get(561), 5, 1));
        assertTrue(ids(enemies.get(568), 12, 1).isEmpty());
    }
}
