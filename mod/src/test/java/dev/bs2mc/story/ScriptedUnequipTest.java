package dev.bs2mc.story;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class ScriptedUnequipTest implements Interpreter.Host {
    private final StoryState state = new StoryState();
    private final int[] equipment = new int[8];
    private int writes;

    public StoryState state() { return state; }
    public boolean actorCondition(int id, int test, int value) { return id == 3 && test == 0; }
    public int equipped(int slot) { return equipment[slot]; }
    public void hero(String op, int slot, int item) {
        assertEquals("equip", op);
        writes++;
        equipment[slot] = item;
    }
    public void transfer(int map, int x, int y, int dir) { fail(); }
    public void message(String face, int index, int pos, String text, List<String> options, int cancel) { fail(); }

    @BeforeEach void setup() {
        Assumptions.assumeTrue(Files.isDirectory(Path.of(System.getProperty("bs2mc.gameDir", ""), "Data")));
        equipment[0] = 101;
        equipment[3] = 101;
        equipment[7] = 131;
    }

    private void common(int id) {
        var in = new Interpreter(this, 202, 0, StoryData.common(id).list());
        for (int i = 0; i < 200 && in.running(); i++) in.tick();
        assertFalse(in.running(), in::where);
    }

    @Test void stashCountsWornCopiesBeforeClearingTheBag() {
        state.add('a', 131, 1);
        common(266);
        assertEquals(1, state.var(327));
        assertEquals(1, state.var(742));
        assertEquals(2, state.var(772));
        assertEquals(3, writes);
        common(267);
        assertEquals(0, state.count('w', 101));
        assertEquals(0, state.count('a', 101));
        assertEquals(0, state.count('a', 131));
        common(268);
        assertEquals(1, state.count('w', 101));
        assertEquals(1, state.count('a', 101));
        assertEquals(2, state.count('a', 131));
        assertArrayEquals(new int[8], equipment);
    }

    @Test void onlyTheRequestedSlotsReturnToTheBagOnce() {
        common(350);
        assertEquals(1, state.count('a', 101));
        assertEquals(0, equipment[3]);
        assertEquals(131, equipment[7]);
        common(292);
        common(292);
        assertEquals(1, state.count('a', 131));
        assertEquals(0, equipment[7]);
        assertEquals(101, equipment[0]);
        assertEquals(2, writes);
    }

    @Test void noRoomToUnequip() {
        state.add('a', 101, 99);
        common(350);
        assertEquals(101, equipment[3]);
        assertEquals(99, state.count('a', 101));
        assertEquals(0, writes);
    }
}
