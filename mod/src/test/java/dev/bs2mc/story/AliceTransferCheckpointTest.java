package dev.bs2mc.story;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.nbt.NbtOps;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class AliceTransferCheckpointTest implements Interpreter.Host {
    private StoryState state = new StoryState();
    private final List<Integer> stops = new ArrayList<>();

    public StoryState state() { return state; }
    public int currentMap() { return stops.isEmpty() ? 373 : stops.getLast(); }
    public void message(String face, int index, int pos, String text, List<String> choices, int cancel) { fail(text); }
    public void transfer(int map, int x, int y, int dir) {
        stops.add(map);
        assertEquals(List.of(map == 374 ? 17 : 21, 13, 8), List.of(x, y, dir));
    }

    // The eighth transfer returns to a map where V897 now selects an empty page.
    @ParameterizedTest @ValueSource(ints = {0, 1, 2, 3, 4, 5, 6, 7, 8})
    void reach374WithoutRepeatingTransfersOrIncrementingTwice(int restartAfter) {
        Assumptions.assumeTrue(Files.isDirectory(Path.of(System.getProperty("bs2mc.gameDir", ""), "Data")));
        var source = StoryData.event(373, 2);
        var event = new Interpreter(this, 373, 2, state.page(373, source).list());
        state.beginPrologue(event, 0);
        boolean restarted = false;
        int ticks = 0;
        while (event.running() && ticks++ < 40) {
            event.tick();
            state.checkpointPrologue(event);
            if (restartAfter == 0 || restarted || stops.size() != restartAfter) continue;
            assertSame(source.pages().get(restartAfter == 8 ? 1 : 0), state.page(373, source));
            var codec = StoryState.TYPE.codecFactory().create(null);
            var data = codec.encodeStart(NbtOps.INSTANCE, state).getOrThrow();
            state = codec.parse(NbtOps.INSTANCE, data).getOrThrow();
            assertNotNull(state.prologue(), event::where);
            event = state.prologue().resume(this);
            assertNotNull(event);
            restarted = true;
        }
        assertEquals(restartAfter != 0, restarted);
        assertEquals(List.of(372, 373, 372, 373, 372, 373, 372, 373, 374), stops);
        assertEquals(17, ticks);
        assertEquals(2, state.var(897));
        assertNull(state.prologue());
    }
}
