package dev.bs2mc.story;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Assumptions;

class Walk2Keys5ATest implements Interpreter.Host {
    private final StoryState state = new StoryState();
    private final List<Integer> transfers = new ArrayList<>();
    private int used;

    public StoryState state() { return state; }
    public void message(String face, int index, int pos, String text, List<String> choices, int cancel) {}
    public void transfer(int map, int x, int y, int dir) { transfers.add(map); }
    public void itemUsed(int id, int count) {
        assertEquals(47, id);
        used += count;
    }

    private void visit(int map, int id, int page) {
        var door = StoryData.event(map, id);
        var selected = state.page(map, door);
        assertSame(door.pages().get(page), selected);
        var run = new Interpreter(this, map, id, selected.list());
        for (int i = 0; i < 200 && run.running(); i++) {
            run.tick();
            if (run.awaiting()) run.answer(0);
        }
        assertFalse(run.running(), run::where);
    }

    @Test void aSecondKeySurvivesReturningThroughTheOpenDoor() {
        Assumptions.assumeTrue(Files.isDirectory(Path.of(System.getProperty("bs2mc.gameDir", ""), "Data")));
        for (int[] pair : new int[][] {{51,3}, {5,21}, {63,25}, {65,4}}) {
            int m = pair[0], e = pair[1];
            used = 0;
            transfers.clear();
            visit(m, e, 0);
            assertTrue(transfers.isEmpty());
            assertEquals(0, used);
            state.add('i', 47, 2);
            visit(m, e, 1);
            assertTrue(state.self(m, e, m == 51 || m == 63 ? "C" : "A"));
            visit(m, e, 2);
            assertEquals(1, used);
            assertEquals(1, state.count('i', 47));
            state.add('i', 47, -1);
            visit(m, e, 2);
            assertEquals(1, used);
            assertEquals(m == 51 ? List.of(53,53,53) : m == 63 ? List.of(16,16,16) : List.of(), transfers);
        }
    }
}
