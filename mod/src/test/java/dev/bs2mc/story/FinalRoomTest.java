package dev.bs2mc.story;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.nbt.NbtOps;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** Scripted transfers and encounter branches with simulated movement and fight results. */
class FinalRoomTest implements Interpreter.Host {
    private StoryState state = new StoryState();
    private Interpreter scene;
    private int map = 372, fights, losses;
    private boolean choosing;
    private final List<Integer> stops = new ArrayList<>();
    private List<Integer> landing;

    public StoryState state() { return state; }
    public int currentMap() { return map; }
    public void transfer(int dest, int x, int y, int dir) {
        map = dest;
        stops.add(dest);
        landing = List.of(dest, x, y, dir);
    }
    public void message(String face, int index, int pos, String text, List<String> options, int cancel) {
        choosing = !options.isEmpty();
    }
    public Interpreter.Battle battle(int troop, boolean escape, boolean lose, boolean boss, int on, int id) {
        assertEquals(List.of(374, 74, 620), List.of(on, id, troop));
        assertFalse(escape);
        assertTrue(lose);
        state.setBattle(scene.checkpoint(on, 0, troop));
        fights++;
        return () -> fights <= losses ? 2 : 0;
    }
    public void battleOver(int result) { state.finishBattle(result); }

    private void restart() {
        var codec = StoryState.TYPE.codecFactory().create(null);
        var data = codec.encodeStart(NbtOps.INSTANCE, state).getOrThrow();
        state = codec.parse(NbtOps.INSTANCE, data).getOrThrow();
        var saved = state.afterBattle();
        assertNotNull(saved, scene::where);
        scene = Interpreter.resumeOutcome(this, saved, saved.root());
        assertNotNull(scene);
    }

    private void play(int id, int restartOn, int... answers) {
        var page = state.page(map, StoryData.event(map, id));
        scene = new Interpreter(this, map, id, page.list());
        boolean resumed = false;
        int next = 0;
        for (int tick = 0; tick < 3000 && scene.running(); tick++) {
            scene.tick();
            state.checkpointOutcome(scene);
            if (!resumed && restartOn != 0 && map == restartOn && fights == 1
                    && (map != 374 || state.sw(1050) || losses > 0 && scene.awaiting() && choosing)) {
                restart();
                resumed = true;
                continue;
            }
            if (scene.awaiting()) {
                if (choosing) assertTrue(next < answers.length, scene::where);
                scene.answer(choosing ? answers[next++] : 0);
                state.checkpointOutcome(scene);
            }
        }
        assertFalse(scene.running(), scene::where);
        assertEquals(answers.length, next);
        assertEquals(restartOn != 0, resumed);
        assertFalse(state.pendingEncounter());
    }

    @BeforeEach void enter() {
        Assumptions.assumeTrue(Files.isDirectory(Path.of(System.getProperty("bs2mc.gameDir", ""), "Data")));
        play(15, 0);
        assertEquals(373, map);
        play(2, 0);
        assertEquals(List.of(374, 17, 13, 8), landing);
        assertEquals(2, state.var(897));
        assertFalse(state.sw(1049));
        for (int id : List.of(2, 3)) {
            var event = StoryData.event(373, id);
            assertSame(event.pages().getLast(), state.page(373, event));
        }
        assertEquals(3, state.page(374, StoryData.event(374, 74)).trigger());
        stops.clear();
    }

    @ParameterizedTest @ValueSource(ints = {0, 392, 401, 374})
    void theMontageEndsOnceWithoutAnotherBattle(int restartOn) {
        play(74, restartOn, 0);
        assertEquals(1, fights);
        assertEquals(List.of(392, 393, 394, 395, 396, 398, 399, 400, 402, 401, 374, 390), stops);
        assertEquals(List.of(390, 24, 34, 2), landing);
        assertTrue(state.sw(1050));
        assertEquals(9, state.var(899));
    }

    @Test void decliningBeforeTheBattleUsesTheOtherArrivalCell() {
        play(74, 0, 1);
        assertEquals(0, fights);
        assertEquals(List.of(387, 11, 10, 0), landing);
    }

    @Test void defeatStillNeedsBothConfirmationsAfterRestart() {
        losses = 1;
        play(74, 374, 0, 1, 1);
        assertEquals(1, fights);
        assertEquals(List.of(387, 12, 10, 0), landing);
        assertFalse(state.sw(1050));
    }

    @Test void explicitlyRetryingAfterDefeatStartsExactlyOneMoreFight() {
        losses = 1;
        play(74, 374, 0, 0, 0);
        assertEquals(2, fights);
        assertEquals(List.of(390, 24, 34, 2), landing);
        assertEquals(9, state.var(899));
    }
}
