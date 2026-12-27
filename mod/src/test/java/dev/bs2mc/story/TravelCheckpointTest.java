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

class TravelCheckpointTest implements Interpreter.Host {
    private StoryState state = new StoryState();
    private Interpreter event;
    private int map, messages;

    public StoryState state() { return state; }
    public int currentMap() { return map; }
    public void transfer(int dest, int x, int y, int dir) {
        map = dest;
    }
    public void message(String face, int index, int position, String text, List<String> choices, int cancel) {
        messages++;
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
            if (event.awaiting()) event.answer(0);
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

    @Test void eachBonfireUnlocksTravelAfterItsFirstDialogue() {
        Assumptions.assumeTrue(Files.isDirectory(Path.of(System.getProperty("bs2mc.gameDir", ""), "Data")));
        int count = 0;
        for (var destination : Bonfires.all()) {
            if (destination.mapId() == 1 || destination.mapId() == 101) continue;
            checkFire(destination.mapId(), destination);
            count++;
            if (destination.mapId() == 347) checkFire(409, destination);
        }
        assertEquals(34, count);
        // The Library sets both initial destinations before its message.
        assertFalse(PrologueCheckpoint.supports(101, 2, 0));
        assertFalse(PrologueCheckpoint.supports(1, 38, 0));
    }

    private void checkFire(int room, Bonfires.Bonfire destination) {
        state = new StoryState();
        messages = 0;
        var fire = StoryData.events(room).stream().filter(Bonfires::is).findFirst().orElseThrow();
        start(room, fire.id(), 0);
        assertFalse(Bonfires.lit(state, room, fire));
        runUntil(() -> messages == 1);
        assertTrue(Bonfires.lit(state, room, fire));
        assertFalse(destination.shown(state));
        assertFalse(PrologueCheckpoint.supports(room, fire.id(), 1));
        restartAndFinish();
        assertEquals(1, messages);
        assertTrue(destination.shown(state));
        assertTrue(destination.pickable(state));
    }

    @ParameterizedTest @CsvSource({"354,4", "355,5", "376,4", "376,6", "377,4"})
    void hiddenPageFinishesTheSignal(int room, int id) {
        state.setSw(18, true);
        if (room == 376 && id == 6) state.setSw(946, true);
        start(room, id, 0);
        runUntil(() -> state.self(room, id, "A") && state.sw(7));
        assertFalse(state.sw(18));
        var source = StoryData.event(room, id);
        assertSame(source.pages().getLast(), state.page(room, source));
        restartAndFinish();
        assertFalse(state.sw(7));
        assertTrue(state.sw(18));
        if (room == 376) assertTrue(state.sw(946));
    }
}
