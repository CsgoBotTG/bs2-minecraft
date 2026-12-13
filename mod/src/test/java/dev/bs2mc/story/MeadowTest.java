package dev.bs2mc.story;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;

class MeadowTest implements Interpreter.Host {
    private final StoryState state = new StoryState();
    private List<Integer> destination = List.of();
    private int messages;
    private boolean south;

    public StoryState state() { return state; }
    public boolean pressed(int button) { return south && button == 2; }
    public void transfer(int map, int x, int y, int dir) { destination = List.of(map, x, y, dir); }
    public void message(String face, int index, int pos, String text, List<String> options, int cancel) { messages++; }
    public int gameData(int type, int a, int b, int map, int event) {
        if (type == 7 && a == 0) return destination.getFirst();
        // Stand in for the cell after stepping back from (10,13).
        if (type == 5 && a == -1) return b == 0 ? 11 : 13;
        return 0;
    }

    private void play(int map, int id) {
        var event = StoryData.event(map, id);
        var runner = new Interpreter(this, map, id, state.page(map, event).list());
        for (int tick = 0; tick < 500 && runner.running(); tick++) {
            runner.tick();
            if (runner.awaiting()) runner.answer(0);
        }
        assertFalse(runner.running());
    }

    @Test void theTwoRegionCallsCarryThePartyToThePoemAndOpeningRoom() {
        Assumptions.assumeTrue(Files.isDirectory(Path.of(System.getProperty("bs2mc.gameDir", ""), "Data")));
        state.setSw(167, true);
        play(110, 9);
        assertTrue(destination.isEmpty());
        south = true;
        play(110, 9);
        assertEquals(List.of(97, 15, 13, 0), destination);
        for (int map = 97; map <= 98; map++) {
            assertNull(state.page(map, StoryData.event(map, 2)));
            assertEquals(10, StoryData.region(map, 10, 13));
            assertNotEquals(10, StoryData.region(map, 11, 13));
            int[] call = StoryData.regionCalls(map).get(10);
            assertArrayEquals(new int[] {71, 0}, call);
            new Interpreter(this, map, 0, StoryData.common(call[0]).list()).tick();
            assertEquals(map - 96, state.var(55));
            play(map, 2);
            assertEquals(List.of(map + 1, 11, 13, 0), destination);
        }
        assertEquals(0, messages);
        play(99, 2);
        assertEquals(3, messages);
        assertEquals(List.of(1, 20, 60, 2), destination);
        assertEquals(1, state.var(31));
        assertTrue(state.sw(18) && state.sw(19));
    }
}
