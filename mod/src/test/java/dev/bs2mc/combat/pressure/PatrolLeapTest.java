package dev.bs2mc.combat.pressure;

import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import dev.bs2mc.combat.AttackZone;
import dev.bs2mc.combat.Moves;
import dev.bs2mc.data.EnemyData;
import dev.bs2mc.data.GameFiles;
import dev.bs2mc.data.SkillData;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;

class PatrolLeapTest {
    @Test
    void aLeaperUsesOneLockedDodgeableLineInsteadOfTheGenericSureHitCircle() throws IOException {
        var path = Path.of(System.getProperty("bs2mc.gameDir", ""));
        assumeTrue(Files.isDirectory(path.resolve("Data")));
        var game = GameFiles.open(path, null);
        var enemies = EnemyData.loadAll(game);
        var skills = SkillData.loadAll(game);
        for (int id : new int[]{58, 62, 125, 317, 443}) {
            assertEquals(1, enemies.get(id).actions().size());
            assertEquals(PatrolLeap.SKILL, enemies.get(id).actions().getFirst().skillId());
        }
        var skill = skills.get(PatrolLeap.SKILL);
        assertEquals(AttackZone.Shape.CIRCLE, Moves.plan(skill, Moves.style(skill), false, .4).shape());
        var plan = PatrolLeap.plan(.4);
        assertEquals(AttackZone.Shape.LINE, plan.shape());
        assertEquals(6, plan.radius());
        assertTrue(plan.blockable());
        assertFalse(plan.certain() || plan.shot() || plan.follow());
        var zone = AttackZone.line(0, 0, 0, plan.radius(), plan.width());
        assertTrue(zone.contains(4, 0, .3));
        assertFalse(zone.contains(4, 1.2, .3));
        assertFalse(zone.contains(-2, 0, .3));
    }
}
