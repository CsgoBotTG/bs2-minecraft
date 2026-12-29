package dev.bs2mc.story;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;

class Walk2Wipe5ATest implements Interpreter.Host {
    private final StoryState state = new StoryState();
    private final List<String> effects = new ArrayList<>();

    public StoryState state() { return state; }
    public void message(String face, int index, int pos, String text, List<String> choices, int cancel) {}
    public void transfer(int map, int x, int y, int dir) {
        assertFalse(state.hasCompanion(67));
        effects.add("map " + map);
    }
    public void screen(String op, int[] args, String name) {
        if (op.equals("fade")) effects.add("fade " + args[0]);
    }

    @Test void soloDefeat() { dismissalBeforeDeathDoesNotExposeTheArena(0); }
    @Test void companionDefeat() { dismissalBeforeDeathDoesNotExposeTheArena(1); }

    void dismissalBeforeDeathDoesNotExposeTheArena(int page) {
        Assumptions.assumeTrue(Files.isDirectory(Path.of(System.getProperty("bs2mc.gameDir", ""), "Data")));
        var list = StoryData.event(65, 62).pages().get(page).list();
        int at = 0;
        while (list.get(at).code() != 301) at++;
        state.companion(67, page == 1);
        var cursor = new BattleCheckpoint.Cursor(at, BattleCheckpoint.Cursor.layout(list), Map.of(), Map.of());
        var runner = new Interpreter(this, 65, 62, list);
        assertTrue(runner.restoreStack(List.of(cursor)));
        var saved = runner.checkpoint(65, page, 222);
        assertTrue(StoryState.bossContinuation(saved));
        assertTrue(PartyDeath.deathTransfer(saved));
        var loss = Interpreter.resumeBattle(this, saved, saved.root());
        assertNotNull(loss);
        assertTrue(loss.resumeDefeat());
        for (int i = 0; i < 500 && loss.running(); i++) {
            loss.tick();
            if (loss.awaiting()) loss.answer(0);
        }
        assertFalse(loss.running(), loss::where);
        assertEquals(List.of("fade 0", "map 101", "fade 255"), effects);
        assertFalse(state.sw(471));
    }
}
