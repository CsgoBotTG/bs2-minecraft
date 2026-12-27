package dev.bs2mc.story;

import static org.junit.jupiter.api.Assertions.*;

import dev.bs2mc.data.RObject;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.function.BooleanSupplier;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class EventPassageTest implements Interpreter.Host {
    private final StoryState state = new StoryState();

    @BeforeEach void data() {
        Assumptions.assumeTrue(Files.isDirectory(Path.of(System.getProperty("bs2mc.gameDir", ""), "Data")));
    }

    @AfterEach void clear() {
        EventMotion.reset();
        EventMotion.TOUCHED.clear();
    }

    public StoryState state() { return state; }
    public int currentMap() { return 177; }
    public void message(String face, int index, int pos, String text, List<String> options, int cancel) {}
    public void transfer(int map, int x, int y, int dir) { fail(); }
    public BooleanSupplier route(int target, RObject route, int map, int event) {
        var e = StoryData.event(map, target == 0 ? event : target);
        return EventMotion.start(map, e, state.page(map, e), route);
    }

    private void enter(int id) {
        var e = StoryData.event(177, id);
        var page = state.page(177, e);
        assertEquals(1, page.trigger());
        var scene = new Interpreter(this, 177, id, page.list());
        for (int i = 0; i < 120 && scene.running(); i++) {
            EventMotion.tick(177, state, List.of(new int[]{e.x(), e.y()}));
            scene.tick();
            if (scene.awaiting()) scene.answer(0);
        }
        assertFalse(scene.running());
    }

    @Test void chaseCanCrossTheUnspentFloorTriggerOnTheWayBack() {
        assertTrue(StoryData.throughEvents(177));
        assertTrue(StoryData.throughEvents(202));
        assertFalse(StoryData.throughEvents(176));
        enter(4);
        enter(7);
        assertEquals(2, state.var(51));
        assertArrayEquals(new int[]{12,46}, EventMotion.cell(177, 2));
        enter(8);
        assertTrue(state.sw(50));
        var e = StoryData.event(177, 2);
        EventMotion.of(177, e, state.page(177, e));
        var floor = state.page(177, StoryData.event(177, 9));
        assertEquals(0, floor.priority());
        assertFalse(floor.through());
        for (int tick = 0; tick < 100 && EventMotion.TOUCHED.isEmpty(); tick++)
            EventMotion.tick(177, state, List.of(new int[]{12,60}));
        assertArrayEquals(new int[]{12,59}, EventMotion.cell(177, 2));
        assertArrayEquals(new int[]{177,2,12,60}, EventMotion.TOUCHED.getFirst());
        assertEquals(2, state.var(51));
    }
}
