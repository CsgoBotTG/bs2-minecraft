package dev.bs2mc.story;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.function.BooleanSupplier;
import net.minecraft.nbt.NbtOps;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class BrunoCheckpointTest implements Interpreter.Host {
    private StoryState state = new StoryState();
    private int fades;

    public StoryState state() { return state; }
    public void transfer(int map, int x, int y, int dir) { fail(); }
    public void message(String face, int index, int position, String text, List<String> choices, int cancel) { fail(); }
    public BooleanSupplier route(int target, dev.bs2mc.data.RObject route, int map, int event) {
        if (!state.sw(789)) fades++;
        return () -> state.sw(789);
    }

    @ParameterizedTest @CsvSource({"203,18", "406,19"})
    void waitBetweenSoulsAndItemCannotPayTwice(int map, int id) {
        Assumptions.assumeTrue(Files.isDirectory(Path.of(System.getProperty("bs2mc.gameDir", ""), "Data")));
        state.setSw(672, true);
        state.setVar(123, 364);
        var source = StoryData.event(map, id);
        var in = new Interpreter(this, map, id, state.page(map, source).list());
        state.beginPrologue(in, 0);
        in.tick();
        state.checkpointPrologue(in);
        assertEquals(364, gold());
        assertEquals(0, state.count('i', 59));
        assertFalse(state.sw(789));
        var codec = StoryState.TYPE.codecFactory().create(null);
        var data = codec.encodeStart(NbtOps.INSTANCE, state).getOrThrow();
        state = codec.parse(NbtOps.INSTANCE, data).getOrThrow();
        assertNotNull(state.prologue(), in::where);
        var resumed = state.prologue().resume(this);
        assertNotNull(resumed);
        resumed.tick();
        state.checkpointPrologue(resumed);
        assertNull(state.prologue());
        assertEquals(1, fades);
        assertTrue(state.sw(789));
        assertFalse(PrologueCheckpoint.supports(map, id, 1));
        assertEquals(364, gold());
        assertEquals(1, state.count('i', 59));
        assertSame(source.pages().get(1), state.page(map, source));
    }
}
