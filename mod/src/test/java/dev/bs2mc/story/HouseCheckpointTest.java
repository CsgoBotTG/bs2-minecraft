package dev.bs2mc.story;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class HouseCheckpointTest implements Interpreter.Host {
    private StoryState state = new StoryState();
    private int map = 378, moves;

    public StoryState state() { return state; }
    public int currentMap() { return map; }
    public void transfer(int dest, int x, int y, int dir) {
        assertEquals(List.of(356, 20, 8, 2), List.of(dest, x, y, dir));
        map = dest;
        moves++;
    }
    public void message(String face, int index, int pos, String text, List<String> options, int cancel) { fail(); }

    @BeforeEach void requireData() {
        Assumptions.assumeTrue(Files.isDirectory(Path.of(System.getProperty("bs2mc.gameDir", ""), "Data")));
    }

    private Interpreter restart(Interpreter in) {
        state.checkpointPrologue(in);
        var codec = StoryState.TYPE.codecFactory().create(null);
        var data = codec.encodeStart(NbtOps.INSTANCE, state).getOrThrow();
        state = codec.parse(NbtOps.INSTANCE, data).getOrThrow();
        assertNotNull(state.prologue(), in::where);
        var resumed = state.prologue().resume(this);
        assertNotNull(resumed);
        assertEquals(in.troopDelay(), resumed.troopDelay());
        return resumed;
    }

    @ParameterizedTest @ValueSource(ints = {990, 993, 992})
    void eachExitSetsTheFinalSwitchAfterTheTransfer(int flag) {
        state.setSw(flag, true);
        var source = StoryData.event(378, 1);
        var page = state.page(378, source);
        var event = new Interpreter(this, 378, 1, page.list());
        state.beginPrologue(event, source.pages().indexOf(page));
        for (int n = 0; n < 100 && moves == 0; n++) event.tick();
        assertEquals(356, map);
        assertFalse(state.sw(994));
        event = restart(event);
        for (int n = 0; n < 100 && event.running(); n++) event.tick();
        state.checkpointPrologue(event);
        assertEquals(1, moves);
        assertTrue(state.sw(994));
        assertSame(source.pages().get(5), state.page(378, source));
        assertNull(state.prologue());
    }

    private static BattleCheckpoint.Cursor cursor(int id, int index) {
        return new BattleCheckpoint.Cursor(index, BattleCheckpoint.Cursor.layout(StoryData.common(id).list()), Map.of(), Map.of());
    }

    @Test void nestedFadeKeepsItsSceneClassificationWhenS958IsOff() {
        map = 385;
        var event = new Interpreter(this, 382, 0, StoryData.common(354).list());
        state.beginPrologue(event, 354);
        assertTrue(event.restoreStack(List.of(cursor(354, 1810), cursor(355, 655))));
        event.tick(); // stop at the fade, before the next common event
        assertTrue(event.adult());
        assertFalse(state.sw(958));
        var resumed = restart(event);
        assertTrue(resumed.adult());
        assertEquals(event.cursors(), resumed.cursors());
    }

    @Test void oldPageWithoutSceneFieldsStillResumes() {
        var page = StoryData.event(101, 11).pages().getFirst();
        var event = new Interpreter(this, 101, 11, page.list());
        var old = new CompoundTag();
        old.putInt("map", 101);
        old.putInt("event", 11);
        old.putInt("page", 0);
        old.put("frames", BattleCheckpoint.Cursor.CODEC.listOf().encodeStart(NbtOps.INSTANCE, event.cursors()).getOrThrow());
        var saved = PrologueCheckpoint.CODEC.parse(NbtOps.INSTANCE, old).getOrThrow();
        var resumed = saved.resume(this);
        assertNotNull(resumed);
        assertFalse(resumed.adult());
        assertEquals(event.cursors(), resumed.cursors());
        assertEquals(old, PrologueCheckpoint.CODEC.encodeStart(NbtOps.INSTANCE, saved).getOrThrow());
    }

    @Test void unrelatedCommonEventsAndChangedRootsCannotResume() {
        var frames = List.of(cursor(354, 7));
        assertNull(new PrologueCheckpoint(382, 0, 357, frames).resume(this));
        assertNull(new PrologueCheckpoint(382, 0, 355, List.of(cursor(355, 0))).resume(this));
        assertNull(new PrologueCheckpoint(382, 0, 11, List.of(cursor(11, 0))).resume(this));
        assertNull(new PrologueCheckpoint(175, 0, 354, frames).resume(this));
    }
}
