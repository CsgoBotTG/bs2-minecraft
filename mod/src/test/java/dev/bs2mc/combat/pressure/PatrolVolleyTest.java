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
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

class PatrolVolleyTest {
    @Test
    void sixShotsHaveNoIntervalRoundingDrift() {
        assertArrayEquals(new int[]{0, 4, 7, 11, 14, 18}, IntStream.range(0, 6).map(PatrolVolley::offset).toArray());
    }

    @Test
    void realRepeatsAndRandomTargetsShareOneLineWithoutConvertingOtherAttacks() throws IOException {
        var path = Path.of(System.getProperty("bs2mc.gameDir", ""));
        assumeTrue(Files.isDirectory(path.resolve("Data")));
        var skills = SkillData.loadAll(GameFiles.open(path, null));
        for (int[] pair : List.of(new int[]{24, 4}, new int[]{29, 4}, new int[]{133, 2},
                new int[]{142, 3}, new int[]{204, 4}, new int[]{230, 4}, new int[]{419, 6})) {
            var s = skills.get(pair[0]);
            var plan = Moves.plan(s, Moves.style(s), false, .5);
            assertTrue(PatrolVolley.eligible(s, plan), "missing S" + s.id());
            assertEquals(pair[1], plan.hits());
            assertEquals(0, PatrolSeries.swings(s, plan));
        }
        for (int id : List.of(1, 65, 67, 70, 132, 210, 231, 259, 268, 372, 510, 782)) {
            var s = skills.get(id);
            assertFalse(PatrolVolley.eligible(s, Moves.plan(s, Moves.style(s), false, .5)), "unexpected S" + id);
        }
    }
}
