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

/** Page priority, facing and the original key award. Travel between areas is simulated. */
class SenDoorTest implements Interpreter.Host {
    private StoryState state = new StoryState();
    private int map = 74, direction = 8;
    private List<Integer> landing;
    private boolean choice;

    public StoryState state() { return state; }
    public int currentMap() { return map; }
    public int gameData(int type, int who, int what, int on, int event) {
        return type == 5 && who == -1 && what == 2 ? direction : 0;
    }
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
            if (scene.awaiting()) {
                if (choice) assertTrue(next < answers.length, scene::where);
                scene.answer(choice ? answers[next++] : 0);
            }
        }
        assertFalse(scene.running(), scene::where);
        assertEquals(answers.length, next);
    }

    private void reload() {
        var codec = StoryState.TYPE.codecFactory().create(null);
        state = codec.parse(NbtOps.INSTANCE, codec.encodeStart(NbtOps.INSTANCE, state).getOrThrow()).getOrThrow();
        EventMotion.reset();
    }

    @ParameterizedTest @CsvSource({"7,2", "8,4", "8,6"})
    void introductionAndKeyRequireFacingNorth(int lane, int away) {
        Assumptions.assumeTrue(Files.isDirectory(Path.of(System.getProperty("bs2mc.gameDir", ""), "Data")));
        state.setVar(38, 31);
        direction = away;
        play(6);
        assertFalse(state.sw(206));
        direction = 8;
        play(6, 0);
        assertTrue(state.sw(206));
        var talk = StoryData.event(74, 6);
        var tile = StoryData.event(74, lane);
        state.setVar(38, 0);
        assertSame(talk.pages().get(6), state.page(map, talk));
        assertEquals(EventMotion.Contact.NONE, EventMotion.contact(map, tile, state.page(map, tile)));
        state.setVar(38, 30);
        assertSame(talk.pages().get(5), state.page(map, talk));
        assertEquals(EventMotion.Contact.STEP, EventMotion.contact(map, tile, state.page(map, tile)));
        play(lane);
        assertTrue(state.sw(207));
        play(6);
        assertEquals(0, state.count('i', 47));
        state.setVar(38, 31);
        direction = away;
        play(6);
        assertEquals(0, state.count('i', 47));
        direction = 8;
        play(6, 0);
        reload();
        assertSame(talk.pages().get(2), state.page(map, talk));
        assertEquals(1, state.count('i', 47));

        map = 8;
        direction = away;
        play(48);
        assertNull(landing);
        assertFalse(state.self(8, 48, "C"));
        assertEquals(1, state.count('i', 47));
        direction = 8;
        play(48);
        assertEquals(List.of(151, 14, 43, 8), landing);
        reload();
        assertTrue(state.self(8, 48, "C"));
        assertEquals(0, state.count('i', 47));
        play(3);
        assertEquals(List.of(8, 41, 10, 2), landing);
        play(48);
        assertEquals(List.of(151, 14, 43, 8), landing);
        assertEquals(0, state.count('i', 47));
    }

    @ParameterizedTest @CsvSource({"9,15,150,9,18,8", "67,25,67,76,15,2", "69,5,67,77,23,8"})
    void crossingNorthAtTheSenBoundary(int from, int id, int to, int x, int y, int dir) {
        Assumptions.assumeTrue(Files.isDirectory(Path.of(System.getProperty("bs2mc.gameDir", ""), "Data")));
        for (int sen : List.of(70, 71)) {
            map = from;
            landing = null;
            state.setVar(38, sen);
            direction = 4;
            play(id);
            assertNull(landing);
            assertEquals(sen, state.var(38));
            direction = 8;
            play(id);
            assertEquals(List.of(to, x, y, dir), landing);
            assertEquals(sen == 70 ? 75 : 71, state.var(38));
            assertFalse(state.sw(16));
            assertTrue(state.sw(31));
        }
    }
}
