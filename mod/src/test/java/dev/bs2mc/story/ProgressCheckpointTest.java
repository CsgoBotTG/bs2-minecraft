package dev.bs2mc.story;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.nbt.NbtOps;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class ProgressCheckpointTest implements Interpreter.Host {
    private StoryState state = new StoryState();
    private Interpreter event;
    private int map, answer;
    private final List<Integer> transfers = new ArrayList<>();

    public StoryState state() { return state; }
    public int currentMap() { return map; }
    public void transfer(int dest, int x, int y, int dir) {
        transfers.add(dest);
        map = dest;
    }
    public void message(String face, int index, int position, String text, List<String> choices, int cancel) {
        answer = event.mapId == 60 && !choices.isEmpty() ? choices.size() - 1 : 0;
    }

    private void start(int source, int id, int page) {
        Assumptions.assumeTrue(Files.isDirectory(Path.of(System.getProperty("bs2mc.gameDir", ""), "Data")));
        map = source;
        var original = StoryData.event(map, id);
        var active = state.page(map, original);
        assertSame(original.pages().get(page), active);
        event = new Interpreter(this, map, id, active.list());
        state.beginPrologue(event, page);
    }

    private void runUntil(java.util.function.BooleanSupplier stopped) {
        for (int n = 0; n < 2000 && event.running() && !stopped.getAsBoolean(); n++) {
            event.tick();
            if (event.awaiting()) event.answer(answer);
            state.checkpointPrologue(event);
        }
        assertTrue(stopped.getAsBoolean(), event::where);
    }

    private void restartAndFinish() {
        var codec = StoryState.TYPE.codecFactory().create(null);
        var data = codec.encodeStart(NbtOps.INSTANCE, state).getOrThrow();
        state = codec.parse(NbtOps.INSTANCE, data).getOrThrow();
        assertNotNull(state.prologue(), event::where);
        event = state.prologue().resume(this);
        assertNotNull(event);
        runUntil(() -> !event.running());
        assertNull(state.prologue());
    }

    @ParameterizedTest @CsvSource({"26,30", "31,83", "134,27", "155,77", "156,44", "174,6"})
    void sixthMemoryCountsAfterItHasAlreadyVanished(int source, int id) {
        state.setVar(38, 0);
        state.setVar(10, 5);
        start(source, id, 0);
        runUntil(() -> state.self(source, id, "A"));
        assertEquals(5, state.var(10));
        assertTrue(state.sw(7));
        var original = StoryData.event(source, id);
        assertSame(original.pages().get(1), state.page(source, original));
        restartAndFinish();
        assertEquals(6, state.var(10));
        assertFalse(state.sw(7));
    }

    @Test void firstMirrorStillClearsTheLockAfterV9HidesIt() {
        state.setVar(38, 0);
        start(2, 58, 1);
        runUntil(() -> state.var(9) == 1);
        assertTrue(state.sw(7));
        assertFalse(state.sw(178));
        restartAndFinish();
        assertEquals(1, state.var(9));
        assertTrue(state.sw(178));
        assertFalse(state.sw(7));
    }

    @Test void leafRingCannotBeGrantedTwice() {
        state.setSw(487, true);
        start(60, 3, 2);
        runUntil(() -> state.count('a', 131) == 1);
        assertFalse(state.sw(488));
        restartAndFinish();
        assertTrue(state.sw(488));
        start(60, 3, 2);
        runUntil(() -> !event.running());
        assertEquals(1, state.count('a', 131));
    }

    @Test void autorunPaysOnceAndReturnsToTheCorrectMap() {
        state.setSw(97, true);
        start(183, 10, 0);
        runUntil(() -> gold() == 10000);
        restartAndFinish();
        assertEquals(10000, gold());
        assertEquals(1, state.count('w', 355));
        assertEquals(List.of(147), transfers);
        assertFalse(state.sw(97));
    }

    @Test void alreadyHiddenChestStillReturnsTheParty() {
        start(327, 2, 0);
        runUntil(() -> state.count('i', 190) == 1);
        assertTrue(state.self(327, 2, "A"));
        restartAndFinish();
        assertEquals(List.of(310), transfers);
        assertTrue(state.sw(885));
        assertEquals(1, state.count('i', 190));
    }

    @Test void laterQuestStageRunsOnceAfterTheRing() {
        state.setVar(883, 3);
        start(320, 119, 1);
        runUntil(() -> state.count('a', 219) == 1);
        assertEquals(3, state.var(883));
        restartAndFinish();
        assertEquals(4, state.var(883));
        assertEquals(1, state.count('a', 219));
    }

    @Test void dialogueFinishesAfterTheItem() {
        state.setSelf(348, 12, "B", true);
        start(348, 12, 2);
        runUntil(() -> state.count('i', 104) == 1);
        assertFalse(state.self(348, 12, "C"));
        restartAndFinish();
        assertTrue(state.self(348, 12, "C"));
        assertEquals(1, state.count('i', 104));
    }

    @Test void itemChoiceCompletesAfterTheCommonEvent() {
        state.setSelf(361, 3, "A", true);
        start(361, 3, 1);
        runUntil(() -> state.count('i', 232) == 1);
        assertFalse(state.sw(906));
        restartAndFinish();
        assertTrue(state.sw(906));
        assertEquals(1, state.count('i', 232));
    }

    @Test void clearingS395StillReturnsToMapNine() {
        state.setSw(395, true);
        start(17, 4, 0);
        runUntil(() -> !state.sw(395));
        assertTrue(transfers.isEmpty());
        int sen = state.var(38);
        restartAndFinish();
        assertEquals(sen, state.var(38));
        assertEquals(List.of(9), transfers);
    }

    @ParameterizedTest @CsvSource({"17", "20", "22"})
    void hiddenAutorunFinishesBothSwitches(int id) {
        state.setSw(219, true);
        state.setSw(196, true);
        start(80, id, 5);
        runUntil(() -> state.sw(221));
        assertFalse(state.sw(194));
        restartAndFinish();
        assertTrue(state.sw(194));
        assertFalse(state.sw(196));
    }

    @ParameterizedTest @CsvSource({"1,false", "3,true", "5,false"})
    void hiddenSceneStillReturnsToTheHotel(int phase, boolean alternate) {
        state.setSw(7, true);
        state.setSw(474, alternate);
        start(199, 2, 0);
        runUntil(() -> state.var(45) == phase);
        var source = StoryData.event(199, 2);
        assertSame(source.pages().get(phase), state.page(199, source));
        restartAndFinish();
        assertEquals(List.of(199, 199, 199, 112), transfers);
        assertTrue(state.sw(558));
        assertEquals(alternate, state.sw(572));
        assertFalse(state.sw(7));
        assertTrue(state.sw(18));
    }

    public java.util.function.BooleanSupplier route(int target, dev.bs2mc.data.RObject route, int room, int id) {
        // Pause the two waited routes that separate the stage change from S7 cleanup.
        if (room == 53 && id == 11 && target == 0 && state.var(97) == 8
                || room == 320 && id == 119 && target == 124) return () -> false;
        return null;
    }

    @ParameterizedTest @CsvSource({"53,11,4,97,7,8", "320,119,0,883,2,3", "352,5,0,889,3,5"})
    void hiddenStageStillReleasesS7(int room, int id, int page, int variable, int before, int after) {
        state.setVar(variable, before);
        start(room, id, page);
        runUntil(() -> state.var(variable) == after);
        assertTrue(state.sw(7));
        restartAndFinish();
        assertFalse(state.sw(7));
        assertEquals(after, state.var(variable));
        if (room == 320) assertTrue(state.sw(896));
    }
}
