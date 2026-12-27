package dev.bs2mc.story;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import net.minecraft.nbt.NbtOps;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class RecoveryCheckpointTest implements Interpreter.Host {
    private StoryState state = new StoryState();
    private Interpreter event;
    private int map, answer, heals, flashes;

    public StoryState state() { return state; }
    public int currentMap() { return map; }
    public void transfer(int dest, int x, int y, int dir) {
        map = dest;
    }
    public void message(String face, int index, int position, String text, List<String> choices, int cancel) {
        answer = choices.isEmpty() ? 0 : 1;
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

    public void recover(int actor) {
        assertEquals(0, actor);
        heals++;
    }

    public void screen(String op, int[] args, String name) {
        if (op.equals("flash")) flashes++;
    }

    @ParameterizedTest @CsvSource({
            "2,32,0,0", "2,35,0,0", "2,35,1,0", "8,35,1,0", "51,9,0,0", "133,4,0,0",
            "347,41,0,1067", "349,35,1,1079"
    })
    void recoveryFollowsTheSingleFlashEvenWhenThePageHasGone(int room, int id, int page, int flag) {
        state.setVar(38, 68);
        state.setVar(78, 1);
        if (room == 8) state.setSw(185, true);
        if (page == 1) state.setSelf(room, id, "A", true);
        start(room, id, page);
        runUntil(() -> flashes == 1);
        assertEquals(10, event.troopDelay());
        assertEquals(68, state.var(38));
        assertEquals(0, heals);
        assertTrue(flag == 0 ? state.self(room, id, "B") : state.sw(flag));
        var source = StoryData.event(room, id);
        assertNotSame(source.pages().get(page), state.page(room, source));
        restartAndFinish();
        assertEquals(73, state.var(38));
        assertFalse(state.sw(16));
        assertEquals(1, flashes);
        assertEquals(1, heals);
        if (room == 51) assertTrue(state.sw(105));
    }

    @Test void unrelatedFlashAndOtherPagesStayOut() {
        Assumptions.assumeTrue(Files.isDirectory(Path.of(System.getProperty("bs2mc.gameDir", ""), "Data")));
        assertFalse(PrologueCheckpoint.supports(31, 4, 0));
        assertFalse(PrologueCheckpoint.supports(2, 35, 2));
        assertFalse(PrologueCheckpoint.supports(2, 35, 3));
        assertFalse(PrologueCheckpoint.supports(2, 35, -1));
    }
}
