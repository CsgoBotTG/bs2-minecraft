package dev.bs2mc.story;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.nbt.NbtOps;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class AutorunRewardCheckpointTest implements Interpreter.Host {
    private StoryState state = new StoryState();
    private Interpreter event;
    private int map, answer, reward;
    private final List<Integer> transfers = new ArrayList<>();

    public StoryState state() { return state; }
    public int currentMap() { return map; }
    public void transfer(int dest, int x, int y, int dir) {
        transfers.add(dest);
        map = dest;
    }
    public void message(String face, int index, int position, String text, List<String> choices, int cancel) {
        answer = choices.size() <= 1 ? 0 : reward;
    }

    @BeforeEach
    void requireGameData() {
        Assumptions.assumeTrue(Files.isDirectory(Path.of(System.getProperty("bs2mc.gameDir", ""), "Data")));
    }

    private void start(int source, int id, int page) {
        map = source;
        var original = StoryData.event(map, id);
        var active = state.page(map, original);
        assertSame(original.pages().get(page), active);
        event = new Interpreter(this, map, id, active.list());
        state.beginPrologue(event, page);
    }

    private void runUntil(java.util.function.BooleanSupplier stopped) {
        for (int n = 0; n < 2000 && event.running() && !stopped.getAsBoolean(); n++) {
            event.tick();
            if (event.awaiting()) event.answer(answer);
            state.checkpointPrologue(event);
        }
        assertTrue(stopped.getAsBoolean(), event::where);
    }

    private void reload() {
        var codec = StoryState.TYPE.codecFactory().create(null);
        var data = codec.encodeStart(NbtOps.INSTANCE, state).getOrThrow();
        state = codec.parse(NbtOps.INSTANCE, data).getOrThrow();
    }

    private void restartAndFinish() {
        reload();
        if (state.prologue() == null) {
            var source = StoryData.event(map, event.eventId);
            var page = state.page(map, source);
            assertEquals(3, page.trigger());
            start(map, event.eventId, source.pages().indexOf(page));
        } else {
            event = state.prologue().resume(this);
            assertNotNull(event);
        }
        runUntil(() -> !event.running());
        assertNull(state.prologue());
    }

    @Test void eachOfTheThirtyOneTurnInsStillCountsAfterSelfA() {
        for (int id = 13; id <= 43; id++) {
            int task = id;
            var source = StoryData.event(181, task);
            var costs = source.pages().getFirst().list().stream()
                    .filter(c -> c.code() == 126 && c.i(1) == 1).map(c -> c.i(0)).toList();
            assertEquals(id == 14 ? 3 : 1, costs.size());
            for (int item : costs) state.add('i', item, 1);
            start(181, task, 0);
            runUntil(() -> state.self(181, task, "A"));
            assertSame(source.pages().getLast(), state.page(181, source));
            assertEquals(id - 13, state.var(46));
            for (int item : costs) assertEquals(1, state.count('i', item));
            reload();
            assertNotNull(state.prologue(), event::where);
            event = state.prologue().resume(this);
            assertNotNull(event);
            runUntil(() -> !event.running());
            assertNull(state.prologue());
            assertEquals(id - 12, state.var(46));
            assertEquals(id - 12, state.count('i', 80));
            for (int item : costs) assertEquals(0, state.count('i', item));
        }
        start(181, 11, 2);
        runUntil(() -> !event.running());
        reload();
        assertNull(state.prologue());
        assertEquals(1_000_000, gold());
        assertTrue(state.sw(166));
        start(181, 11, 3);
        runUntil(() -> !event.running());
        assertEquals(1_000_000, gold());
    }

    @Test void otherBranchesAreNotPersistedByOpeningTheMenu() {
        state.setVar(46, 31);
        state.setVar(68, 3);
        start(181, 11, 2);
        runUntil(() -> event.cursors().getFirst().branches().containsKey(1));
        assertEquals(0, gold());
        assertNull(state.prologue());
    }

    @ParameterizedTest @CsvSource({"0,0", "0,1", "0,2", "3,0", "3,1", "3,2"})
    void onlyOneRewardBeforeS166(int affinity, int choice) {
        state.setVar(46, 31);
        state.setVar(68, affinity);
        reward = choice;
        start(181, 11, 2);
        runUntil(() -> gold() > 0 || state.count('i', 19) > 0 || state.count('a', 147) > 0);
        assertFalse(state.sw(166));
        restartAndFinish();
        reload();
        assertNull(state.prologue());
        assertTrue(state.sw(166));
        start(181, 11, 3);
        runUntil(() -> !event.running());
        assertEquals(choice == 0 ? 1_000_000 : 0, gold());
        assertEquals(choice == 1 ? 50 : 0, state.count('i', 19));
        assertEquals(choice == 1 ? 30 : 0, state.count('i', 49));
        assertEquals(choice == 1 ? 10 : 0, state.count('i', 23));
        assertEquals(choice == 1 ? 1 : 0, state.count('i', 29));
        assertEquals(choice == 2 ? 1 : 0, state.count('a', 147));
        assertEquals(List.of(181), transfers);
    }

    @Test void oneStackBeforeV41HidesTheAutorun() {
        state.setVar(41, 4);
        reward = 1;
        start(31, 93, 0);
        runUntil(() -> state.count('i', 49) == 30);
        assertEquals(4, state.var(41));
        restartAndFinish();
        reload();
        assertNull(state.prologue());
        assertEquals(5, state.var(41));
        start(31, 93, 1);
        runUntil(() -> !event.running());
        assertEquals(30, state.count('i', 49));
    }
}
