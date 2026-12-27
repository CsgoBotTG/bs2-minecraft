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
import org.junit.jupiter.params.provider.CsvSource;

class HumptyTest implements Interpreter.Host {
    private StoryState state = new StoryState();
    private int heroLevel = 1, exp, balance = 999999;
    private boolean number;

    public StoryState state() { return state; }
    public int gold() { return balance; }
    public void addGold(int amount) { balance += amount; }
    public int gameData(int type, int actor, int stat, int map, int event) { return heroLevel; }
    public void hero(String what, int amount, int other) {
        if (what.equals("exp")) exp += amount;
    }
    public Interpreter.Battle battle(int t, boolean e, boolean l, boolean b, int m, int id) {
        throw new AssertionError(t);
    }
    public void transfer(int map, int x, int y, int dir) { fail(); }
    public void message(String face, int index, int pos, String text, List<String> options, int cancel) {
        number = cancel == Interpreter.NUMBER_INPUT;
    }

    @BeforeEach void start() {
        Assumptions.assumeTrue(Files.isDirectory(Path.of(System.getProperty("bs2mc.gameDir", ""), "Data")));
        state.setVar(38, 80);
        state.setSelf(146, 5, "C", true);
    }

    private void reload() {
        var codec = StoryState.TYPE.codecFactory().create(null);
        state = codec.parse(NbtOps.INSTANCE, codec.encodeStart(NbtOps.INSTANCE, state).getOrThrow()).getOrThrow();
    }

    private void feed(int amount, boolean restart) {
        var event = StoryData.event(146, 5);
        assertSame(event.pages().get(3), state.page(146, event));
        var in = new Interpreter(this, 146, 5, event.pages().get(3).list());
        state.beginPrologue(in, 3);
        int before = balance;
        for (int i = 0; in.running() && i < 500; i++) {
            in.tick();
            state.checkpointPrologue(in);
            if (!in.awaiting()) continue;
            if (number) assertNull(state.prologue());
            if (restart && balance < before) {
                reload();
                assertNotNull(state.prologue());
                in = state.prologue().resume(this);
                assertNotNull(in);
                restart = false;
                continue;
            }
            in.answer(number ? amount : 0);
        }
        assertFalse(in.running());
        assertFalse(restart);
        assertEquals(before - amount, balance);
        assertFalse(state.hasCompanion(62));
        assertNull(state.prologue());
    }

    @ParameterizedTest @CsvSource({"0,1", "84755,30", "384264,60", "690507,85", "863445,98"})
    void heroAtCapCannotOpenTheNextPage(int amount, int expectedLevel) {
        heroLevel = 99;
        feed(amount, false);
        assertEquals(amount, state.var(37));
        assertEquals(0, exp);
        assertEquals(expectedLevel, state.var(36));
        assertFalse(state.sw(232));
    }

    @Test void splitPaymentAtTheExactThreshold() {
        feed(863445, false);
        reload();
        feed(1, true);
        assertEquals(863446, state.var(37));
        assertEquals(99, state.var(36));
        assertEquals(0, exp);
        var event = StoryData.event(146, 5);
        assertSame(event.pages().get(4), state.page(146, event));
    }
}
