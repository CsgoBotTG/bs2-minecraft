package dev.bs2mc.combat.boss.decision;

import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import dev.bs2mc.data.GameFiles;
import dev.bs2mc.data.RObject;
import dev.bs2mc.data.SkillData;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;

class ChargeWindowTest {
    @Test void interruptionAndUnrelatedStates() {
        for (int id : List.of(31, 32, 33, 34, 35, 36, 213))
            assertTrue(ChargeWindow.expires(id, null));
        for (int id : List.of(10, 30, 37, 42, 135, 212, 214))
            assertFalse(ChargeWindow.expires(id, null));
    }

    @Test void preparationSurvivesItsOwnCastOnly() throws Exception {
        Path root = Path.of(System.getProperty("bs2mc.gameDir", ""));
        assumeTrue(Files.isDirectory(root.resolve("Data")));
        var game = GameFiles.open(root, null);
        var skills = SkillData.loadAll(game);
        var states = (List<?>) game.loadData("States");
        for (int id : List.of(31, 32, 33, 34, 35, 36, 213)) {
            var state = (RObject) states.get(id);
            assertEquals(1, state.i("auto_removal_timing"));
            assertEquals(2, state.i("min_turns"));
            assertEquals(2, state.i("max_turns"));
            assertTrue(state.b("remove_by_restriction"));
        }
        for (int[] row : new int[][]{{52, 32, 53}, {519, 34, 520}, {777, 34, 778},
                {981, 31, 977}, {988, 213, 991}}) {
            assertFalse(ChargeWindow.expires(row[1], skills.get(row[0])));
            assertTrue(ChargeWindow.expires(row[1], skills.get(row[2])));
        }
    }
}
