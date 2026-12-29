package dev.bs2mc.combat;

import dev.bs2mc.data.EnemyData;
import dev.bs2mc.data.GameFiles;
import dev.bs2mc.data.SkillData;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class BossOpeningAimTest {
    @Test void onlySelectedBossesCloseAtRangeAndEaseOffBeforeTheBlow() {
        for (int id : new int[]{184, 185, 194, 195, 198, 199}) {
            double base = id <= 185 ? .22 : .32;
            assertEquals(1, Moves.closingSpeed(id, 6, base, 1.6));
            double far = Moves.closingSpeed(id, 11, base, 1.6);
            assertTrue(far > 1);
            assertTrue(Math.pow(base * far, 2) <= .098 * 1.6 * .85 + 1e-8);
            assertEquals((1 + far) * .5, Moves.closingSpeed(id, 8.5, base, 1.6), 1e-8);
            assertEquals(far, Moves.closingSpeed(id, 30, base, 1.6));
            assertEquals(1, Moves.closingSpeed(id, 30, .4, 1.6));
        }
        for (int id : new int[]{1, 5, 268, 269, 489})
            assertEquals(1, Moves.closingSpeed(id, 20, .22, 1.6));
    }

    @Test void limitedOpeningTurnLeavesElevenTicksAfterCommit() {
        var p = Moves.plan(Moves.PLAIN_ATTACK, Moves.Style.MELEE, true, .6);
        for (int id : new int[]{184, 185, 194, 195, 489}) for (int side : new int[]{1, -1}) {
            double aim = 3.1;
            for (int t = 21; t > 11; t--) {
                double next = Moves.bossOpeningAim(p, id, 0, t / 20., 3.1, aim, 3.1 + side);
                assertTrue(Math.abs(next - aim) <= .075001);
                aim = next;
            }
            assertEquals(id <= 185 ? .32 : id == 489 ? .4 : .5, (aim - 3.1) * side, 1e-8);
            for (int t = 11; t >= 0; t--)
                assertEquals(aim, Moves.bossOpeningAim(p, id, 0, t / 20., 3.1, aim, 3.1 - side));
            assertEquals(aim, Moves.bossOpeningAim(p, id, 1, 1, 3.1, aim, 0));
            assertEquals(aim, Moves.bossOpeningAim(p.asExecution(), id, 0, 1, 3.1, aim, 0));
        }
        assertEquals(0, Moves.bossOpeningAim(p, 268, 0, 1, 0, 0, 1));
    }

    @Test void actualOpenersAreEligibleAndRepeatSwingsStayLocked() throws IOException {
        var dir = Path.of(System.getProperty("bs2mc.gameDir", ""));
        org.junit.jupiter.api.Assumptions.assumeTrue(Files.isDirectory(dir.resolve("Data")));
        var files = GameFiles.open(dir, null);
        var enemies = EnemyData.loadAll(files);
        var skills = SkillData.loadAll(files);
        for (int[] pair : new int[][]{{184,164}, {185,1}, {194,85}, {195,269}, {489,772}, {184,59}, {268,521}}) {
            assertTrue(enemies.get(pair[0]).actions().stream().anyMatch(a -> a.skillId() == pair[1]));
            var skill = skills.get(pair[1]);
            var p = Moves.plan(skill, Moves.style(skill), true, .7);
            assertEquals(pair[1] == 59 || pair[1] == 521 ? 0 : .075,
                    Moves.bossOpeningAim(p, pair[0], 0, 1, 0, 0, 1), 1e-8);
        }
    }
}
