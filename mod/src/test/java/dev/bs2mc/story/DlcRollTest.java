package dev.bs2mc.story;

import static org.junit.jupiter.api.Assertions.*;

import dev.bs2mc.data.RObject;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;

class DlcRollTest implements Interpreter.Host {
    private final StoryState state = new StoryState();
    private int battles, restored;
    private boolean finished;
    private Object tail;

    public StoryState state() { return state; }
    public void message(String face, int index, int pos, String text, List<String> choices, int cancel) {
        fail("unexpected message");
    }
    public void transfer(int map, int x, int y, int dir) { fail("unexpected transfer"); }
    public Interpreter.Battle battle(int troop, boolean escape, boolean lose, boolean boss, int map, int id) {
        assertTrue(escape && lose && boss, "changed fight classification");
        battles++;
        return () -> finished ? 0 : -1;
    }
    public void battleOver(int result) {
        assertEquals(0, result);
        state.finishBattle(result);
    }
    public void audio(String kind, RObject file, int fade) {
        assertEquals("battle", kind);
        assertSame(tail, file);
        restored++;
    }

    @Test void completedDlcRollRunsItsCleanupExactlyOnceWhenV4Changes() {
        Assumptions.assumeTrue(Files.isDirectory(Path.of(System.getProperty("bs2mc.gameDir", ""), "Data")));
        for (int[] row : new int[][] {{332,19}, {336,53}, {340,29}, {347,79}, {349,49}}) {
            int map = row[0], id = row[1];
            var page = StoryData.event(map, id).pages().getFirst();
            var list = page.list();
            tail = list.get(list.size() - 2).params().getFirst();
            assertFalse(EscapeDoor.rolled(map, id, list));
            assertFalse(PatrolGroup.soloExit(map, id, page));
            var cursor = new BattleCheckpoint.Cursor(4, BattleCheckpoint.Cursor.layout(list), Map.of(0, 1), Map.of());
            var saved = new BattleCheckpoint(map, map, id, 0, list.get(4).i(1),
                    List.of(cursor), -1, 0, List.of(), List.of(), List.of());
            state.setBattle(saved);
            state.setVar(4, 1);
            var run = Interpreter.resumeBattle(this, saved, saved.root());
            assertNotNull(run);
            battles = restored = 0;
            finished = false;
            run.tick();
            state.setVar(4, 2);
            finished = true;
            run.tick();
            assertEquals(1, battles, map + "/" + id + " rolled again");
            assertFalse(run.running(), run::where);
            assertEquals(1, restored);
            assertTrue(state.self(map, id, "D"));
            assertFalse(state.self(map, id, "B"));
        }
    }
}
