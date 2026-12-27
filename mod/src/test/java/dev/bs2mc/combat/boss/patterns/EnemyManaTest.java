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

class EnemyManaTest {
    @Test void formulaUsesMagicAndGuardWithNoRecoveryMultiplier() {
        var skill = new SkillData(50, "", 6, "20 + a.mat - b.mdf * 0.5", 20, 2, 1, 0, 1, "");
        int[] user = {100,100,2,2,40,10,1,1}, target = {200,120,2,2,40,20,1,1};
        assertEquals(50, EnemyMana.base(skill,user,target,.5));
        assertEquals(40, EnemyMana.base(skill,user,target,0));
        assertEquals(60, EnemyMana.base(skill,user,target,1));
        assertEquals(25, EnemyMana.loss(skill,120,120,.1,50,.5,1,0));
        assertEquals(7, EnemyMana.loss(skill,7,120,.1,50,.5,1,0));
        assertEquals(0, EnemyMana.loss(skill,90,120,1,50,0,1,0));
        assertEquals(0, EnemyMana.loss(skill,90,0,1,50,1,1,0));
    }

    @Test void negativeRecoveryHasSeparateScalingAndBoundedContacts() {
        var skill = new SkillData(548,"",1,"a.atk * 10",0,0,2,0,4,"",List.of(
                new Effect(11,1,-.10,0), new Effect(12,1,-.15,0)));
        assertEquals(0, EnemyMana.base(skill,new int[8],new int[8],.5));
        assertEquals(60, EnemyMana.loss(skill,200,200,.5,500,1,4,0));
        assertEquals(15, EnemyMana.loss(skill,200,200,.5,500,1,4,3));
        assertEquals(0, EnemyMana.loss(skill,200,200,.5,500,1,1,4));
        assertEquals(0, EnemyMana.loss(skill,200,200,0,500,1,4,0));
        assertFalse(EnemyMana.affects(new SkillData(1,"",1,"a.atk",0,1,1,0,1,"")));
    }

    @Test void realEnemyActionsAndDrainNeverTakeMoreThanAvailable() throws IOException {
        Path path = Path.of(System.getProperty("bs2mc.gameDir", ""));
        assumeTrue(Files.isDirectory(path.resolve("Data")));
        var game = GameFiles.open(path, null);
        var skills = SkillData.loadAll(game);
        var covered = new TreeSet<Integer>();
        var formula = new TreeSet<Integer>();
        for (var e : EnemyData.loadAll(game)) if (e != null) for (var action : e.actions()) {
            var s = skills.get(action.skillId());
            if (s == null || !EnemyMana.affects(s)) continue;
            covered.add(s.id());
            if (EnemyMana.formula(s)) formula.add(s.id());
            assertTrue(s.scope() >= 1 && s.scope() <= 6);
        }
        assertEquals(Set.of(27,50,232,259,389,390,454), formula);
        assertEquals(Set.of(27,50,232,259,389,390,454,121,331,374,376,544,545,548,784,894,943), covered);
        var drain = skills.get(454);
        assertEquals(90000, EnemyMana.base(drain,new int[8],new int[8],.5));
        assertEquals(30, EnemyMana.loss(drain,30,100,1,90000,1,1,0));
    }
}
