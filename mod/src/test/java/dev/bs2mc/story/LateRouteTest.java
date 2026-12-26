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
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** Interruptions between a one-time grant, its page change and the next map. */
class LateRouteTest implements Interpreter.Host {
    private StoryState state = new StoryState();
    private Interpreter event;
    private int map, source;
    private boolean choice;
    private int troop, outcome;
    private boolean victory;
    private final List<Integer> visits = new ArrayList<>();

    public StoryState state() { return state; }
    public int currentMap() { return map; }
    public void transfer(int id, int x, int y, int dir) {
        map = id;
        visits.add(id);
    }
    public void message(String face, int index, int position, String text, List<String> options, int cancel) {
        choice = !options.isEmpty();
        victory = troop != 0 && position == 1 && event.cursors().size() == 2;
    }
    public Interpreter.Battle battle(int id, boolean escape, boolean lose, boolean boss, int map, int actor) {
        assertEquals(0, troop, "encounter replayed");
        troop = id;
        state.setBattle(event.checkpoint(map, source, troop));
        assertNull(state.prologue(), "the active battle takes over the conversation");
        return () -> outcome;
    }
    public void battleOver(int result) { state.finishBattle(result); }
    public BooleanSupplier route(int target, RObject route, int map, int id) {
        if (target < 0) return null;
        var actor = StoryData.event(map, target == 0 ? id : target);
        return EventMotion.start(map, actor, state.page(map, actor), route);
    }
    public void placeEvent(int id, int x, int y, int dir, int map) {
        var actor = StoryData.event(map, id);
        EventMotion.place(map, actor, state.page(map, actor), x, y, dir);
    }

    @BeforeEach void setUp() {
        Assumptions.assumeTrue(Files.isDirectory(Path.of(System.getProperty("bs2mc.gameDir", ""), "Data")));
        state.setVar(38, 100);
    }
    @AfterEach void clear() { EventMotion.reset(); }

    private void start(int map, int id, int page) {
        this.map = map;
        source = page;
        var original = StoryData.event(map, id);
        var active = state.page(map, original);
        assertEquals(page, original.pages().indexOf(active));
        event = new Interpreter(this, map, id, active.list());
        state.beginPrologue(event, page);
    }

    private void playUntil(BooleanSupplier ready, int... answers) {
        int answered = 0;
        for (int tick = 0; tick < 1600 && event.running(); tick++) {
            EventMotion.tick(map, state, List.of());
            event.tick();
            if (event.awaiting()) event.answer(choice && answered < answers.length ? answers[answered++] : 0);
            state.checkpointOutcome(event);
            state.checkpointPrologue(event);
            if (ready.getAsBoolean()) return;
        }
        fail(event::where);
    }

    private void finish(int... answers) {
        playUntil(() -> !event.running(), answers);
        assertNull(state.prologue());
        assertFalse(state.pendingEncounter());
    }

    private void reload() {
        var codec = StoryState.TYPE.codecFactory().create(null);
        var data = codec.encodeStart(NbtOps.INSTANCE, state).getOrThrow();
        state = codec.parse(NbtOps.INSTANCE, data).getOrThrow();
        EventMotion.reset();
        if (!event.running()) return;
        if (troop != 0) {
            var saved = state.afterBattle();
            assertNotNull(saved, event::where);
            assertNull(state.prologue());
            event = Interpreter.resumeOutcome(this, saved, saved.root());
            assertNotNull(event);
            return;
        }
        var scene = state.prologue();
        assertNotNull(scene, event::where);
        event = scene.resume(this);
        assertNotNull(event);
    }

    private void conductor(int x, int y, int dir) {
        var actor = StoryData.event(45, 11);
        var page = state.page(45, actor);
        var motion = EventMotion.of(45, actor, page);
        assertTrue(MapEvents.blocksPassage(45, page, motion.through, page.characterName(), page.characterIndex()));
        assertEquals(List.of(x, y, dir), List.of(motion.cellX(), motion.cellY(), motion.dir));
    }

    @Test void showingTheTicketClearsTheLaneEvenAfterEveryoneLeaves() {
        start(45, 11, 0);
        finish();
        assertFalse(state.sw(428));
        conductor(16, 11, 2);
        state.add('i', 73, 1);
        start(45, 11, 0);
        finish();
        assertTrue(state.sw(428));
        conductor(17, 12, 4);
        reload();
        conductor(17, 12, 4);
        assertEquals(1, state.count('i', 73));
        start(45, 7, 0);
        finish();
        assertFalse(state.sw(428));
        conductor(16, 11, 2);
    }

    @Test void boardingStillClearsThePlatformAndMarksTheJourneyAfterTheTransfer() {
        state.setSw(428, true);
        state.add('i', 73, 1);
        start(45, 13, 0);
        playUntil(() -> map == 163);
        assertTrue(state.sw(428));
        assertFalse(state.sw(429));
        reload();
        finish();
        assertFalse(state.sw(428));
        assertTrue(state.sw(429));
        assertEquals(1, state.count('i', 73));
        start(163, 5, 0);
        finish();
        assertEquals(List.of(163, 164), visits);
    }

    @Test void defeatingTheConductorDoesNotTurnIntoATicketCheck() {
        start(45, 11, 0);
        playUntil(() -> victory, 1);
        assertEquals(291, troop);
        assertFalse(state.sw(427));
        reload();
        finish();
        assertTrue(state.sw(427));
        assertFalse(state.sw(428));
        assertEquals(95, state.var(38));
        var conductor = StoryData.event(45, 11);
        assertSame(conductor.pages().get(2), state.page(45, conductor));
    }

    @ParameterizedTest
    @CsvSource({"1,215", "2,220"})
    void basementVictoryStillChangesThePumpkinKnightAfterTheTransfer(int page, int condition) {
        state.setSw(condition, true);
        state.setSw(145, true);
        start(81, 8, page);
        playUntil(() -> map == 19);
        assertEquals(198, troop);
        reload();
        playUntil(() -> victory);
        assertFalse(state.sw(76));
        reload();
        finish();
        assertEquals(List.of(19), visits);
        assertTrue(state.sw(223) && state.sw(222) && state.sw(76) && state.sw(713));
        assertFalse(state.sw(145));
        assertEquals(0, state.var(11));
    }

    @ParameterizedTest
    @CsvSource({"7,101", "8,111"})
    void crossingTheNamelessForestBoundaryCompletesTheNameChange(int intoForest, int back) {
        state.setName(1, "Alice");
        start(45, intoForest, 0);
        playUntil(() -> map == 161);
        assertFalse(state.sw(426));
        reload();
        finish();
        assertTrue(state.sw(426));
        assertEquals("Alice", state.name(70));
        for (int id = 1; id <= 10; id++) assertEquals("", state.name(id));
        start(161, back, 0);
        playUntil(() -> map == 45);
        assertTrue(state.sw(426));
        reload();
        finish();
        assertFalse(state.sw(426));
        for (int id = 1; id <= 10; id++) assertEquals("Alice", state.name(id));
        assertEquals(List.of(161, 45), visits);
    }

    @Test void cryptLeverStillGrantsThePointAfterItsOwnPageDisappears() {
        start(61, 6, 0);
        finish(1);
        assertFalse(state.sw(41));
        start(61, 6, 0);
        playUntil(() -> state.sw(41));
        assertEquals(0, state.var(11));
        var lever = StoryData.event(61, 6);
        assertSame(lever.pages().get(1), state.page(61, lever));
        reload();
        finish();
        assertEquals(1, state.var(11));
    }

    @ParameterizedTest
    @CsvSource({"40", "42"})
    void billGivesOnePassAndTheGuardsTakeItOnce(int gate) {
        state.setSw(189, true);
        start(62, 84, 0);
        finish();
        start(62, 84, 1);
        playUntil(() -> state.count('i', 74) == 1);
        assertFalse(state.self(62, 84, "A"));
        reload();
        finish();
        assertTrue(state.self(62, 84, "A"));
        assertEquals(1, state.count('i', 74));
        start(35, gate, 0);
        playUntil(() -> state.count('i', 74) == 0, 0, 1);
        assertFalse(state.sw(237));
        reload();
        finish();
        assertEquals(0, state.count('i', 74));
        assertTrue(state.sw(237) && state.sw(238));
        assertEquals(1, state.var(11));
    }

    @Test void decliningTheGateLeavesThePassAndThePointAvailable() {
        state.add('i', 74, 1);
        start(35, 40, 0);
        playUntil(() -> map == 33, 3);
        reload();
        finish();
        assertFalse(state.sw(7) || state.sw(237) || state.sw(238) || state.sw(240));
        assertEquals(1, state.count('i', 74));
        assertEquals(0, state.var(11));
    }

    @Test void theDuchessFinishesTheConversationWithoutGivingASecondTicket() {
        state.setSw(221, true);
        start(80, 14, 3);
        playUntil(() -> state.count('i', 73) == 1);
        assertFalse(state.self(80, 14, "A"));
        assertEquals(0, state.var(11));
        reload();
        finish();
        assertTrue(state.self(80, 14, "A"));
        assertEquals(1, state.count('i', 73));
        assertEquals(1, state.var(11));
    }

    @Test void returningTheGryphonHomeSurvivesSpendingTheSoupAndChangingMaps() {
        state.setVar(88, 7);
        state.setVar(75, 3);
        state.add('i', 78, 1);
        start(137, 13, 0);
        playUntil(() -> state.count('i', 78) == 0, 0);
        reload();
        playUntil(() -> map == 26, 1);
        assertFalse(state.sw(624) || state.sw(423));
        reload();
        finish();
        assertTrue(state.sw(624) && state.sw(423));
        assertFalse(state.sw(411) || state.sw(445));
        assertEquals(0, troop);
        assertEquals(0, state.count('i', 78));
        assertEquals(List.of(26), visits);
    }

    @ParameterizedTest
    @CsvSource({"0", "3"})
    void theHostileGryphonStillFinishesTheBattleOnce(int page) {
        state.setVar(88, 7);
        state.setVar(75, 3);
        state.add('i', 78, 1);
        if (page == 3) state.setSw(445, true);
        start(137, 13, page);
        playUntil(() -> troop == 215 && state.battle() == null, 1);
        assertFalse(state.sw(411));
        reload();
        finish();
        assertTrue(state.sw(411));
        assertFalse(state.sw(7) || state.sw(624));
        assertEquals(70, state.var(38));
        assertEquals(1, state.count('i', 78));
        assertTrue(visits.isEmpty());
    }

    @ParameterizedTest
    @CsvSource({
            "40,12,195,211,0,0",
            "83,32,178,76,77,202", "93,19,179,78,79,203", "105,17,180,83,82,204",
            "108,15,182,89,88,206", "158,10,187,100,101,208", "170,15,214,438,439,222",
            "137,6,186,243,244,210", "137,11,186,243,244,210", "137,12,186,243,244,210",
            "73,16,192,201,202,209", "65,62,222,471,0,0", "35,40,202,237,0,0", "35,42,202,237,0,0",
            "127,21,216,453,500,220", "127,23,216,453,500,220", "127,24,216,453,500,220",
            "127,25,216,453,500,220", "127,26,216,453,500,220", "127,27,216,453,500,220"
    })
    void tenthPointAndSummonRewardSurviveTheVictoryCard(int map, int id, int expectedTroop,
                                                      int cleared, int summon, int item) {
        state.setVar(11, 9);
        if (summon != 0) state.setSw(summon, true);
        if (map == 73) state.setVar(59, 2);
        if (map == 127) {
            state.setSw(452, true);
            state.setSw(470, true);
        }
        start(map, id, 0);
        playUntil(() -> victory);
        assertEquals(expectedTroop, troop);
        assertEquals(9, state.var(11));
        reload();
        finish();
        assertEquals(10, state.var(11));
        assertTrue(state.sw(cleared));
        assertFalse(state.sw(7));
        if (item != 0) assertEquals(1, state.count('i', item));
        if (map == 73) assertEquals(3, state.var(59));
        if (map == 127) assertEquals(1, state.var(97));
    }

    @ParameterizedTest
    @CsvSource({"0,20,220", "0,100,220", "1,100,220", "3,0,221"})
    void jabberwockSplitsThePointAndTheRewardAcrossTheVictoryCard(int page, int sen, int expectedTroop) {
        state.setVar(11, 9);
        state.setVar(38, sen);
        state.setSw(464, true);
        if (page == 1) state.setSw(465, true);
        start(180, 10, page);
        playUntil(() -> victory, page == 3 ? 0 : 1);
        assertEquals(expectedTroop, troop);
        assertEquals(page == 3 ? 9 : 10, state.var(11));
        assertFalse(state.sw(463));
        assertEquals(0, state.count('i', 293));
        reload();
        finish();
        assertEquals(10, state.var(11));
        assertTrue(state.sw(463));
        assertFalse(state.sw(464));
        assertEquals(1, state.count('i', 293));
    }

    @ParameterizedTest
    @CsvSource({"35,40", "35,42", "65,62"})
    void alternateApproachStillRunsItsOwnVictoryBranch(int map, int id) {
        state.setVar(38, 0);
        state.setVar(9, 1);
        state.add('i', 74, 1);
        start(map, id, 1);
        playUntil(() -> victory);
        reload();
        finish();
        assertEquals(1, state.var(11));
        assertEquals(1, state.count('i', 74));
        if (map == 65) {
            assertTrue(state.sw(471) && state.sw(473));
            assertEquals(2, state.var(9));
        } else {
            assertTrue(state.sw(237) && state.sw(240));
            assertFalse(state.sw(238));
        }
    }

    @ParameterizedTest
    @CsvSource({"40,12,211", "83,32,76", "93,19,78", "105,17,83", "108,15,89", "158,10,100", "170,15,438",
            "137,6,243", "73,16,201", "65,62,471", "35,40,237", "127,21,453", "180,10,463"})
    void losingStillReturnsToTheLibraryWithoutProgress(int map, int id, int cleared) {
        outcome = 2;
        if (map == 127) state.setSw(452, true);
        if (map == 180) state.setVar(38, 20);
        start(map, id, 0);
        playUntil(() -> currentMap() == 101);
        reload();
        finish();
        assertEquals(List.of(101), visits);
        assertEquals(1, state.var(39));
        assertEquals(0, state.var(11));
        assertFalse(state.sw(cleared));
        if (map == 180) assertTrue(state.sw(465));
    }
}
