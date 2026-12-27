package dev.bs2mc.combat.boss.patterns;

import dev.bs2mc.combat.Moves;
import dev.bs2mc.data.GameFiles;
import dev.bs2mc.data.SkillData;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

class BossAdvanceTest {
    @Test void cannotCatchSomeoneWhoEscapedOrWalkIntoAMeleeTarget() {
        for (double body : new double[]{.3, .8, 2.5}) {
            double reach = body + 3.6;
            assertEquals(0, BossAdvance.step(body + 1, body, reach, .225));
            assertEquals(.15, BossAdvance.step(body + 1.35, body, reach, .225), 1e-6);
            assertEquals(.5, BossAdvance.step(reach, body, reach, .225));
            assertEquals(0, BossAdvance.step(reach + .3, body, reach, .225));
        }
    }

    @Test void onlyPhysicalFlurriesAdvance() throws IOException {
        Path dir = Path.of(System.getProperty("bs2mc.gameDir", ""));
        assumeTrue(Files.isDirectory(dir.resolve("Data")));
        var skills = SkillData.loadAll(GameFiles.open(dir, null));
        for (int id : new int[]{65,377,378,379,173,680,681,682,700}) {
            var s = skills.get(id);
            var p = Moves.plan(s, Moves.style(s), true, .6);
            assertTrue(BossAdvance.available(130, s, p), "S"+id);
            for (int early : new int[]{184,185,268,269}) assertFalse(BossAdvance.available(early, s, p));
        }
        for (int id : new int[]{1,24,144,268,525,718,933,936}) {
            var s = skills.get(id);
            assertFalse(BossAdvance.available(568,s,Moves.plan(s, Moves.style(s),true,.6)), "S"+id);
        }
    }
}
