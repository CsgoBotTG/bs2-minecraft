package dev.bs2mc.story;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import net.minecraft.nbt.NbtOps;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class SoldierDoorCheckpointTest implements Interpreter.Host {
    private StoryState state = new StoryState();
    private int transfers;
    private boolean unlockedAtTransfer;

    public StoryState state() { return state; }
    public int currentMap() { return 1; }
    public int gameData(int type, int target, int property, int map, int event) {
        return type == 5 && target == -1 && property == 2 ? 8 : 0;
    }
    public void message(String face, int index, int pos, String text, List<String> choices, int cancel) { fail(); }
    public void transfer(int map, int x, int y, int dir) {
        assertEquals(List.of(1, 15, 43, 2), List.of(map, x, y, dir));
        unlockedAtTransfer = state.sw(515);
        transfers++;
    }

    private Interpreter restart(Interpreter in) {
        state.checkpointPrologue(in);
        var codec = StoryState.TYPE.codecFactory().create(null);
        var data = codec.encodeStart(NbtOps.INSTANCE, state).getOrThrow();
        state = codec.parse(NbtOps.INSTANCE, data).getOrThrow();
        assertNotNull(state.prologue(), in::where);
        var resumed = state.prologue().resume(this);
        assertNotNull(resumed);
        return resumed;
    }

    @ParameterizedTest @CsvSource({"4,68", "5,47"})
    void soldierIsClearedOnceBeforeOrAfterTransfer(int page, int item) {
        Assumptions.assumeTrue(Files.isDirectory(Path.of(System.getProperty("bs2mc.gameDir", ""), "Data")));
        state.setSw(27, true);
        state.add('i', item, 2);
        var door = StoryData.event(1, 6);
        var active = state.page(1, door);
        assertSame(door.pages().get(page), active);
        var in = new Interpreter(this, 1, 6, active.list());
        state.beginPrologue(in, page);
        in.tick();
        assertEquals(0, transfers);
        assertFalse(state.sw(515));
        assertEquals(1, state.count('i', item));
        assertSame(door.pages().get(6), state.page(1, door));
        in = restart(in);
        for (int n = 0; n < 100 && transfers == 0; n++) in.tick();
        assertEquals(1, transfers);
        assertEquals(page == 5, unlockedAtTransfer);
        in = restart(in);
        for (int n = 0; n < 100 && in.running(); n++) in.tick();
        state.checkpointPrologue(in);
        assertNull(state.prologue());
        assertTrue(state.sw(515));
        assertEquals(1, transfers);
        assertEquals(1, state.count('i', item));
        for (int id : List.of(8, 9)) {
            var event = StoryData.event(1, id);
            assertSame(event.pages().get(2), state.page(1, event));
        }
        assertFalse(PrologueCheckpoint.supports(1, 6, 6));
    }
}
