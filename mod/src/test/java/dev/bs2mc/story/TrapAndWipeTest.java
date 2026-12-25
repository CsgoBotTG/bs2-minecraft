package dev.bs2mc.story;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class TrapAndWipeTest implements Interpreter.Host {
    private final StoryState state = new StoryState();
    private final List<String> effects = new ArrayList<>();
    private boolean god;
    private int hpChange, hpReads, messages;

    @BeforeEach void game() {
        Assumptions.assumeTrue(Files.isDirectory(Path.of(System.getProperty("bs2mc.gameDir", ""), "Data")));
    }

    public StoryState state() { return state; }
    public boolean protectsFall() { return god; }
    public void hero(String what, int amount, int mayKill) {
        if (what.equals("hp")) hpChange += amount;
    }
    public int gameData(int type, int a, int b, int map, int event) {
        if (type == 3 && a == 2 && b == 2) {
            hpReads++;
            return 500;
        }
        return 0;
    }
    public void message(String face, int index, int pos, String text, List<String> choices, int cancel) {
        messages++;
    }
    public void transfer(int map, int x, int y, int dir) { effects.add("map " + map); }
    public void screen(String op, int[] args, String name) {
        if (op.equals("fade")) effects.add("fade " + args[0]);
        if (op.equals("flash")) effects.add("flash");
    }

    @Test void gearsRespectOnlyTheInitiatorsOverrideAndNeverRunAStaleOneHpDeathCheck() {
        state.setVar(14, 2);
        state.setVar(12, 1);
        god = true;
        for (int id : List.of(5, 11, 23, 24, 25, 26, 28, 29, 30, 31, 32, 33, 34, 35, 36, 37)) {
            var p = state.page(157, StoryData.event(157, id));
            var hit = new Interpreter(this, 157, id, p.list());
            hit.tick();
            assertFalse(hit.running(), hit::where);
        }
        assertEquals(16, effects.size());
        assertTrue(effects.stream().allMatch("flash"::equals));
        assertEquals(0, hpChange);
        assertEquals(0, hpReads);
        assertEquals(1, state.var(12));
        assertFalse(state.sw(31));
        assertEquals(0, messages);

        god = false;
        var gear = StoryData.event(157, 5);
        new Interpreter(this, 157, 5, state.page(157, gear).list()).tick();
        assertEquals(-500, hpChange);
        assertEquals(1, hpReads);
        assertEquals(500, state.var(12));
        state.setSw(31, true);
        new Interpreter(this, 157, 5, state.page(157, gear).list()).tick();
        assertEquals(-500, hpChange);

        // A different event uses the same amount and CE56, without the clock tower's gear.
        god = true;
        state.setSw(852, true);
        new Interpreter(this, 203, 10, state.page(203, StoryData.event(203, 10)).list()).tick();
        assertEquals(-1000, hpChange);
    }

    @Test void secondGearHitLeavesExactlyOneRpgHpSoTheOriginalDeathEventCanRun() {
        state.setVar(14, 2);
        var host = new Interpreter.Host() {
            float health = 20;
            boolean recovered;
            public StoryState state() { return state; }
            public void hero(String what, int amount, int mayKill) {
                if (what.equals("hp")) health = StoryRunner.scriptHealth(health, 20, 638, amount, mayKill != 0);
            }
            public int gameData(int type, int a, int b, int map, int event) {
                return type == 3 && a == 2 && b == 2 ? Math.round(health / 20 * 638) : 0;
            }
            public void recover(int actor) { recovered = true; }
            public void message(String face, int index, int pos, String text, List<String> choices, int cancel) {}
            public void transfer(int map, int x, int y, int dir) {}
        };
        var blade = state.page(157, StoryData.event(157, 11)).list();
        new Interpreter(host, 157, 11, blade).tick();
        assertEquals(138, state.var(12));
        assertFalse(host.recovered);
        new Interpreter(host, 157, 11, blade).tick();
        assertEquals(1, state.var(12));
        assertTrue(host.recovered); // CE56 calls CE11, including command 314.
        assertEquals(0, StoryRunner.scriptHealth(20, 20, 638, -638, true));
        assertEquals(20, StoryRunner.scriptHealth(18, 20, 638, 500, false));
    }

    private BattleCheckpoint atFight(int map, int id, int page) {
        var list = StoryData.event(map, id).pages().get(page).list();
        int at = 0;
        while (list.get(at).code() != 301) at++;
        var cursor = new BattleCheckpoint.Cursor(at, BattleCheckpoint.Cursor.layout(list), Map.of(), Map.of());
        var runner = new Interpreter(this, map, id, list);
        assertTrue(runner.restoreStack(List.of(cursor)));
        return runner.checkpoint(map, page, list.get(at).i(1));
    }

    @Test void onlyAnImmediateDeathTransferKeepsTheWipeDark() {
        assertTrue(PartyDeath.deathTransfer(atFight(5, 8, 0)));
        assertTrue(PartyDeath.deathTransfer(atFight(52, 23, 0)));
        assertTrue(PartyDeath.deathTransfer(atFight(52, 23, 1)));
        assertTrue(PartyDeath.deathTransfer(atFight(85, 9, 0)));
        assertFalse(PartyDeath.deathTransfer(atFight(5, 86, 0))); // CE68, abduction
        assertFalse(PartyDeath.deathTransfer(atFight(45, 12, 1))); // scripted loss in place
        assertFalse(PartyDeath.deathTransfer(null));
    }

    @Test void firstBossLossTransfersOnceBeforeRevealingTheWorld() {
        var saved = atFight(52, 23, 0);
        var event = Interpreter.resumeBattle(this, saved, saved.root());
        assertNotNull(event);
        assertTrue(event.resumeDefeat());
        for (int i = 0; i < 500 && event.running(); i++) {
            event.tick();
            if (event.awaiting()) event.answer(0);
        }
        assertFalse(event.running(), event::where);
        assertEquals(List.of("fade 0", "map 101", "fade 255"), effects);
        assertTrue(state.self(52, 23, "A"));
        assertTrue(state.sw(28));
        assertEquals(1, state.var(39));
    }
}
