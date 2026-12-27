package dev.bs2mc.story;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import net.minecraft.nbt.NbtOps;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class QuestRewardCheckpointTest implements Interpreter.Host {
    private StoryState state = new StoryState();
    private Interpreter event;
    private int map, answer;

    public StoryState state() { return state; }
    public int currentMap() { return map; }
    public void transfer(int dest, int x, int y, int dir) {
        map = dest;
    }
    public void message(String face, int index, int position, String text, List<String> choices, int cancel) {
        answer = map == 62 && event.eventId == 2 && !choices.isEmpty() ? 1 : 0;
    }

    private void start(int source, int id, int page) {
        Assumptions.assumeTrue(Files.isDirectory(Path.of(System.getProperty("bs2mc.gameDir", ""), "Data")));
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

    private void restartAndFinish() {
        var codec = StoryState.TYPE.codecFactory().create(null);
        var data = codec.encodeStart(NbtOps.INSTANCE, state).getOrThrow();
        state = codec.parse(NbtOps.INSTANCE, data).getOrThrow();
        assertNotNull(state.prologue(), event::where);
        event = state.prologue().resume(this);
        assertNotNull(event);
        runUntil(() -> !event.running());
        assertNull(state.prologue());
    }

    public int gameData(int type, int p1, int p2, int mapId, int eventId) {
        return type == 5 && p1 == -1 && p2 == 2 ? 8 : 0;
    }

    @ParameterizedTest @CsvSource({
            "62,2,0,i,5,1,189",
            "62,84,2,a,89,1,D",
            "125,10,2,a,142,1,C",
            "140,21,0,i,56,99,560",
            "140,21,2,a,58,1,B",
            "252,16,0,i,92,1,A",
            "323,14,3,a,214,1,881",
            "375,5,0,i,107,1,A"
    })
    void finishOnceAfterGrant(int source, int id, int page, char kind, int item, int amount, String marker) {
        if (source == 62 && id == 84) {
            state.setVar(69, 2);
            state.setSelf(source, id, "A", true);
            state.setSelf(source, id, "C", true);
        }
        if (source == 125) state.setSelf(source, id, "B", true);
        if (source == 140 && page == 2) state.setSelf(source, id, "A", true);
        if (source == 252) state.setSw(627, true);
        if (source == 323) {
            state.setSelf(source, id, "C", true);
            state.add('i', 100, 1);
        }
        start(source, id, page);
        runUntil(() -> state.count(kind, item) == amount);
        assertFalse(finished(id, marker));
        restartAndFinish();
        assertTrue(finished(id, marker));
        assertEquals(amount, state.count(kind, item));
    }

    private boolean finished(int id, String marker) {
        return marker.length() == 1 ? state.self(map, id, marker) : state.sw(Integer.parseInt(marker));
    }
}
