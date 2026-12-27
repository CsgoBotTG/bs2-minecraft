package dev.bs2mc.story;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import net.minecraft.nbt.NbtOps;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class ChaosGearCheckpointTest implements Interpreter.Host {
    private StoryState state = new StoryState();
    private Interpreter in;
    private int map = 202, unequips, damage, returns;
    private final int[] equipment = {101, 0, 0, 101, 0, 0, 0, 131};

    public StoryState state() { return state; }
    public int currentMap() { return map; }
    public int equipped(int slot) { return equipment[slot]; }
    public boolean actorCondition(int id, int test, int value) { return id == 3 && test == 0; }
    public int gameData(int type, int actor, int property, int room, int event) {
        return type == 3 && property == 2 ? 1 : 0;
    }
    public void hero(String op, int a, int b) {
        if (op.equals("equip")) {
            equipment[a] = b;
            unequips++;
        } else if (op.equals("hp")) damage++;
    }
    public void transfer(int dest, int x, int y, int dir) {
        if (dest == 202) returns++;
        map = dest;
    }
    public void message(String face, int index, int pos, String text, List<String> choices, int cancel) {}

    private void tick() {
        in.tick();
        if (in.awaiting()) in.answer(in.mapId == 202 ? 1 : 0);
        state.checkpointPrologue(in);
    }

    private void restart() {
        var codec = StoryState.TYPE.codecFactory().create(null);
        var data = codec.encodeStart(NbtOps.INSTANCE, state).getOrThrow();
        state = codec.parse(NbtOps.INSTANCE, data).getOrThrow();
        assertNotNull(state.prologue(), in::where);
        var resumed = state.prologue().resume(this);
        assertNotNull(resumed, in::where);
        assertEquals(in.cursors(), resumed.cursors());
        in = resumed;
    }

    private void finish() {
        for (int n = 0; n < 2000 && in.running(); n++) tick();
        assertFalse(in.running(), in::where);
        assertNull(state.prologue());
    }

    @ParameterizedTest @ValueSource(ints = {0, 10, 20})
    void gearAndSoulsReturnOnceAfterTheNoItemsEntrance(int trap) {
        Assumptions.assumeTrue(Files.isDirectory(Path.of(System.getProperty("bs2mc.gameDir", ""), "Data")));
        state.setSw(653, true);
        state.setVar(14, 3);
        state.setVar(862, 3);
        state.add('a', 131, 1);
        state.add('g', 0, 12345);
        var door = StoryData.event(202, 10);
        in = new Interpreter(this, map, 10, state.page(map, door).list());
        state.beginPrologue(in, 1);
        for (int n = 0; n < 500 && state.count('i', 95) == 0; n++) tick();
        assertEquals(1, state.count('i', 95));
        assertEquals(0, unequips);
        restart();
        for (int n = 0; n < 500 && gold() != 0; n++) tick();
        assertEquals(3, unequips);
        assertEquals(12345, state.var(864));
        assertEquals(0, gold());
        assertEquals(2, state.var(772));
        assertEquals(0, state.count('a', 131));
        assertTrue(state.sw(676));
        restart();
        finish();
        assertEquals(1, state.count('i', 95));
        if (trap == 0) {
            in = new Interpreter(this, map, 0, StoryData.common(288).list());
            in.sourceItem(95);
            state.beginPrologue(in, 288);
        } else {
            map = trap == 10 ? 203 : 406;
            state.setSw(852, true);
            state.setSw(787, false);
            var source = StoryData.event(map, trap);
            assertSame(source.pages().get(1), state.page(map, source));
            in = new Interpreter(this, map, trap, source.pages().get(1).list());
            state.beginPrologue(in, 1);
        }
        for (int n = 0; n < 500 && in.running(); n++) {
            tick();
            if (trap == 0 || in.cursors().size() == 3) break;
        }
        assertEquals(0, gold());
        restart();
        for (int n = 0; n < 500 && gold() == 0; n++) tick();
        assertEquals(12345, gold());
        assertTrue(state.sw(676));
        restart();
        finish();
        assertEquals(trap == 0 ? 0 : 1, damage);
        assertEquals(1, returns);
        assertFalse(state.sw(676));
        assertEquals(12345, gold());
        assertEquals(3, unequips);
        assertEquals(1, state.count('w', 101));
        assertEquals(1, state.count('a', 101));
        assertEquals(2, state.count('a', 131));
    }
}
