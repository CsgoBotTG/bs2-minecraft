package dev.bs2mc.story;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import net.minecraft.nbt.NbtOps;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class ItemStorageTest implements Interpreter.Host {
    private StoryState state = new StoryState();
    private Interpreter event;
    private List<String> options;
    private int mode;

    public StoryState state() { return state; }
    public void transfer(int m, int x, int y, int dir) { fail(); }
    public void message(String face, int idx, int pos, String text, List<String> choices, int cancel) {
        options = choices;
        mode = cancel;
    }
    public void itemUsed(int id, int amount) { fail("a deposit is not consumption"); }

    @BeforeEach void setup() {
        Assumptions.assumeTrue(Files.isDirectory(Path.of(System.getProperty("bs2mc.gameDir", ""), "Data")));
        state.setSw(51, true);
    }

    private void answer(int choice) {
        assertTrue(event.awaiting(), event::where);
        event.answer(choice);
        event.tick();
    }

    private void open(int variant) {
        state.setVar(57, variant);
        var bear = StoryData.event(101, 5);
        var page = state.page(101, bear);
        assertSame(bear.pages().get(variant + 1), page);
        event = new Interpreter(this, 101, 5, page.list());
        state.beginPrologue(event, variant + 1);
        event.tick();
        assertEquals("Хранилище", options.get(2));
        answer(2);
        assertTrue(event.awaiting(), "the storage option silently ended the conversation");
        assertEquals(3, options.size());
    }

    private void move(int action, int category, int amount) {
        answer(action);
        answer(category);
        answer(0);
        assertEquals(Interpreter.NUMBER_INPUT, mode);
        answer(amount);
        answer(-1);
        answer(-1);
        answer(-1);
        assertFalse(event.running(), event::where);
    }

    private void reload() {
        var codec = StoryState.TYPE.codecFactory().create(null);
        state = codec.parse(NbtOps.INSTANCE, codec.encodeStart(NbtOps.INSTANCE, state).getOrThrow()).getOrThrow();
    }

    @ParameterizedTest @ValueSource(ints = {0, 1, 2})
    void depositAndRetrieveFromEveryShopPage(int variant) {
        state.add('a', 101, 5);
        state.add('w', 101, 2);
        state.add('a', 131, 1);
        open(variant);
        move(0, 2, 3);
        assertEquals(2, state.count('a', 101));
        reload();
        open(variant);
        move(1, 2, 3);
        assertEquals(5, state.count('a', 101));
        assertEquals(2, state.count('w', 101));
        assertEquals(1, state.count('a', 131));
    }

    @Test void keyRingAndFlasksCannotBeDeposited() {
        state.add('a', 131, 1);
        state.add('i', 1, 5);
        open(0);
        answer(0);
        answer(2);
        assertEquals(1, options.size());
        answer(-1);
        answer(0);
        assertEquals(1, options.size());
        answer(-1);
        answer(-1);
        answer(-1);
        assertFalse(event.running());
        assertEquals(1, state.count('a', 131));
        assertEquals(5, state.count('i', 1));
    }

    @Test void neverLosesOverflowOrMovesAStaleSelection() {
        state.add('w', 101, 99);
        open(0);
        move(0, 1, 98);
        state.add('w', 101, 98);
        open(0);
        move(0, 1, 99);
        reload();
        assertEquals(197, state.stored('w', 101));
        state.add('w', 101, 96);
        open(0);
        answer(1);
        answer(1);
        answer(0);
        assertEquals("3", options.get(1));
        state.add('w', 101, 1);
        answer(3);
        assertEquals(197, state.stored('w', 101));
        assertEquals(97, state.count('w', 101));
        answer(0);
        answer(2);
        assertEquals(99, state.count('w', 101));
        assertEquals(195, state.stored('w', 101));
    }

    @Test void repeatedDepositsStopAtTheOriginalStorageLimit() {
        for (int i = 0; i < 10; i++) {
            state.add('w', 101, 99);
            open(0);
            move(0, 1, 99);
        }
        state.add('w', 101, 15);
        open(0);
        move(0, 1, 9);
        reload();
        assertEquals(999, state.stored('w', 101));
        assertEquals(6, state.count('w', 101));
    }
}
