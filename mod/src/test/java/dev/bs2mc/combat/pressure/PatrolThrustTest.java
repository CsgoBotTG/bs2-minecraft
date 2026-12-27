package dev.bs2mc.combat.pressure;

import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import dev.bs2mc.combat.AttackZone;
import dev.bs2mc.combat.Moves;
import dev.bs2mc.data.GameFiles;
import dev.bs2mc.data.SkillData;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;

class PatrolThrustTest {
    @Test
    void singleTargetPiercingSkillsLeaveTheSidesClearAndKeepTheGuardRule() throws IOException {
        var dir = Path.of(System.getProperty("bs2mc.gameDir", ""));
        assumeTrue(Files.isDirectory(dir.resolve("Data")));
        var skills = SkillData.loadAll(GameFiles.open(dir, null));
        for (int id : new int[]{66, 71, 117, 215, 217, 267, 330, 568, 676, 703, 711, 927, 976}) {
            var s = skills.get(id);
            var style = Moves.style(s);
            var old = Moves.plan(s, style, false, .4);
            var plan = PatrolThrust.plan(s, style, false, .4, old);
            assertEquals(AttackZone.Shape.LINE, plan.shape(), "S" + id);
            assertEquals(old.hits(), plan.hits());
            assertTrue(plan.blockable() && plan.certain() && plan.shot());
            assertFalse(ShotLane.tracks(plan, Moves.SHOT_LOCK, true));
            var zone = AttackZone.line(0, 0, 0, plan.radius(), plan.width());
            assertTrue(zone.contains(2, 0, .3));
            assertFalse(zone.contains(-1, 0, .3));
            assertFalse(zone.contains(2, 1.2, .3));
            var boss = Moves.plan(s, style, true, .4);
            assertSame(boss, PatrolThrust.plan(s, style, true, .4, boss));
        }
        for (int id : new int[]{1, 55, 58, 65, 70, 231, 399, 782}) {
            var s = skills.get(id);
            var old = Moves.plan(s, Moves.style(s), false, .4);
            assertSame(old, PatrolThrust.plan(s, Moves.style(s), false, .4, old));
        }
    }
}
