package dev.bs2mc.story;

import static org.junit.jupiter.api.Assertions.*;

import dev.bs2mc.data.RObject;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.function.BooleanSupplier;
import net.minecraft.nbt.NbtOps;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class DialogueCheckpointTest implements Interpreter.Host {
    private StoryState state = new StoryState();
    private Interpreter in;
    private record Prompt(String face, int index, int position, String text, List<String> answers, int cancel) {}
    private Prompt prompt;

    @BeforeEach void gameData() {
        Assumptions.assumeTrue(Files.isDirectory(Path.of(System.getProperty("bs2mc.gameDir", ""), "Data")));
    }

    public StoryState state() { return state; }
    public int currentMap() { return in.mapId; }
    public void transfer(int map, int x, int y, int direction) { fail("Unexpected transfer"); }
    public void message(String face, int index, int pos, String text, List<String> choices, int cancel) {
        prompt = new Prompt(face, index, pos, text, choices, cancel);
    }

    private void start(int map, int event) {
        var source = StoryData.event(map, event);
        var page = state.page(map, source);
        in = new Interpreter(this, map, event, page.list());
        state.beginPrologue(in, source.pages().indexOf(page));
    }

    private void tick() {
        in.tick();
        state.checkpointPrologue(in);
    }

    private void answer(int index) {
        in.answer(index);
        state.checkpointPrologue(in);
    }

    private void restart() {
        var codec = StoryState.TYPE.codecFactory().create(null);
        var data = codec.encodeStart(NbtOps.INSTANCE, state).getOrThrow();
        state = codec.parse(NbtOps.INSTANCE, data).getOrThrow();
        assertNotNull(state.prologue(), in::where);
        var resumed = state.prologue().resume(this);
        assertNotNull(resumed, in::where);
        assertEquals(in.cursors(), resumed.cursors());
        in = resumed;
    }

    private void choose(int count, int index) {
        for (int n = 0; n < 100 && in.running(); n++) {
            tick();
            if (!in.awaiting()) continue;
            if (!prompt.answers().isEmpty()) break;
            answer(0);
        }
        assertTrue(in.awaiting(), in::where);
        assertEquals(count, prompt.answers().size());
        var expected = prompt;
        restart();
        prompt = null;
        tick();
        assertEquals(expected, prompt);
        answer(index);
        restart();
    }

    private void finish() {
        for (int n = 0; n < 200 && in.running(); n++) {
            tick();
            if (in.awaiting()) answer(0);
        }
        assertFalse(in.running(), in::where);
        assertNull(state.prologue());
    }

    @ParameterizedTest @ValueSource(ints = {0, 1, 2})
    void keepsPhotoSelectionAcrossBothQuestionsAndTheShutterDelay(int selection) {
        start(57, 65);
        choose(2, 0);
        choose(3, selection);
        tick();
        assertEquals(selection + 1, state.var(8));
        assertEquals(0, state.count('i', 63));
        restart();
        finish();
        assertEquals(1, state.count('i', 63));
        assertEquals(selection + 1, state.var(8));
    }

    @ParameterizedTest @ValueSource(ints = {101, 178})
    void keepsAllTenJoinedChoicesWithoutRepeatingTheReward(int map) {
        state.setVar(39, 1);
        start(map, map == 101 ? 7 : 9);
        choose(2, 0);
        assertEquals(1, state.count('a', 100));
        choose(10, 9);
        finish();
        assertEquals(9, state.var(60));
        assertEquals(1, state.count('a', 100));
    }

    @Test void keepsTheNestedWaitAfterTheSpeakerDisappears() {
        state.setSelf(357, 6, "B", true);
        state.setVar(38, 100);
        start(357, 6);
        choose(2, 0);
        for (int n = 0; n < 100 && !state.sw(921); n++) {
            tick();
            if (in.awaiting()) answer(0);
        }
        assertEquals(2, in.cursors().size());
        assertEquals(100, state.var(38));
        restart();
        finish();
        assertEquals(99, state.var(38));
    }

    @Test void interruptionDiscardsTheDialogueAndLeavesSpecialMenusAlone() {
        start(295, 10);
        tick();
        assertTrue(in.awaiting());
        restart();
        tick();
        assertEquals(427, state.var(871));
        state.checkpointPrologue(null);
        assertNull(state.prologue());
        assertFalse(PrologueCheckpoint.supports(101, 5, 1));
        assertFalse(PrologueCheckpoint.supports(101, 9, 2));
        assertFalse(PrologueCheckpoint.supports(146, 5, 3));
        assertFalse(PrologueCheckpoint.supports(31, 4, 0));
    }

    private int routes;
    private String theme;

    public BooleanSupplier route(int target, RObject route, int map, int event) {
        routes++;
        return () -> false; // a restart during the route, before the following commands
    }

    public void audio(String kind, RObject file, int fade) {
        if (kind.equals("bgm")) theme = file.s("name");
    }

    private void waitForRoute(int number) {
        for (int n = 0; n < 200 && routes < number && in.running(); n++) {
            tick();
            if (in.awaiting()) answer(0);
        }
        assertEquals(number, routes);
        restart();
    }

    @Test void payingTheMasterKeyBeforeTheGuardMovesDoesNotConsumeAnotherKey() {
        state.setVar(886, 4);
        state.add('i', 47, 2);
        start(359, 2);
        choose(2, 0);
        tick();
        assertEquals(1, state.count('i', 47));
        restart();
        waitForRoute(1);
        waitForRoute(2);
        finish();
        assertEquals(1, state.count('i', 47));
        assertTrue(state.sw(908));
        assertTrue(state.sw(906));
    }

    @Test void takingTheSwordHidesThePageButStillLetsTheOtherNpcRespond() {
        state.setSw(599, true);
        start(27, 21);
        waitForRoute(1);
        assertEquals(1, state.count('w', 457));
        choose(2, 1);
        waitForRoute(2);
        finish();
        assertEquals(1, state.count('w', 457));
        assertTrue(state.self(27, 21, "A"));
    }

    @ParameterizedTest @ValueSource(ints = {0, 1, 2})
    void flaskAndFarewellBranchesResumeIndependently(int index) {
        state.setVar(38, 80);
        state.add('g', 0, 10000);
        start(116, 7);
        choose(4, index);
        if (index == 2) waitForRoute(1);
        else {
            tick();
            assertEquals(5000, gold());
            assertNull(state.prologue()); // successful purchase completes in the same tick
        }
        finish();
        assertEquals(index == 2 ? 10000 : 5000, gold());
        assertEquals(1, state.count('i', index == 2 ? 15 : index + 1));
        assertEquals(index == 2, state.self(116, 7, "A"));
    }

    @ParameterizedTest @ValueSource(ints = {2, 347, 353})
    void catRestoresTheThemeAndUnlocksTheMenu(int map) {
        state.setSw(107, true);
        start(map, map == 2 ? 47 : map == 347 ? 102 : 106);
        tick();
        assertTrue(state.sw(7));
        assertTrue(in.awaiting());
        var original = theme;
        assertNotNull(original);
        theme = null;
        restart();
        assertEquals(original, theme);
        finish();
        assertFalse(state.sw(7));
    }

    @ParameterizedTest @ValueSource(ints = {0, 1})
    void acceptingThePumpkinGiftInsteadOfFightingKeepsBothAnswers(int response) {
        state.setSelf(33, 42, "A", true);
        start(33, 42);
        choose(3, response);
        choose(1, 0);
        finish();
        assertEquals(1, state.count('i', 1));
        assertEquals(1, state.var(1));
        assertEquals(1, state.var(59));
        assertTrue(state.self(33, 42, "B"));
        assertFalse(state.sw(222));
    }

    @Test void askingTheStrangersNameAdvancesTheQuestWithoutTheBattle() {
        state.setSelf(333, 53, "A", true);
        start(333, 53);
        choose(2, 0);
        finish();
        assertTrue(state.self(333, 53, "B"));
        assertEquals(1, state.var(886));
        assertFalse(state.sw(906));
    }

    @ParameterizedTest @ValueSource(ints = {51, 57, 312})
    void decliningAnOptionalFightLeavesTheSpeakerPresent(int map) {
        int event = map == 51 ? 11 : map == 57 ? 24 : 14;
        start(map, event);
        choose(2, -1);
        finish();
        assertFalse(state.self(map, event, "A"));
        assertFalse(state.self(map, event, "B"));
        assertFalse(state.pendingEncounter());
    }
}
