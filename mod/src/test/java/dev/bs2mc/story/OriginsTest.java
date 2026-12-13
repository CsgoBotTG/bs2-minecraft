package dev.bs2mc.story;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class OriginsTest implements Interpreter.Host {
    private final StoryState state = new StoryState();
    private final List<Integer> reveals = new ArrayList<>();
    private int tick, input, selected, transfers;
    private boolean choice;
    public StoryState state() { return state; }

    @BeforeEach
    void init() {
        Assumptions.assumeTrue(Files.isDirectory(Path.of(System.getProperty("bs2mc.gameDir", ""), "Data")));
    }

    @AfterEach
    void clear() { EventMotion.reset(); }

    public void message(String face, int index, int place, String text, List<String> options, int cancel) {
        input = cancel;
        choice = !options.isEmpty();
    }
    public void transfer(int map, int x, int y, int direction) {
        assertArrayEquals(new int[] {7, 10, 9, 2}, new int[] {map, x, y, direction});
        transfers++;
    }
    public void hero(String what, int actor, int op) {
        if (what.equals("party") && op == 0) selected = actor;
    }
    public int animation(int target, int id, int map, int event) {
        if (target >= 3) {
            assertEquals(109, id);
            assertEquals(3 + reveals.size(), target);
            assertEquals(target - 2, state.var(54));
            reveals.add(tick);
        }
        return 0;
    }

    private void play(int event, int answer) {
        var e = StoryData.event(7, event);
        var runner = new Interpreter(this, 7, event, state.page(7, e).list());
        for (tick = 0; tick < 500 && runner.running(); tick++) {
            runner.tick();
            if (runner.awaiting()) {
                if (input == Interpreter.NAME_INPUT) runner.answerText("Генри");
                else runner.answer(choice ? answer : 0);
            }
        }
        assertFalse(runner.running());
    }

    @Test void firstVisiblePageSchedulesARefreshEvenBetweenPeriodicChecks() {
        var e = StoryData.event(7, 4);
        var motion = EventMotion.of(7, e, state.page(7, e));
        motion.appearanceDirty = false;
        state.setVar(54, 1);
        assertFalse(EventMotion.of(7, e, state.page(7, e)).appearanceDirty);
        state.setVar(54, 2);
        assertTrue(EventMotion.of(7, e, state.page(7, e)).appearanceDirty);
        motion.appearanceDirty = false;
        state.setVar(54, 0);
        assertTrue(EventMotion.of(7, e, state.page(7, e)).appearanceDirty);
    }

    @Test void figuresAreRevealedSixFramesApart() {
        play(1, 0);
        assertEquals(9, reveals.size());
        for (int i = 1; i < 9; i++) assertEquals(2, reveals.get(i) - reveals.get(i - 1));
        assertTrue(state.self(7, 1, "A"));
    }

    @Test void everyOriginCanBeDeclinedAndChosenOnce() {
        for (int i = 1; i <= 9; i++) {
            var scene = new OriginsTest();
            var s = scene.state;
            s.setVar(54, 9);
            s.setName(1, "Генри");
            scene.play(i + 2, 1);
            assertEquals(0, s.var(6));
            assertFalse(s.sw(102));
            assertEquals(0, scene.transfers);
            assertEquals(0, scene.gold());
            scene.play(i + 2, 0);
            assertEquals(i, s.var(6));
            assertEquals(i + 1, s.var(14));
            assertEquals(i + 1, scene.selected);
            assertEquals("Генри", s.name(i + 1));
            assertEquals(1, scene.transfers);
            assertEquals(0, s.var(54));
            assertTrue(s.sw(102));
            assertNull(s.page(7, StoryData.event(7, i + 2)));
            assertEquals(i == 2 ? 1000 : 0, scene.gold());
            if (i == 8) assertEquals(10, s.count('i', 3));
        }
    }
}
