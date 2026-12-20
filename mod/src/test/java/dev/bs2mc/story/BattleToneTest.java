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
    private final List<int[]> flashes = new java.util.ArrayList<>();

    public StoryState state() { return state; }
    public void message(String face, int index, int pos, String text, List<String> choices, int type) {}
    public void transfer(int map, int x, int y, int dir) { fail(); }
    public void screen(String op, int[] args, String name) {
        if (op.equals("tone")) shown = tone.show(args);
        if (op.equals("flash")) flashes.add(args);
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

    @Test void brightTroopFlashesKeepTheirWaitsWithoutCoveringTheBattle() {
        Assumptions.assumeTrue(Files.isDirectory(Path.of(System.getProperty("bs2mc.gameDir", ""), "Data")));
        var transform = StoryData.troop(324).pages().get(2).list();
        var in = new Interpreter(this, 0, 0, transform.subList(0, 5)).troop((code, cmd) -> {});
        for (int i = 0; i < 130 && in.running(); i++) in.tick();
        assertFalse(in.running());
        assertEquals(3, flashes.size());
        for (int i = 0; i < 3; i++)
            assertArrayEquals(new int[]{255, 255, 255, 64, i == 2 ? 67 : 20}, flashes.get(i));
        // The very same 224 on a map and the black transition in T544 remain opaque.
        new Interpreter(this, 1, 1, transform.subList(1, 2)).tick();
        assertArrayEquals(new int[]{255, 255, 255, 255, 20}, flashes.getLast());
        var black = StoryData.troop(544).pages().getFirst().list().subList(5, 6);
        new Interpreter(this, 0, 0, black).troop((code, cmd) -> {}).tick();
        assertArrayEquals(new int[]{0, 0, 0, 255, 20}, flashes.getLast());
    }

    @Test void cutsceneAfterCombatOwnsItsTint() {
        tone.show(new int[]{255, 255, 255, 0, 10});
        tone.map(new int[]{-255, -255, -255, 0, 1});
        assertNull(tone.finish());
    }
}
