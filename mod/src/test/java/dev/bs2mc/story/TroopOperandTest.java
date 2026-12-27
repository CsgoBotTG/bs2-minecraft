package dev.bs2mc.story;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;

class TroopOperandTest implements Interpreter.Host, Interpreter.Troop {
    private final StoryState state = new StoryState();
    private final List<Integer> damage = new ArrayList<>();
    public StoryState state() { return state; }
    public void transfer(int map, int x, int y, int dir) { fail(); }
    public void message(String face, int index, int pos, String text, List<String> choices, int cancel) { fail(); }
    public int gameData(int type, int actor, int param, int map, int event) {
        assertEquals(List.of(3, 2, 0), List.of(type, actor, param));
        return 3;
    }
    @Override public int enemyData(int slot, int param) {
        assertEquals(0, slot);
        return param == 0 ? 101 : 37;
    }
    public void command(int code, StoryData.Cmd cmd) {
        if (code == 331) damage.add(state.var(cmd.i(3)));
    }

    @Test void backstabUsesHalfCurrentHpAndTenTimesLevelOnce() {
        Assumptions.assumeTrue(Files.isDirectory(Path.of(System.getProperty("bs2mc.gameDir", ""), "Data")));
        state.setVar(14, 2);
        state.setSw(6, true);
        var event = new Interpreter(this, 0, 0, StoryData.troop(1).pages().getFirst().list()).troop(this);
        for (int i = 0; i < 50 && event.running(); i++) event.tick();
        assertFalse(event.running());
        assertEquals(List.of(80), damage);
        assertFalse(state.sw(6));
        assertTrue(event.skippedKinds().isEmpty());
    }

    @Test void victoriaReadsAttackAndMissingTroopReturnsZero() {
        Assumptions.assumeTrue(Files.isDirectory(Path.of(System.getProperty("bs2mc.gameDir", ""), "Data")));
        var atk = StoryData.common(182).list().stream().filter(c -> c.code() == 122 && c.i(3) == 3
                && c.i(4) == 4 && c.i(6) == 4).findFirst().orElseThrow();
        state.setVar(85, 1);
        new Interpreter(this, 0, 0, List.of(atk)).troop(this).tick();
        assertEquals(38, state.var(85));
        new Interpreter(this, 1, 1, List.of(atk)).tick();
        assertEquals(38, state.var(85));
    }
}
