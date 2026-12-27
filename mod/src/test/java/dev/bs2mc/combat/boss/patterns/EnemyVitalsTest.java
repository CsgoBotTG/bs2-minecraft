package dev.bs2mc.combat.boss.patterns;

import dev.bs2mc.data.EnemyData;
import dev.bs2mc.data.GameFiles;
import dev.bs2mc.data.SkillData;
import dev.bs2mc.data.SkillData.Effect;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

class EnemyVitalsTest {
    private static SkillData skill(int type, int scope, String formula, double rate) {
        return new SkillData(900, "", type, formula, 0, 1, scope, 0, 5, "",
                List.of(new Effect(11, 1, rate, 0)));
    }

    @Test void recoveryIsAppliedPerHitBeforeCombiningAndHasOneBudget() {
        SkillData s = skill(0, 1, "a.atk * 4", -.05);
        assertTrue(EnemyVitals.takesHp(s));
        assertEquals(125, EnemyVitals.loss(s, 1030, .5, 5, 0));
        assertEquals(25, EnemyVitals.loss(s, 1030, .5, 2, 4));
        assertEquals(0, EnemyVitals.loss(s, 1030, .5, 1, 5));
        assertEquals(0, EnemyVitals.loss(s, 1030, 0, 5, 0));
    }

    @Test void separateFormulaExecutionRevivalAndSelfBuff() {
        assertFalse(EnemyVitals.takesHp(skill(1, 1, "a.atk * 4", -.30)));
        assertFalse(EnemyVitals.takesHp(skill(0, 1, "0", -.99)));
        assertFalse(EnemyVitals.takesHp(skill(1, 11, "0", -.1)));
        assertEquals(0, EnemyVitals.recovery(skill(3, 10, "", .5), 1000));
        assertEquals(0, EnemyVitals.recovery(skill(0, 11, "", .5), 1000));
        assertEquals(50, EnemyVitals.recovery(skill(3, 11, "a.mat * 12", .05), 1009));
        assertEquals(900, EnemyVitals.REST);
    }

    @Test void drainNeverExceedsActualLossOrLandedDamage() {
        assertEquals(50, EnemyVitals.drain(500, 1, 0, 20, 1000));
        assertEquals(0, EnemyVitals.drain(500, 2, 2, 20, 1000));
        assertEquals(0, EnemyVitals.drain(500, 2, 3, 20, 1000));
        assertEquals(100, EnemyVitals.drain(100, 20, 15, 20, 1000));
        assertEquals(100, EnemyVitals.drain(500, 20, 16, 40, 1000));
    }

    @Test void enemyTablesKeepFlaskDinahDeathAndTheaterScriptsSeparate() throws IOException {
        Path path = Path.of(System.getProperty("bs2mc.gameDir", ""));
        assumeTrue(Files.isDirectory(path.resolve("Data")));
        var game = GameFiles.open(path, null);
        var skills = SkillData.loadAll(game);
        var loss = new TreeSet<Integer>();
        var heals = new TreeSet<Integer>();
        for (var enemy : EnemyData.loadAll(game)) if (enemy != null) for (var action : enemy.actions()) {
            var s = skills.get(action.skillId());
            if (s == null) continue;
            if (EnemyVitals.takesHp(s)) loss.add(s.id());
            if (EnemyVitals.restoresHp(s)) heals.add(s.id());
        }
        assertEquals(Set.of(319,331,333,463,464,465,468,510,781,929,951,999), loss);
        assertEquals(Set.of(139,334,710,760,803), heals);
        assertEquals(0, EnemyVitals.recovery(skills.get(372), 1000));
        assertEquals(500, EnemyVitals.recovery(skills.get(139), 1000));
        assertEquals(300, EnemyVitals.loss(skills.get(463), 1000, 1, 1, 0));
    }

    @Test void flightAndSelfStunsRequireMatchingEffects() throws Exception {
        var path = Path.of(System.getProperty("bs2mc.gameDir", ""));
        org.junit.jupiter.api.Assumptions.assumeTrue(Files.isDirectory(path.resolve("Data")));
        var skills = SkillData.loadAll(GameFiles.open(path, null));
        for (int id : List.of(261, 282, 410, 453)) assertTrue(EnemyVitals.selfStun(skills.get(id)));
        assertFalse(EnemyVitals.selfStun(skills.get(280)));
        for (int id : List.of(195, 461))
            assertEquals(281, DelayedMove.resolve(id, skills.get(280), skills::get).impact().id());
        assertTrue(DelayedMove.resolve(184, skills.get(280), skills::get) == null);
    }
}
