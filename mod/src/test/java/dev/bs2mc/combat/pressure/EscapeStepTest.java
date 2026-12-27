package dev.bs2mc.combat.pressure;

import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import dev.bs2mc.data.EnemyData;
import dev.bs2mc.data.GameFiles;
import dev.bs2mc.data.SkillData;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;

class EscapeStepTest {
    @Test
    void rabbitsAndShardsDoNotPursueButMixedAttackersStillDo() throws IOException {
        var dir = Path.of(System.getProperty("bs2mc.gameDir", ""));
        assumeTrue(Files.isDirectory(dir.resolve("Data")));
        var db = GameFiles.open(dir, null);
        assertTrue(SkillData.loadAll(db).get(6).effects().stream().anyMatch(e -> e.code() == 41));
        var enemies = EnemyData.loadAll(db);
        for (int id : new int[]{78, 79, 80, 81, 82, 256, 257, 258, 259, 260, 399})
            assertTrue(EscapeStep.passive(enemies.get(id).actions()));
        for (int id : new int[]{1, 8, 103, 220, 383, 530})
            assertFalse(EscapeStep.passive(enemies.get(id).actions()));
    }

    @Test
    void tryBothSidesThenTheStraightLaneWithinThreeBlocks() {
        var actor = new GroupApproach.Member(2, 2, 0);
        var left = EscapeStep.destination(actor, 0);
        var right = EscapeStep.destination(actor, 1);
        assertEquals(-left.z(), right.z(), .001);
        assertTrue(left.x() > 2 && Math.hypot(left.x() - 2, left.z()) <= 3);
        assertEquals(new GroupApproach.Slot(5, 0), EscapeStep.destination(actor, 2));
        assertNull(EscapeStep.destination(new GroupApproach.Member(7, 7, 0), 1));
    }
}
