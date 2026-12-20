package dev.bs2mc.story;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.nbt.NbtOps;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;

class PrologueCheckpointTest implements Interpreter.Host {
    private StoryState state = new StoryState();
    private Interpreter event;
    private int input, selections, fallChecks;
    private boolean falling;
    private final List<Integer> transfers = new ArrayList<>();
    private final List<String> cues = new ArrayList<>();

    public StoryState state() { return state; }
    public void message(String face, int index, int pos, String text, List<String> choices, int cancel) {
        input = cancel;
        cues.add("message");
    }
    public void audio(String kind, dev.bs2mc.data.RObject file, int fade) {
        if (kind.equals("se") && file != null && file.s("name").equals("崩れる２")) cues.add("collapse");
    }
    public void screen(String op, int[] args, String name) {
        if (op.equals("shake")) cues.add(op);
        if (op.equals("fade") && args[0] == 0) cues.add("blackout");
    }
    public boolean prologueFallDone() {
        fallChecks++;
        return !falling;
    }
    public void transfer(int map, int x, int y, int dir) { transfers.add(map); }
    public void hero(String what, int actor, int op) {
        if (what.equals("party") && op == 0) selections++;
    }
    public int animation(int target, int id, int map, int actor) { return 5; }
    public int gameData(int type, int a, int b, int map, int actor) {
        if (type == 7 && a == 0) return transfers.getLast();
        if (type == 5 && a == -1) return b == 0 ? 20 : 60;
        return 0;
    }

    private void start(int map, int id, int page) {
        Assumptions.assumeTrue(Files.isDirectory(Path.of(System.getProperty("bs2mc.gameDir", ""), "Data")));
        var root = StoryData.event(map, id).pages().get(page);
        event = new Interpreter(this, map, id, root.list());
        state.beginPrologue(event, page);
        assertNotNull(state.prologue());
    }

    private void reload() {
        var codec = StoryState.TYPE.codecFactory().create(null);
        var saved = codec.encodeStart(NbtOps.INSTANCE, state).getOrThrow();
        state = codec.parse(NbtOps.INSTANCE, saved).getOrThrow();
        event = state.prologue().resume(this);
        assertNotNull(event);
    }

    private void tick() {
        event.tick();
        state.checkpointPrologue(event);
    }

    private void answer() {
        if (input == Interpreter.NAME_INPUT) event.answerText("Генри");
        else event.answer(0);
        state.checkpointPrologue(event);
    }

    private void until(int index) {
        for (int n = 0; n < 500 && event.running(); n++) {
            tick();
            if (event.running() && state.prologue().frames().getFirst().index() == index) return;
            if (event.awaiting()) answer();
        }
        fail("Never reached #" + index);
    }

    private void finish() {
        for (int n = 0; n < 500 && event.running(); n++) {
            tick();
            if (event.awaiting()) answer();
        }
        assertFalse(event.running());
        assertNull(state.prologue());
    }

    @Test void bookcaseReturnsToTheLibraryOnceEvenWhenTheAutorunHasHiddenItself() {
        state.setSw(7, true);
        state.setSw(391, true);
        start(155, 66, 0);
        assertFalse(PrologueCheckpoint.supports(155, 66, 1));
        assertFalse(PrologueCheckpoint.supports(155, 67, 0));
        assertFalse(PrologueCheckpoint.supports(154, 66, 0));
        until(9);
        reload();
        assertEquals(0, event.cursors().getFirst().index()); // replay e7's visual opening
        until(11); // S392 has already selected the empty page, but 201 has not moved the party yet.
        assertTrue(state.sw(392));
        assertEquals(0, state.page(155, StoryData.event(155, 66)).trigger());
        assertTrue(transfers.isEmpty());
        reload();
        until(12);
        assertEquals(List.of(154), transfers);
        assertTrue(state.sw(7));
        reload();
        finish();
        assertFalse(state.sw(7));
        assertEquals(List.of(154), transfers);
        assertEquals(1, state.page(155, StoryData.event(155, 67)).trigger());
    }

    @Test void nameInputReopensAndRevealsDoNotAccumulate() {
        start(7, 1, 0);
        until(8);
        assertTrue(event.awaiting());
        reload();
        input = 0;
        tick();
        assertTrue(event.awaiting());
        assertEquals(Interpreter.NAME_INPUT, input);
        answer();
        until(105);
        assertEquals(2, state.var(54));
        reload();
        finish();
        assertEquals("Генри", state.name(1));
        assertEquals(9, state.var(54));
        assertTrue(state.self(7, 1, "A"));
    }

    @Test void restartingAfterTheGrantAndAfterStatuesDisappearPreservesOneReward() {
        state.setSelf(7, 1, "A", true);
        state.setVar(54, 9);
        state.setName(1, "Генри");
        start(7, 10, 0);
        until(25);
        assertEquals(10, state.count('i', 3));
        reload();
        until(29);
        assertNull(state.page(7, StoryData.event(7, 10)));
        assertFalse(state.sw(102));
        reload();
        finish();
        assertEquals(1, selections);
        assertEquals(10, state.count('i', 3));
        assertEquals(5, state.count('i', 30));
        assertEquals("Генри", state.name(9));
        assertTrue(state.sw(102));
        assertEquals(List.of(7), transfers);
    }

    @Test void choosingThiefBeforeShutdownOnlyAddsSoulsOnce() {
        state.setSelf(7, 1, "A", true);
        state.setVar(54, 9);
        start(7, 4, 0);
        until(17);
        assertEquals(1000, gold());
        reload();
        until(18);
        reload();
        finish();
        assertEquals(1000, gold());
        assertEquals(1, selections);
        assertTrue(state.sw(102));
    }

    @Test void transferIsRetriedOnlyBeforeTheMidpoint() {
        state.setSw(102, true);
        start(7, 1, 2);
        until(60);
        assertEquals(1, state.count('i', 67));
        reload();
        until(61);
        assertEquals(List.of(110), transfers);
        reload();
        finish();
        assertEquals(List.of(110), transfers);
        assertEquals(1, state.count('i', 67));
        assertEquals(100, state.var(38));
    }

    @Test void skipResumesEvenAfterThePageAndMapHaveChanged() {
        start(110, 8, 0);
        until(20);
        assertEquals(1, state.var(8));
        reload();
        until(30);
        assertEquals(List.of(1), transfers);
        assertFalse(state.sw(18));
        reload();
        finish();
        assertEquals(List.of(1), transfers);
        assertTrue(state.sw(18));
        assertEquals(20, state.var(29));
        assertEquals(60, state.var(30));
        assertEquals(1, state.var(31));
        assertEquals(0, fallChecks);
    }

    @Test void saveDuringFallPreservesTheBlackoutAndPoemOrder() {
        falling = true;
        start(99, 2, 0);
        until(4);
        assertEquals(List.of("collapse", "shake"), cues);
        assertEquals(1, fallChecks);
        assertFalse(state.prologue().inAbyssBlackout());
        reload();
        tick();
        assertEquals(2, fallChecks);
        assertFalse(event.awaiting());
        assertEquals(List.of("collapse", "shake"), cues);

        falling = false;
        until(5);
        assertTrue(state.prologue().inAbyssBlackout());
        reload();
        finish();
        assertEquals(List.of("collapse", "shake", "blackout", "message", "message", "message", "blackout"), cues);
        assertEquals(List.of(1), transfers);
        assertEquals(3, fallChecks);
    }

    @Test void theSecondPoemReopensWithoutReturningToTheFirst() {
        start(99, 2, 0);
        until(14);
        assertTrue(event.awaiting());
        reload();
        tick();
        assertTrue(event.awaiting());
        assertEquals(14, state.prologue().frames().getFirst().index());
        answer();
        until(25);
        reload();
        finish();
        assertEquals(List.of(1), transfers);
        assertTrue(state.sw(18) && state.sw(19));
        assertEquals(1, state.var(31));
    }

    @Test void invalidOrDiscardedPageCannotRun() throws Exception {
        start(7, 1, 0);
        var frames = state.prologue().frames();
        assertNull(new PrologueCheckpoint(7, 1, 2, frames).resume(this));
        assertNull(new PrologueCheckpoint(7, 1, -1, frames).resume(this));
        assertFalse(state.beginNewGame(false, () -> fail()));
        assertTrue(state.beginNewGame(true, () -> {}));
        assertNull(state.prologue());
    }
}
