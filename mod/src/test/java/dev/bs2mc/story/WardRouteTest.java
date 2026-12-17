package dev.bs2mc.story;

import static org.junit.jupiter.api.Assertions.*;

import dev.bs2mc.data.RObject;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;
import net.minecraft.nbt.NbtOps;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Original events with simulated travel between triggers, player movement, choices and combat outcome. */
class WardRouteTest implements Interpreter.Host {
    private StoryState state = new StoryState();
    private Interpreter scene;
    private int map, x, y, facing = 8, choice, outcome, battles, flashes;
    private boolean restored;
    private final List<Integer> signs = new ArrayList<>();

    @BeforeEach void init() {
        Assumptions.assumeTrue(Files.isDirectory(Path.of(System.getProperty("bs2mc.gameDir", ""), "Data")));
        state.setVar(38, 100);
    }
    @AfterEach void reset() { EventMotion.reset(); }
    @Override public StoryState state() { return state; }
    @Override public int currentMap() { return map; }
    @Override public int gameData(int type, int a, int b, int m, int event) {
        if (type == 5 && a == -1) return b == 2 ? facing : b == 1 ? y : x;
        if (type == 7 && a == 0) return map;
        return 0;
    }
    @Override public void transfer(int dest, int toX, int toY, int dir) {
        map = dest;
        x = toX;
        y = toY;
        EventMotion.reset();
    }
    @Override public void message(String face, int index, int position, String text, List<String> choices, int cancel) {}
    @Override public void screen(String op, int[] args, String name) {
        if (op.equals("flash") && map == 66) flashes++;
    }
    @Override public BooleanSupplier route(int target, RObject route, int on, int id) {
        if (target < 0) return null;
        var actor = StoryData.event(on, target == 0 ? id : target);
        return EventMotion.start(on, actor, state.page(on, actor), route);
    }
    @Override public void balloon(int target, int sign, int on, int event) {
        if (on == 85 && event == 9) {
            assertEquals(7, target);
            signs.add(sign);
        }
    }
    @Override public Interpreter.Battle battle(int troop, boolean escape, boolean lose, boolean boss, int on, int id) {
        assertEquals(181, troop);
        assertTrue(boss && !escape && lose);
        assertEquals(List.of(8, 1), signs);
        assertArrayEquals(new int[] {12, 17}, EventMotion.cell(85, 7));
        assertEquals(1, ++battles);
        state.setBattle(scene.checkpoint(on, 0, troop));
        return () -> outcome;
    }
    @Override public void battleOver(int result) { state.finishBattle(result); }

    private void saveLoad() {
        var codec = StoryState.TYPE.codecFactory().create(null);
        var saved = codec.encodeStart(NbtOps.INSTANCE, state).getOrThrow();
        state = codec.parse(NbtOps.INSTANCE, saved).getOrThrow();
        EventMotion.reset();
    }

    private void play(int on, int id) {
        assertEquals(on, map);
        var event = StoryData.event(on, id);
        var page = state.page(on, event);
        assertNotNull(page, on + "/e" + id);
        scene = new Interpreter(this, on, id, page.list());
        for (int tick = 0; tick < 1800 && scene.running(); tick++) {
            scene.tick();
            state.checkpointOutcome(scene);
            if (scene.awaiting()) {
                if (battles > 0 && !restored) {
                    assertEquals(0, scene.skipped(), () -> scene.skippedKinds().toString());
                    saveLoad();
                    var checkpoint = state.afterBattle();
                    assertNotNull(checkpoint);
                    scene = Interpreter.resumeOutcome(this, checkpoint, checkpoint.root());
                    assertNotNull(scene);
                    restored = true;
                } else scene.answer(choice);
            }
            EventMotion.tick(map, state, List.of());
        }
        assertFalse(scene.running(), scene::where);
        assertEquals(0, scene.skipped(), () -> scene.skippedKinds().toString());
    }
    private void at(int dest, int toX, int toY) {
        assertEquals(List.of(dest, toX, toY), List.of(map, x, y));
    }

    @Test void streetToLeverAndEdithWithSummonAndReloadDuringVictory() {
        map = 5;
        play(5, 23);
        at(12, 14, 23);
        facing = 2;
        play(12, 3);
        assertEquals(0, state.var(34));
        facing = 8;
        for (int i = 1; i <= 22; i++) {
            play(12, 3);
            assertEquals(i, state.var(34));
            assertEquals(12, map);
        }
        saveLoad();
        play(12, 3);
        at(66, 21, 43);
        assertNull(state.page(66, StoryData.event(66, 25)));
        play(66, 24);
        at(67, 53, 23);
        choice = 1;
        play(67, 21);
        assertFalse(state.sw(84));
        choice = 0;
        play(67, 21);
        assertTrue(state.sw(84) && state.sw(42) && state.sw(34));
        saveLoad();
        play(67, 7);
        at(66, 40, 34);
        play(66, 25);
        at(68, 10, 9);
        play(68, 2);
        at(69, 5, 18);
        play(69, 57);
        assertTrue(state.self(69, 57, "A"));
        play(69, 57);
        at(22, 13, 15);
        play(22, 3);
        assertEquals(1, state.var(40));
        play(22, 5);
        at(69, 41, 41);
        play(69, 12);
        at(69, 30, 38);
        play(69, 14);
        at(85, 12, 117);
        state.setSw(4, true);
        play(85, 6);
        assertTrue(state.sw(86));
        choice = 1;
        play(85, 2);
        assertFalse(EventMotion.of(85, StoryData.event(85, 2), state.page(85, StoryData.event(85, 2))).through);
        choice = 0;
        play(85, 2);
        assertTrue(EventMotion.of(85, StoryData.event(85, 2), state.page(85, StoryData.event(85, 2))).through);
        play(85, 9);
        assertTrue(restored && state.sw(85));
        assertFalse(state.sw(7) || state.pendingEncounter());
        saveLoad();
        play(85, 9);
        assertEquals(1, state.count('i', 205));
        assertEquals(1, state.var(11));
        play(85, 3);
        at(69, 30, 23);
        play(69, 57);
        play(22, 3);
        assertEquals(2, state.var(40));
    }

    @Test void firstLossClearsSummonAndResumesDeathEvent() {
        map = 85;
        outcome = 2;
        state.setSw(86, true);
        play(85, 9);
        assertTrue(restored);
        at(101, 21, 32);
        assertFalse(state.pendingEncounter() || state.sw(7) || state.sw(85) || state.sw(86));
        assertEquals(0, state.count('i', 205));
        assertEquals(0, state.var(11));
        assertEquals(1, state.var(39));
    }

    @Test void alternateEntranceAndOneShotScare() {
        map = 12;
        state.setSw(14, true);
        state.setSw(42, true);
        play(12, 3);
        at(66, 21, 43);
        assertFalse(state.sw(42));
        assertEquals(0, state.var(34));
        play(66, 52);
        saveLoad();
        play(66, 53);
        play(66, 54);
        assertTrue(state.sw(455));
        assertEquals(1, flashes);
    }

    @Test void houseDependsOnSenAndPreviousVisit() {
        for (int sen : new int[]{99, 100}) for (boolean visited : new boolean[]{true, false}) {
            map = 68;
            state.setVar(38, sen);
            state.setSw(224, visited);
            play(68, 6);
            if (sen == 100 && !visited) at(20, 19, 41);
            else at(70, 14, 28);
        }
    }
}
