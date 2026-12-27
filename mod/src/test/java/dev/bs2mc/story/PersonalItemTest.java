package dev.bs2mc.story;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class PersonalItemTest implements Interpreter.Host {
    private final StoryState state = new StoryState();
    private int input, used, effect;
    public StoryState state() { return state; }
    public int currentMap() { return 101; }
    public int gameData(int type, int id, int k, int map, int e) { return 10; }
    public void transfer(int m, int x, int y, int dir) { fail(); }
    public void message(String face, int i, int p, String msg, List<String> choices, int cancel) { input = cancel; }
    public void itemUsed(int id, int count) { used += count; }
    public void hero(String what, int a, int b) { effect++; }

    private void consume(int ce, int item, boolean stale) {
        Assumptions.assumeTrue(Files.isDirectory(Path.of(System.getProperty("bs2mc.gameDir", ""), "Data")));
        state.setVar(14, 2);
        state.setVar(38, 50);
        state.add('i', item, 3);
        var in = new Interpreter(this, 101, 0, StoryData.common(ce).list());
        in.sourceItem(item, ce);
        boolean selected = false;
        for (int i = 0; i < 30 && in.running(); i++) {
            in.checkBuyer(true);
            in.tick();
            if (!in.awaiting()) continue;
            if (input == Interpreter.NUMBER_INPUT) {
                selected = true;
                if (stale) state.add('i', item, -2);
                in.answer(3);
            } else in.answer(0);
        }
        assertTrue(selected);
        assertFalse(in.running());
        assertEquals(0, in.skipped(), () -> in.skippedKinds().toString());
        assertEquals(stale ? 1 : 0, state.count('i', item));
        assertEquals(stale ? 0 : 3, used);
        if (stale) {
            assertEquals(50, state.var(38));
            assertEquals(0, effect);
        } else if (ce == 231 || ce == 232) assertNotEquals(50, state.var(38));
        else assertTrue(effect > 0);
    }

    @ParameterizedTest
    @CsvSource({"220,84","221,17","222,79","223,9","224,10","225,11","226,12","227,13",
            "228,14","229,15","230,16","231,62","232,63","233,80"})
    void originalBulkUse(int ce, int item) { consume(ce, item, false); }

    @ParameterizedTest
    @CsvSource({"220,84","223,9","231,62","232,63","233,80"})
    void staleQuantityCannotBuyStatsOrSen(int ce, int item) { consume(ce, item, true); }

    @ParameterizedTest
    @CsvSource({"220,84","223,9","231,62","233,80"})
    void anotherReaderCannotInheritConfirmedUse(int ce, int item) {
        Assumptions.assumeTrue(Files.isDirectory(Path.of(System.getProperty("bs2mc.gameDir", ""), "Data")));
        state.add('i', item, 3);
        var in = new Interpreter(this, 101, 0, StoryData.common(ce).list());
        in.sourceItem(item, ce);
        in.tick();
        assertTrue(in.awaiting());
        in.answer(0);
        in.checkBuyer(false);
        in.tick();
        assertFalse(in.running());
        assertEquals(3, state.count('i', item));
        assertEquals(0, effect);
    }
}
