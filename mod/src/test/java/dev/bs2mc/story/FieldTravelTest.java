package dev.bs2mc.story;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class FieldTravelTest implements Interpreter.Host {
    private final StoryState state = new StoryState();
    private boolean escaping;
    private int battles, transfers, destination;

    @BeforeEach void game() {
        Assumptions.assumeTrue(Files.isDirectory(Path.of(System.getProperty("bs2mc.gameDir", ""), "Data")));
    }

    public StoryState state() { return state; }
    public void message(String face, int index, int pos, String text, List<String> choices, int cancel) {
        fail("unexpected dialogue");
    }
    public void transfer(int map, int x, int y, int dir) {
        transfers++;
        destination = map;
    }
    public Interpreter.Battle battle(int troop, boolean canEscape, boolean canLose, boolean boss, int map, int event) {
        assertTrue(canEscape && canLose && !boss);
        battles++;
        return () -> escaping ? 1 : -1;
    }
    public void battleOver(int result) {
        assertEquals(1, result);
        state.finishBattle(result);
    }

    @Test void restoredRollsCanLeaveWithoutPickingAnotherTroop() {
        state.setSw(31, true);
        for (int[] row : new int[][] {{35,2,2}, {33,25,5}, {61,28,11}, {8,11,6}, {322,14,8}, {326,2,4}}) {
            int map = row[0], id = row[1], count = row[2];
            var event = StoryData.event(map, id);
            var page = state.page(map, event);
            assertTrue(PatrolGroup.soloExit(map, id, page), map + "/" + id);
            assertFalse(PatrolGroup.accepts(map, id, page));
            assertFalse(PatrolGroup.strikeable(map, id, page));
            assertFalse(PatrolGroup.soloExit(map, id + 1, page));
            var list = page.list();
            for (int roll = 0; roll < count; roll++) {
                int at = 3 + 14 * roll;
                var cursor = new BattleCheckpoint.Cursor(at, BattleCheckpoint.Cursor.layout(list), Map.of(0, 1), Map.of());
                var saved = new BattleCheckpoint(map, map, id, event.pages().indexOf(page), list.get(at).i(1),
                        List.of(cursor), -1, 0, List.of(), List.of(), List.of());
                assertTrue(EscapeDoor.matches(page, saved));
                state.setBattle(saved);
                var run = Interpreter.resumeBattle(this, saved, saved.root());
                assertNotNull(run);
                battles = 0;
                escaping = false;
                run.tick();
                assertTrue(run.fighting());
                state.setVar(4, count);
                escaping = true;
                run.tick();
                assertFalse(run.running(), run::where);
                assertEquals(1, battles);
                assertTrue(state.self(map, id, "B"));
                assertFalse(state.self(map, id, "D"));
                state.setSelf(map, id, "B", false);
            }
        }
    }

    @Test void crossingsKeepTheOriginalResetAndDoorSequence() {
        for (int[] row : new int[][] {{11,14,13}, {30,11,95}, {102,3,103}, {103,28,95}, {168,12,169},
                {31,26,105}, {119,5,118}, {150,2,9}, {312,11,310}, {321,3,322}, {353,55,377}}) {
            int map = row[0], id = row[1], dest = row[2];
            var page = state.page(map, StoryData.event(map, id));
            assertEquals(dest, EscapeDoor.exit(map, id, page, false), map + "/" + id);
            transfers = 0;
            var run = new Interpreter(this, map, id, page.list());
            for (int tick = 0; tick < 300 && run.running(); tick++) run.tick();
            assertFalse(run.running(), run::where);
            assertEquals(1, transfers);
            assertEquals(dest, destination);
        }
    }

    @Test void closedPagesAndStoryBranchesStayExclusive() {
        var door = StoryData.event(312, 12);
        assertEquals(0, EscapeDoor.exit(312, 12, state.page(312, door), false));
        state.setSelf(312, 12, "C", true);
        assertEquals(323, EscapeDoor.exit(312, 12, state.page(312, door), false));
        assertTrue(state.self(312, 12, "C"));
        for (int[] row : new int[][] {{51,33}, {52,22}, {2,60}, {5,21}, {6,3}, {85,2}, {175,6}})
            for (var page : StoryData.event(row[0], row[1]).pages())
                assertEquals(0, EscapeDoor.exit(row[0], row[1], page, true));
    }
}
