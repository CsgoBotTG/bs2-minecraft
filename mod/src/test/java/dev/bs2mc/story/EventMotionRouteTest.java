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
import org.junit.jupiter.params.provider.ValueSource;

/** Original events, motion and drops. Walking between triggers, equipment and combat are simulated. */
class EventMotionRouteTest implements Interpreter.Host {
    private record Landing(int map, int x, int y, int dir) {}

    private StoryState state = new StoryState();
    private final List<Landing> arrivals = new ArrayList<>();
    private final List<Integer> battles = new ArrayList<>();
    private final ParallelCommons parallel = new ParallelCommons();
    private Interpreter scene;
    private int map, source, worn, pictures;
    private List<int[]> players = List.of();

    @BeforeEach void requireGame() {
        Assumptions.assumeTrue(Files.isDirectory(Path.of(System.getProperty("bs2mc.gameDir", ""), "Data")));
        state.setVar(38, 100);
    }

    @AfterEach void clear() { EventMotion.reset(); }

    public StoryState state() { return state; }
    public int currentMap() { return map; }
    public void message(String face, int index, int pos, String text, List<String> options, int cancel) {}
    public void screen(String op, int[] args, String name) {
        if (op.equals("pic")) pictures++;
    }
    public void transfer(int dest, int x, int y, int dir) {
        arrivals.add(new Landing(dest, x, y, dir));
        if (dest != map) EventMotion.forget(map);
        map = dest;
    }
    public BooleanSupplier route(int target, RObject route, int on, int event) {
        if (target < 0) return null;
        var actor = StoryData.event(on, target == 0 ? event : target);
        return EventMotion.start(on, actor, state.page(on, actor), route);
    }
    public int gameData(int type, int a, int b, int on, int event) {
        return type == 5 && a == -1 && b == 2 ? 8 : 0;
    }
    public boolean actorCondition(int actor, int test, int value) {
        return actor == 2 && test == 5 && value == worn;
    }
    public Interpreter.Battle battle(int troop, boolean escape, boolean lose, boolean boss, int on, int id) {
        battles.add(troop);
        var fight = scene.checkpoint(on, source, troop);
        var members = StoryData.troop(troop).members();
        for (int i = 0; i < members.size(); i++) {
            var member = members.get(i);
            if (!member.hidden()) fight = fight.defeated(i, member.enemyId());
        }
        state.setBattle(fight);
        return () -> 0;
    }
    public void battleOver(int outcome) {
        StoryBattle.grantDrops(this, state.finishBattle(outcome), false, () -> 0.999);
    }

    private void reload() {
        var codec = StoryState.TYPE.codecFactory().create(null);
        var data = codec.encodeStart(NbtOps.INSTANCE, state).getOrThrow();
        state = codec.parse(NbtOps.INSTANCE, data).getOrThrow();
        EventMotion.reset();
        parallel.clear();
    }

    private void play(int on, int id, int trigger, Landing... expected) {
        assertEquals(on, map);
        var event = StoryData.event(map, id);
        var page = state.page(map, event);
        assertNotNull(page, on + "/e" + id);
        assertEquals(trigger, page.trigger());
        source = event.pages().indexOf(page);
        arrivals.clear();
        scene = new Interpreter(this, map, id, page.list());
        for (int tick = 0; tick < 1800 && scene.running(); tick++) {
            EventMotion.tick(map, state, players);
            parallel.tick(map, false, List.of(StoryData.common(360)), this);
            scene.tick();
            if (scene.awaiting()) scene.answer(0);
            state.checkpointOutcome(scene);
        }
        assertFalse(scene.running(), scene::where);
        assertEquals(List.of(expected), arrivals, on + "/e" + id);
    }

    @Test void edithDropUnlocksOxwardOnlyWhenWornAndTheLibraryCutawayRunsOnce() {
        map = 85;
        assertEquals(0, state.count('a', 141));
        play(85, 9, 1);
        assertTrue(state.sw(85));
        reload();
        assertEquals(1, state.count('a', 141));

        map = 153;
        play(153, 20, 1);
        assertTrue(state.sw(90));
        play(153, 9, 1, new Landing(9, 19, 88, 8));
        play(9, 11, 1);
        assertFalse(state.sw(390));
        assertEquals(1, state.count('a', 141));
        worn = 141;
        state.add('a', worn, -1);
        play(9, 11, 1, new Landing(9, 19, 78, 8));
        assertTrue(state.sw(390));
        play(9, 13, 0, new Landing(155, 40, 36, 8));
        assertNull(state.page(155, StoryData.event(155, 67)));
        play(155, 6, 1, new Landing(154, 15, 40, 0));
        play(154, 5, 0, new Landing(155, 31, 3, 0));
        assertTrue(state.sw(391));
        assertFalse(state.sw(392));
        reload();
        play(155, 66, 3, new Landing(154, 21, 21, 2));
        assertTrue(state.sw(392));
        assertFalse(state.sw(7));
        play(154, 2, 1, new Landing(155, 54, 9, 0));
        assertEquals(0, state.page(155, StoryData.event(155, 66)).trigger());
        play(155, 67, 1, new Landing(149, 14, 31, 8));
        int progress = state.var(11);
        play(149, 9, 1);
        assertTrue(state.sw(91));
        assertEquals(progress + 1, state.var(11));
        assertEquals(List.of(181, 183, 184, 185), battles);
        play(149, 3, 1, new Landing(156, 31, 63, 0));
        assertEquals(0, state.count('a', 141));
    }

    @ParameterizedTest
    @ValueSource(ints = {5, 26, 27, 28, 29})
    void eachWaitingTileReleasesAfterTheAutonomousRouteEvenWithoutRenderedEvents(int id) {
        map = 363;
        play(363, 4, 3);
        assertTrue(state.sw(998));
        assertFalse(state.sw(999));
        reload();
        players = List.of(new int[] {StoryData.event(363, id).x(), 14});
        play(363, id, 1);
        assertTrue(state.sw(999));
        assertArrayEquals(new int[] {9, 10}, EventMotion.cell(363, 3));
        assertEquals(1, state.var(896));
        play(363, 25, 3, new Landing(364, 9, 14, 0));
    }

    @Test void alternatingMapsStopTheParallelPicturesAndReachTheLastRoom() {
        map = 372;
        play(372, 15, 1, new Landing(373, 21, 35, 8));
        assertTrue(state.sw(1049));
        assertEquals(0, state.var(38));
        parallel.tick(map, false, List.of(StoryData.common(360)), this);
        assertTrue(pictures > 0);
        int before = pictures;
        var a = new Landing(372, 21, 13, 8);
        var b = new Landing(373, 21, 13, 8);
        play(373, 2, 0, a, b, a, b, a, b, a, b, new Landing(374, 17, 13, 8));
        assertFalse(state.sw(1049));
        assertEquals(2, state.var(897));
        assertEquals(before, pictures);
    }

    private void gate(int id, boolean closed) {
        var gate = StoryData.event(map, id);
        var page = state.page(map, gate);
        var motion = EventMotion.of(map, gate, page);
        assertEquals(!closed, motion.transparent);
        assertEquals(closed, MapEvents.blocksPassage(map, page, motion.through, page.characterName(), page.characterIndex()));
        assertEquals(closed ? EventMotion.Contact.BUMP : EventMotion.Contact.NONE, EventMotion.contact(map, gate, page));
    }

    @Test void libraryGatesOpenIndependentlyAndCloseOnTheWayBackFromTheDungeon() {
        map = 101;
        play(101, 13, 1, new Landing(152, 6, 7, 2));
        gate(2, true);
        gate(3, true);
        play(152, 2, 1);
        gate(2, false);
        gate(3, true);
        play(152, 3, 1);
        gate(2, false);
        gate(3, false);
        play(152, 37, 1); // V11 is still zero
        state.setVar(11, 1);
        play(152, 37, 1, new Landing(202, 31, 10, 2));
        play(202, 6, 1, new Landing(152, 50, 14, 2));
        gate(2, true);
        gate(3, true);
        play(152, 3, 1);
        gate(2, true);
        gate(3, false);
    }

    @Test void theAutonomousJumpAlsoRunsWithNoSpriteAndStopsOnTheNextPage() {
        var player = List.of(new int[] {32, 10});
        for (int i = 0; i < 20; i++) EventMotion.tick(143, state, player);
        assertFalse(state.sw(32));
        state.setSw(31, true);
        for (int i = 0; i < 60; i++) EventMotion.tick(143, state, player);
        assertTrue(state.sw(32));
        assertArrayEquals(new int[] {32, 9}, EventMotion.cell(143, 10));
    }

    @Test void theVisibleEscortTakesTheDetourAndOnlySignalsAfterLanding() {
        map = 363;
        var escort = StoryData.event(map, 3);
        EventMotion.of(map, escort, state.page(map, escort));
        play(363, 4, 3);
        var player = List.of(new int[] {9, 14});
        boolean detour = false;
        for (int i = 0; i < 120 && !state.sw(999); i++) {
            EventMotion.tick(map, state, player);
            var motion = EventMotion.of(map, escort, state.page(map, escort));
            if (motion.cellX() == 10 && motion.cellY() == 9) detour = true;
            if (motion.moving()) assertFalse(state.sw(999));
        }
        assertTrue(detour);
        assertTrue(state.sw(999));
        assertArrayEquals(new int[] {9, 10}, EventMotion.cell(map, 3));
    }
}
