package dev.bs2mc.combat.boss.decision;

import dev.bs2mc.combat.BossMoves;
import dev.bs2mc.combat.BossMoves.Family;
import dev.bs2mc.data.GameFiles;
import dev.bs2mc.data.SkillData;
import java.nio.file.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

class MoveRecoveryTest {
    @Test void jacksSpinAndExecutionMustKeepTheirShapes() throws Exception {
        var path = Path.of(System.getProperty("bs2mc.gameDir", ""));
        assumeTrue(Files.isDirectory(path.resolve("Data")));
        var skills = SkillData.loadAll(GameFiles.open(path, null));
        for (int id : new int[]{380, 381, 983}) {
            var s = skills.get(id);
            assertTrue(MoveRecovery.preserve(BossMoves.family(s), s), "S" + id);
        }
        assertFalse(MoveRecovery.preserve(null, skills.get(1)));
        assertFalse(MoveRecovery.preserve(Family.SWEEP, skills.get(1)));
    }
}
