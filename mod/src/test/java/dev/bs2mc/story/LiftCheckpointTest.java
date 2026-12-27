package dev.bs2mc.story;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import net.minecraft.nbt.NbtOps;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class LiftCheckpointTest implements Interpreter.Host {
    private StoryState state = new StoryState();
    private int moves;

    public StoryState state() { return state; }
    public int currentMap() { return moves == 0 ? 304 : 310; }
    public void transfer(int map, int x, int y, int dir) {
        assertEquals(List.of(310, 20, 6, 2), List.of(map, x, y, dir));
        moves++;
    }
    public void message(String face, int index, int position, String text, List<String> choices, int cancel) {}

    @ParameterizedTest @ValueSource(ints = {304, 310})
    void firstRideCompletesEvenWhenTheRepeatPageHasTakenOver(int restartOn) {
        Assumptions.assumeTrue(Files.isDirectory(Path.of(System.getProperty("bs2mc.gameDir", ""), "Data")));
        state.setVar(38, 31);
        state.setSw(653, true);
        state.setSw(18, true);
        var source = StoryData.event(304, 3);
        var active = state.page(304, source);
        assertSame(source.pages().get(1), active);
        var event = new Interpreter(this, 304, 3, active.list());
        state.beginPrologue(event, 1);
        boolean resumed = false;
        for (int tick = 0; tick < 2000 && event.running(); tick++) {
            event.tick();
            if (event.awaiting()) event.answer(0);
            state.checkpointPrologue(event);
            if (resumed || currentMap() != restartOn || state.sw(18)) continue;
            if (restartOn == 304 && event.troopDelay() != 100) continue;
            assertTrue(state.sw(7));
            assertSame(source.pages().get(2), state.page(304, source));
            var codec = StoryState.TYPE.codecFactory().create(null);
            var data = codec.encodeStart(NbtOps.INSTANCE, state).getOrThrow();
            state = codec.parse(NbtOps.INSTANCE, data).getOrThrow();
            assertNotNull(state.prologue(), event::where);
            event = state.prologue().resume(this);
            assertNotNull(event);
            resumed = true;
        }
        assertTrue(resumed);
        assertFalse(event.running());
        assertNull(state.prologue());
        assertEquals(1, moves);
        assertFalse(state.sw(7));
        assertTrue(state.sw(18) && state.sw(866));
    }
}
