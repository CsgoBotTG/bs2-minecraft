package dev.bs2mc.story;

import static org.junit.jupiter.api.Assertions.*;

import dev.bs2mc.story.StoryData.Cmd;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;

class TransferTest implements Interpreter.Host {
    private final StoryState state = new StoryState();
    private final List<String> effects = new ArrayList<>();
    private int tick, activeMap;

    public StoryState state() { return state; }
    public void message(String face, int index, int pos, String text, List<String> options, int cancel) { fail(); }
    public void transfer(int map, int x, int y, int dir) {
        activeMap = map;
        effects.add(tick + " to " + map + " " + x + " " + y + " " + dir);
    }
    public void screen(String op, int[] args, String name) {
        effects.add(tick + " " + op + " " + java.util.Arrays.toString(args));
    }

    @Override public int currentMap() { return activeMap; }

    @Override public int animation(int target, int id, int map, int event) {
        effects.add(target + " on " + map);
        return 0;
    }

    @Test
    void transferKeepsCallerSwitchButOnlyPlayerAnimationsFollow() {
        var in = new Interpreter(this, 2, 9, List.of(
                new Cmd(212, 0, List.of(0, 77, false)),
                new Cmd(201, 0, List.of(0, 101, 21, 32, 2, 2)),
                new Cmd(212, 0, List.of(0, 77, false)),
                new Cmd(212, 0, List.of(9, 77, false)),
                new Cmd(212, 0, List.of(-1, 77, false)),
                new Cmd(123, 0, List.of("A", 0))));
        in.tick();
        assertFalse(in.running());
        assertEquals(List.of("0 on 2", "0 to 101 21 32 2", "-1 on 101"), effects);
        assertTrue(state.self(2, 9, "A"));
        assertFalse(state.self(101, 9, "A"));
    }

    private void play(StoryData.Cmd transfer) {
        effects.clear();
        var interpreter = new Interpreter(this, 1, 1, List.of(transfer, new StoryData.Cmd(121, 0, List.of(7, 7, 0))));
        state.setSw(7, false);
        for (tick = 0; tick < 40 && interpreter.running(); tick++) interpreter.tick();
        assertTrue(state.sw(7));
        assertEquals(transfer.i(5) == 2 ? 1 : 26, tick);
    }

    @Test
    void indirectDestinationIsResolvedBeforeFading() {
        state.setVar(1, 51);
        state.setVar(2, 3);
        state.setVar(3, 4);
        var in = new Interpreter(this, 1, 1, List.of(new StoryData.Cmd(201, 0, List.of(1, 1, 2, 3, 0, 0))));
        in.tick();
        state.setVar(1, 99);
        for (tick = 1; tick < 30; tick++) in.tick();
        assertEquals(List.of("0 transfer [0, 10, 5, 51]", "10 to 51 3 4 0"), effects);
        assertFalse(in.running());
    }

    @Test
    void onlyCrossMapFadesWaitForTheNewFloor() {
        activeMap = 158;
        var in = new Interpreter(this, 158, 3, List.of(
                new Cmd(221, 0, List.of()),
                new Cmd(201, 0, List.of(0, 157, 37, 7, 0, 2)),
                new Cmd(222, 0, List.of()),
                new Cmd(221, 0, List.of()),
                new Cmd(222, 0, List.of())));
        for (tick = 0; tick < 50 && in.running(); tick++) in.tick();
        assertFalse(in.running());
        assertEquals(List.of("0 fade [0, 10]", "10 to 157 37 7 0", "10 fade [255, 10, 157]",
                "20 fade [0, 10]", "30 fade [255, 10]"), effects);
        play(new Cmd(201, 0, List.of(0, 157, 12, 14, 0, 0)));
        assertEquals(List.of("0 transfer [0, 10, 5, 0]", "10 to 157 12 14 0"), effects);
    }

    @Test
    void blackWhiteAndExplicitTransitionsFromTheOpening() {
        Assumptions.assumeTrue(Files.isDirectory(Path.of(System.getProperty("bs2mc.gameDir", ""), "Data")));
        play(StoryData.event(1, 85).pages().getFirst().list().get(11));
        assertEquals(List.of("0 transfer [0, 10, 5, 51]", "10 to 51 54 63 0"), effects);
        play(StoryData.event(101, 18).pages().getFirst().list().get(5));
        assertEquals(List.of("0 transfer [1, 10, 5, 100]", "10 to 100 20 9 2"), effects);
        play(StoryData.event(110, 9).pages().getFirst().list().get(10));
        assertEquals(List.of("0 to 97 15 13 0"), effects);
        play(StoryData.event(1, 6).pages().get(4).list().get(15));
        assertEquals(List.of("0 to 1 15 43 2"), effects);
    }
}
