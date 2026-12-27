package dev.bs2mc.story;

import static org.junit.jupiter.api.Assertions.*;

import dev.bs2mc.data.RObject;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.function.BooleanSupplier;
import net.minecraft.nbt.NbtOps;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** The room has two exits which share an intermediate lock until either lane resolves the scene. */
class DungeonExitTest implements Interpreter.Host {
    private StoryState state = new StoryState();
    private int map = 152;
    private List<Integer> landing;
    private boolean choice;

    public StoryState state() { return state; }
    public int currentMap() { return map; }
    public void transfer(int dest, int x, int y, int dir) {
        EventMotion.forget(map);
        map = dest;
        landing = List.of(dest, x, y, dir);
    }
    public void message(String face, int index, int pos, String text, List<String> options, int cancel) {
        choice = !options.isEmpty();
    }
    public Interpreter.Battle battle(int troop, boolean escape, boolean lose, boolean boss, int on, int event) {
        throw new AssertionError("unexpected troop " + troop);
    }
    public BooleanSupplier route(int target, RObject route, int on, int id) {
        if (target < 0) return null;
        var e = StoryData.event(on, target == 0 ? id : target);
        return EventMotion.start(on, e, state.page(on, e), route);
    }
    @AfterEach void clear() { EventMotion.reset(); }

    private void play(int id, int... answers) {
        var page = state.page(map, StoryData.event(map, id));
        var scene = new Interpreter(this, map, id, page.list());
        int next = 0;
        for (int tick = 0; tick < 1000 && scene.running(); tick++) {
            EventMotion.tick(map, state, List.of(new int[] {6, 4}));
            scene.tick();
            if (map == 198) for (int actor : List.of(14, 15)) {
                var e = StoryData.event(198, actor);
                var st = EventMotion.of(198, e, state.page(198, e));
                assertEquals(0, st.blocked, "e" + actor + " at " + st.cellX() + "," + st.cellY() + " " + scene.where());
            }
            if (scene.awaiting()) {
                if (choice) assertTrue(next < answers.length, scene::where);
                scene.answer(choice ? answers[next++] : 0);
            }
        }
        assertFalse(scene.running(), scene::where);
        assertEquals(answers.length, next);
    }

    @ParameterizedTest @CsvSource({"16,false", "17,true"})
    void bothExitsReopenAfterResolvingTheScene(int lane, boolean restart) {
        Assumptions.assumeTrue(Files.isDirectory(Path.of(System.getProperty("bs2mc.gameDir", ""), "Data")));
        state.setSw(555, true);
        state.setSw(174, true);
        state.setVar(11, 9);
        play(75);
        assertEquals(List.of(198, 6, 4, 2), landing);
        play(14, 0);
        assertTrue(state.sw(568));
        play(18);
        assertEquals(List.of(215, 6, 4, 0), landing);
        play(2);
        assertFalse(state.sw(569));
        play(2);
        assertEquals(List.of(152, 3, 16, 0), landing);
        state.setVar(11, 10);
        play(75);
        assertTrue(state.sw(569));
        assertEquals(3, state.page(198, StoryData.event(198, 14)).trigger());
        play(14);
        assertTrue(state.sw(570));
        for (int id : List.of(2, 18)) {
            var exit = StoryData.event(198, id);
            assertEquals(EventMotion.Contact.NONE, EventMotion.contact(198, exit, state.page(198, exit)));
        }
        if (restart) {
            var codec = StoryState.TYPE.codecFactory().create(null);
            state = codec.parse(NbtOps.INSTANCE, codec.encodeStart(NbtOps.INSTANCE, state).getOrThrow()).getOrThrow();
            EventMotion.reset();
        }
        var touch = StoryData.event(198, lane);
        assertEquals(EventMotion.Contact.STEP, EventMotion.contact(198, touch, state.page(198, touch)));
        play(lane, 0, 0, 1);
        assertTrue(state.sw(554) && state.sw(571));
        for (int id : List.of(2, 18)) {
            var exit = StoryData.event(198, id);
            assertEquals(EventMotion.Contact.STEP, EventMotion.contact(198, exit, state.page(198, exit)));
        }
        play(18);
        assertEquals(List.of(215, 6, 4, 0), landing);
        play(2);
        assertEquals(List.of(198, 6, 20, 0), landing);
        play(2);
        assertEquals(List.of(152, 3, 16, 0), landing);
    }
}
