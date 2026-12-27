package dev.bs2mc.combat.pressure;

import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import dev.bs2mc.combat.Moves;
import dev.bs2mc.data.GameFiles;
import dev.bs2mc.data.SkillData;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;

class PatrolSeriesTest {
    @Test
    void separateBitesPecksAndSlashesWithoutMultiplyingDamage() throws IOException {
        var path = Path.of(System.getProperty("bs2mc.gameDir", ""));
        assumeTrue(Files.isDirectory(path.resolve("Data")));
        var skills = SkillData.loadAll(GameFiles.open(path, null));
        assertEquals(2, swings(skills.get(65)));
        assertEquals(3, swings(skills.get(70)));
        assertEquals(2, swings(skills.get(59)));
        assertEquals(2, swings(skills.get(67)));
        assertTrue(PatrolSeries.spread(skills.get(67)));
        assertTrue(PatrolSeries.spread(skills.get(59)));
        assertFalse(PatrolSeries.spread(skills.get(65)));
        assertFalse(PatrolSeries.spread(skills.get(70)));
        for (int id : List.of(58, 55, 61, 372, 57)) assertEquals(0, swings(skills.get(id)));
        for (var skill : skills) {
            if (skill == null || swings(skill) == 0) continue;
            var plan = Moves.plan(skill, Moves.style(skill), false, .5);
            assertEquals(Moves.hits(skill), swings(skill));
            assertFalse(Moves.canChain(plan, false, plan.radius() + .6, .5));
        }
    }

    @Test
    void spreadAcrossDistinctPlayersThenWrapOrContinueAlone() {
        assertEquals(8, PatrolSeries.next(3, new int[]{19, 8, 3}));
        assertEquals(19, PatrolSeries.next(8, new int[]{3, 19, 8}));
        assertEquals(3, PatrolSeries.next(19, new int[]{8, 19, 3}));
        assertEquals(3, PatrolSeries.next(8, new int[]{3}));
        assertEquals(3, PatrolSeries.next(3, new int[]{3}));
    }

    private static int swings(SkillData skill) {
        return PatrolSeries.swings(skill, Moves.plan(skill, Moves.style(skill), false, .5));
    }
}
