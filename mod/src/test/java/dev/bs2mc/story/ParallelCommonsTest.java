package dev.bs2mc.story;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;

class ParallelCommonsTest implements Interpreter.Host {
    private final StoryState state = new StoryState();
    private final ParallelCommons parallel = new ParallelCommons();
    private final List<String> pictures = new ArrayList<>();
    private boolean jump;

    public StoryState state() { return state; }
    public void message(String face, int index, int pos, String text, List<String> options, int cancel) {
        fail("unexpected prompt");
    }
    public void transfer(int map, int x, int y, int dir) { fail("unexpected transfer"); }
    public boolean pressed(int key) { return key == 13 && jump; }
    public void screen(String op, int[] args, String name) {
        if ("pic".equals(op)) pictures.add(name);
    }

    private static List<StoryData.Common> events() {
        Assumptions.assumeTrue(Files.isDirectory(Path.of(System.getProperty("bs2mc.gameDir", ""), "Data")));
        return StoryData.commons();
    }

    private static StoryData.Cmd cmd(int code, Object... args) {
        return new StoryData.Cmd(code, 0, List.of(args));
    }

    @Test
    void distinctIdsRestartAndCancelWithoutBlockingTheMainInterpreter() {
        var commands = List.of(cmd(122, 5, 5, 1, 0, 1), cmd(230, 3), cmd(122, 6, 6, 1, 0, 1));
        var events = List.of(new StoryData.Common(1, "", 1, 40, commands),
                new StoryData.Common(2, "", 2, 40, commands), new StoryData.Common(3, "", 2, 40, commands));
        state.setSw(40, true);
        parallel.tick(1, true, events, this);
        assertEquals(0, state.var(5));
        parallel.tick(1, false, events, this);
        assertEquals(2, state.var(5));
        parallel.tick(1, true, events, this);
        parallel.tick(1, true, events, this);
        assertEquals(2, state.var(6));
        parallel.tick(1, false, events, this);
        assertEquals(4, state.var(5));
        state.setSw(40, false);
        parallel.tick(1, false, events, this);
        state.setSw(40, true);
        parallel.tick(1, false, events, this);
        parallel.tick(2, false, events, this);
        parallel.clear();
        parallel.tick(2, false, events, this);
        parallel.tick(0, false, events, this);
        assertEquals(10, state.var(5));
        assertEquals(2, state.var(6));
    }

    @Test
    void houseInputAndPictureLoopAreIndependent() {
        var events = events();
        state.setSw(947, true);
        state.setSw(1049, true);
        parallel.tick(378, false, events, this);
        assertEquals(1, pictures.size());
        assertFalse(state.sw(958));
        jump = true;
        state.setSw(959, true);
        parallel.tick(378, false, events, this);
        assertFalse(state.sw(958));
        state.setSw(959, false);
        parallel.tick(378, false, events, this);
        assertTrue(state.sw(958));
        assertFalse(state.sw(960));
        state.setSw(982, true);
        state.setSw(958, false);
        parallel.tick(378, false, events, this);
        assertTrue(state.sw(960));
        assertFalse(state.sw(958));
        assertEquals(2, pictures.size());
        assertNotEquals(pictures.getFirst(), pictures.getLast());
        state.setSw(947, false);
        state.setSw(960, false);
        state.setSw(1049, false);
        for (int i = 0; i < 100; i++) parallel.tick(378, false, events, this);
        assertFalse(state.sw(960));
        assertEquals(2, pictures.size());
        state.setSw(1049, true);
        parallel.tick(378, false, events, this);
        assertEquals(3, pictures.size());
        assertEquals(pictures.getFirst(), pictures.getLast());
    }

    @Test
    void stealthExpiresAfter150NewSteps() {
        var events = events();
        state.step();
        new Interpreter(this, 5, 0, StoryData.common(31).list()).tick();
        assertTrue(state.sw(72));
        assertEquals(0, state.steps());
        int version = state.version();
        for (int i = 0; i < 149; i++) state.step();
        assertEquals(version, state.version());
        for (int i = 0; i < 5; i++) parallel.tick(5, false, events, this);
        assertTrue(state.sw(72));
        assertEquals(149, state.var(24));
        state.step();
        for (int i = 0; i < 5; i++) parallel.tick(5, false, events, this);
        assertFalse(state.sw(72));
        assertEquals(150, state.var(24));
    }
}
