package dev.bs2mc.story;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class BattleToneTest implements Interpreter.Host {
    private final StoryState state = new StoryState();
    private final BattleTone tone = new BattleTone();
    private int[] shown;

    public StoryState state() { return state; }
    public void message(String face, int index, int pos, String text, List<String> choices, int type) {}
    public void transfer(int map, int x, int y, int dir) { fail(); }
    public void screen(String op, int[] args, String name) {
        if (op.equals("tone")) shown = tone.show(args);
    }

    private void play(int troop, int page) {
        shown = null;
        var list = StoryData.troop(troop).pages().get(page).list();
        var in = new Interpreter(this, 0, 0, list).troop((code, cmd) -> {});
        for (int i = 0; i < 80 && in.running(); i++) {
            in.tick();
            if (in.awaiting()) in.answer(0);
        }
        assertFalse(in.running(), in::where);
        assertNotNull(shown);
    }

    @Test void victoryOrInterruptionBeforeTurnTenRestoresMapColorOnlyOnce() {
        Assumptions.assumeTrue(Files.isDirectory(Path.of(System.getProperty("bs2mc.gameDir", ""), "Data")));
        for (int id : new int[]{187, 544}) {
            tone.map(new int[]{-34, -20, 0, 12, 0});
            play(id, 1);
            assertArrayEquals(new int[]{255, 255, 255, 0, 10}, shown);
            assertArrayEquals(new int[]{-34, -20, 0, 12, 10}, tone.finish());
            assertNull(tone.finish());
            play(id, 1);
            play(id, 2);
            assertArrayEquals(new int[]{-34, -20, 0, 12, 10}, shown);
            assertNull(tone.finish());
        }
    }

    @Test void cutsceneAfterCombatOwnsItsTint() {
        tone.show(new int[]{255, 255, 255, 0, 10});
        tone.map(new int[]{-255, -255, -255, 0, 1});
        assertNull(tone.finish());
    }
}
