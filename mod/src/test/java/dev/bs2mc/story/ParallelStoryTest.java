package dev.bs2mc.story;

import static org.junit.jupiter.api.Assertions.*;

import dev.bs2mc.data.RObject;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.function.BooleanSupplier;
import net.minecraft.nbt.NbtOps;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class ParallelStoryTest implements Interpreter.Host {
    private StoryState state = new StoryState();
    private int map, notices, routes;
    private List<String> replies;
    private String text;

    @BeforeEach void data() {
        Assumptions.assumeTrue(Files.isDirectory(Path.of(System.getProperty("bs2mc.gameDir", ""), "Data")));
    }
    public StoryState state() { return state; }
    public int currentMap() { return map; }
    public void transfer(int dest, int x, int y, int dir) { assertEquals(map, dest); }
    public void message(String face, int i, int pos, String line, List<String> choices, int cancel) {
        replies = choices;
    }
    public void invasion(String line) { notices++; text = line; }
    public BooleanSupplier route(int target, RObject r, int on, int event) {
        routes++;
        return null;
    }

    @ParameterizedTest
    @CsvSource({"3,22","5,133","8,37","30,27","31,49","34,189","42,58","53,35","63,22",
            "67,67","75,19","92,10","96,12","102,31","103,40","113,5","120,64","139,20",
            "145,8","148,15","318,26","343,22","345,11","369,7"})
    void announceAndRevealOnTheTickThatReplacesThePage(int id, int event) {
        map = id;
        state.setSw(8, true);
        var source = StoryData.event(map, event);
        var page = state.page(map, source);
        assertEquals(map == 261, StoryRunner.ownsDialogue(map, source, page));
        var in = Interpreter.parallelPage(this, map, event, page, true);
        for (int i = 0; i < 100 && state.page(map, source) == page; i++) in.tick();
        assertNotSame(page, state.page(map, source));
        assertFalse(in.awaiting(), "the old page cannot receive an answer");
        assertEquals(1, notices);
        assertEquals(1, routes);
        assertNull(replies);
        assertTrue(text.contains("Вторжение"));
        if (map == 102) assertTrue(text.contains("Хейга"));
    }

    @ParameterizedTest @CsvSource({"0,0","1,1","1,2"})
    void keepMapAndNestedChoicesAndResumeAtTheLast(int first, int second) {
        map = 261;
        state.setSw(611, true);
        state.setSw(470, true);
        var source = StoryData.event(map, 15);
        var page = state.page(map, source);
        assertEquals(map == 261, StoryRunner.ownsDialogue(map, source, page));
        var in = new Interpreter(this, map, 15, page.list());
        state.beginPrologue(in, 0);
        int questions = 0;
        for (int i = 0; i < 1500 && in.running(); i++) {
            in.tick();
            state.checkpointPrologue(in);
            if (!in.awaiting()) continue;
            if (replies.size() == 3) {
                var codec = StoryState.TYPE.codecFactory().create(null);
                state = codec.parse(NbtOps.INSTANCE, codec.encodeStart(NbtOps.INSTANCE, state).getOrThrow()).getOrThrow();
                assertNotNull(state.prologue());
                in = state.prologue().resume(this);
                assertNotNull(in);
                var expected = replies;
                replies = null;
                in.tick();
                assertEquals(expected, replies);
            }
            if (!replies.isEmpty()) questions++;
            in.answer(switch (replies.size()) { case 2 -> first; case 4 -> 2; case 3 -> second; default -> 0; });
            state.checkpointPrologue(in);
        }
        assertFalse(in.running(), in::where);
        assertEquals(3, questions);
        assertTrue(state.sw(613));
        assertEquals(second == 2, state.sw(614));
        assertEquals(second == 2 ? 1 : 0, state.var(97));
        assertEquals(second != 2, state.sw(467));
        assertNull(state.prologue());
    }
}
