package dev.bs2mc.story;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/** Drive the original pages, replacing only the combat result and the transfer target. */
class PatrolGroupTest implements Interpreter.Host {
    private final PatrolGroup group = new PatrolGroup();
    private final StoryState story = new StoryState();
    private final Map<Integer, Integer> results = new HashMap<>();
    private final List<Integer> drops = new ArrayList<>();
    private final List<Integer> transfers = new ArrayList<>();
    private Interpreter front;

    @BeforeEach void originalData() {
        assumeTrue(Files.isDirectory(Path.of(System.getProperty("bs2mc.gameDir", ""), "Data")));
    }

    public StoryState state() { return story; }
    public void message(String face, int index, int pos, String text, List<String> choices, int cancel) {}
    public void transfer(int map, int x, int y, int dir) { transfers.add(map); }
    public Interpreter.Battle battle(int troop, boolean escape, boolean lose, boolean boss, int map, int id) {
        assertTrue(escape && lose && !boss);
        story.setBattle(front.checkpoint(map, 0, troop));
        return () -> results.getOrDefault(id, -1);
    }
    public void battleOver(int result, int map, int event) {
        drops.addAll(group.contains(map, event) ? PatrolGroup.finish(story, map, event, result)
                : story.finishBattle(result));
    }

    public int gameData(int type, int a, int b, int on, int event) {
        return type == 5 && b == 2 ? (a == -1 ? 8 : 2) : 0;
    }

    @Test void firstStrikeUsesFacingBeforeLockOnlyForUnnoticedRearHit() {
        var page = story.page(5, StoryData.event(5, 119));
        story.setSw(72, true);
        for (int facing : new int[]{0, 2, 8}) {
            front = new Interpreter(this, 5, 119, page.list());
            front.tickOpening(facing);
            assertEquals(facing == 8, story.sw(6));
            story.finishBattle(1);
        }
    }

    private void begin(int id) { begin(51, id); }

    private void begin(int map, int id) {
        var page = story.page(map, StoryData.event(map, id));
        assertTrue(PatrolGroup.accepts(map, id, page));
        if (front != null) group.demote(story, front);
        front = new Interpreter(this, map, id, page.list());
        front.tick();
        assertTrue(PatrolGroup.valid(story, story.battle()));
    }

    private void finish(int id, int result) {
        if (result == 0) story.updateBattle(story.battleFor(51, id).defeated(0, id == 16 ? 7 : 1));
        results.put(id, result);
        group.tick();
        front.tick();
        if (!front.running()) front = group.promote(story);
    }

    @Test void originalBackstabsNeverNeedAReplyAndApplyOnce() {
        for (int id : List.of(1, 3, 4, 20)) {
            var notes = new ArrayList<String>();
            var commands = new ArrayList<Integer>();
            var state = new StoryState();
            state.setSw(6, true);
            var host = new Interpreter.Host() {
                public StoryState state() { return state; }
                public void backstab(String text) { notes.add(text); }
                public void message(String face, int index, int pos, String text, List<String> choices, int cancel) {
                    fail("unexpected dialogue: " + text);
                }
                public void transfer(int map, int x, int y, int dir) { fail(); }
            };
            var page = StoryData.troop(id).pages().get(id == 4 ? 1 : 0);
            var action = new Interpreter(host, 0, 0, page.list()).troop((code, cmd) -> commands.add(code));
            for (int i = 0; i < 30 && action.running(); i++) action.tick();
            assertFalse(action.running());
            assertEquals(List.of("Удар в спину!"), notes);
            assertEquals(List.of(337, 331), commands);
            assertFalse(state.sw(6));
        }
    }

    @Test void rearConeUsesTheSpriteFacingAndExcludesTheFlanks() {
        assertTrue(MapEvents.behind(2, 0, -2));
        assertTrue(MapEvents.behind(4, 2, 0));
        assertTrue(MapEvents.behind(6, -2, 0));
        assertTrue(MapEvents.behind(8, 0, 2));
        assertFalse(MapEvents.behind(6, 2, 0));
        assertFalse(MapEvents.behind(6, -1, 1));
        assertFalse(MapEvents.behind(6, 0, 2));
        assertFalse(MapEvents.behind(0, -2, 0));
    }

    @Test void contactPatrolStaysAtItsCellAsPrimaryAndAdditionalBattle() {
        var e = StoryData.event(51, 15);
        var page = story.page(51, e);
        var players = List.of(new int[] {e.x(), e.y() + 2});
        try {
            begin(14);
            begin(15);
            for (int pass = 0; pass < 2; pass++) {
                EventMotion.forget(51);
                var motion = EventMotion.of(51, e, page);
                for (int i = 0; i < 120; i++) EventMotion.tick(51, story, players);
                assertEquals(e.x(), motion.cellX());
                assertEquals(e.y(), motion.cellY());
                assertEquals(page.direction(), motion.dir);
                assertEquals(0, motion.ownIp);
                assertEquals(0, motion.stopTicks);
                if (pass == 0) begin(16);
            }
            finish(15, 1);
            assertNull(story.battleFor(51, 15));
            // Keep the original route active to isolate the battle gate from the B page.
            var motion = EventMotion.of(51, e, page);
            for (int i = 0; i < 120 && motion.cellX() == e.x(); i++) EventMotion.tick(51, story, players);
            assertNotEquals(e.x(), motion.cellX());
        } finally {
            EventMotion.forget(51);
        }
    }

    @Test void firstPatrolWinsThenSecondEscapesWithoutRepeatedDrops() {
        begin(14);
        begin(16);
        finish(14, 0);
        assertEquals(16, front.eventId);
        assertTrue(story.self(51, 14, "D"));
        assertFalse(story.self(51, 16, "D"));
        assertEquals(List.of(), PatrolGroup.finish(story, 51, 14, 0));
        finish(16, 1);
        assertTrue(story.self(51, 16, "B"));
        assertEquals(List.of(1), drops);
        assertFalse(story.pendingEncounter());
    }

    @Test void foregroundVictoryPromotesLiveInterpreterWithOwnCheckpoint() {
        begin(14);
        var first = front;
        var checkpoint = story.battle();
        begin(16);
        finish(16, 0);
        assertSame(first, front);
        assertSame(checkpoint, story.battle());
        finish(14, 0);
        assertEquals(List.of(7, 1), drops);
        assertTrue(story.self(51, 14, "D") && story.self(51, 16, "D"));
        assertFalse(story.pendingEncounter());
    }

    @Test void oneDefeatOwnsTheSharedDeathEvent() {
        begin(16);
        begin(14);
        group.abandon(story);
        finish(14, 2);
        for (int tick = 0; tick < 1600 && front.running(); tick++) {
            if (front.awaiting()) front.answer(0);
            front.tick();
        }
        assertFalse(front.running());
        assertEquals(List.of(101), transfers);
        assertEquals(1, story.var(39));
        assertTrue(story.sw(28));
        assertTrue(story.additionalBattles().isEmpty());
        assertTrue(drops.isEmpty());
    }

    @Test void bothDoorPatrolsTakeTheirOwnEscapeBranch() {
        begin(14);
        begin(15);
        finish(14, 1);
        finish(15, 1);
        for (int id : List.of(14, 15)) {
            assertTrue(story.self(51, id, "B"));
            assertFalse(story.self(51, id, "D"));
            assertNull(story.battleFor(51, id));
        }
        assertFalse(story.pendingEncounter());
        assertTrue(drops.isEmpty());
        assertEquals(0, story.var(39));
    }

    @Test void simultaneousLutwidgeAlertsReachBothBattlesWithoutAnotherSighting() {
        var first = story.page(5, StoryData.event(5, 116));
        front = new Interpreter(this, 5, 116, first.list());
        PatrolGroup.openAlert(front, first);
        assertTrue(PatrolGroup.valid(story, story.battle()));
        begin(5, 123);
        assertEquals(19, story.battleFor(5, 116).troop());
        assertEquals(16, story.battleFor(5, 123).troop());
        results.put(116, 1);
        results.put(123, 1);
        group.tick();
        front.tick();
        assertTrue(story.self(5, 116, "B") && story.self(5, 123, "B"));
        assertFalse(story.pendingEncounter());

        var exclusive = story.page(5, StoryData.event(5, 127));
        front = new Interpreter(this, 5, 127, exclusive.list());
        PatrolGroup.openAlert(front, exclusive);
        assertFalse(story.pendingEncounter());
        assertFalse(front.fighting());
    }

    @Test void lutwidgePatrolsSurviveSaveAndResolveIndependently() {
        begin(5, 35);
        begin(5, 37);
        assertTrue(group.contains(5, 35));
        assertFalse(group.contains(51, 35));
        var codec = StoryState.TYPE.codecFactory().create(null);
        var ops = net.minecraft.nbt.NbtOps.INSTANCE;
        var loaded = codec.parse(ops, codec.encodeStart(ops, story).getOrThrow()).getOrThrow();
        for (int id : List.of(35, 37)) {
            var cp = loaded.battleFor(5, id);
            assertTrue(PatrolGroup.valid(loaded, cp));
            assertNotNull(Interpreter.resumeBattle(this, cp, cp.root()));
        }
        story.updateBattle(story.battleFor(5, 35).defeated(0, 14));
        results.put(35, 0);
        group.tick();
        assertTrue(story.self(5, 35, "D"));
        assertEquals(List.of(14), drops);
        assertNull(story.battleFor(5, 35));
        results.put(37, 1);
        front.tick();
        assertTrue(story.self(5, 37, "B"));
        assertFalse(story.self(5, 37, "D"));
        assertFalse(story.pendingEncounter());
    }

    @Test void rolledPatrolAndItsNeighbourCanEscapeInEitherOrder() {
        for (int[] pair : new int[][] {{9, 17, 22}, {9, 22, 17}, {69, 41, 35}, {69, 35, 41}}) {
            int map = pair[0], older = pair[1], newer = pair[2];
            begin(map, older);
            begin(map, newer);
            story.setVar(4, 3);
            results.put(older, 1);
            results.put(newer, 1);
            group.tick();
            front.tick();
            assertTrue(group.empty());
            assertFalse(front.running());
            assertNull(story.battle());
            assertTrue(story.additionalBattles().isEmpty());
            assertTrue(drops.isEmpty());
            for (int id : List.of(older, newer)) {
                assertTrue(story.self(map, id, "B"));
                assertFalse(story.self(map, id, "D"));
                story.setSelf(map, id, "B", false);
            }
            front = null;
            results.clear();
        }
    }

    @Test void savedBranchOwnsTheResultEvenWhenAnotherPatrolRollsThree() {
        for (int[] patrol : new int[][] {{9, 17, 243, 244, 245}, {69, 41, 146, 148, 147}}) {
            int map = patrol[0], id = patrol[1];
            var list = StoryData.event(map, id).pages().getFirst().list();
            for (int roll = 0; roll < 3; roll++) for (int outcome = 0; outcome <= 2; outcome++) {
                int troop = patrol[2 + roll];
                var cursor = new BattleCheckpoint.Cursor(3 + 14 * roll, BattleCheckpoint.Cursor.layout(list),
                        Map.of(0, 1), Map.of());
                var checkpoint = new BattleCheckpoint(map, map, id, 0, troop, List.of(cursor),
                        -1, 0, List.of(), List.of(), List.of());
                var ops = net.minecraft.nbt.NbtOps.INSTANCE;
                var encoded = BattleCheckpoint.CODEC.encodeStart(ops, checkpoint).getOrThrow();
                var saved = BattleCheckpoint.CODEC.parse(ops, encoded).getOrThrow();
                story.setBattle(saved);
                story.setVar(4, 3);
                story.setSw(69, true);
                assertTrue(PatrolGroup.valid(story, saved));
                assertTrue(saved.endsInDeathEvent());
                front = Interpreter.resumeBattle(this, saved, saved.root());
                assertNotNull(front);
                if (outcome == 2) {
                    assertTrue(front.resumeDefeat());
                    front.tick();
                    story.checkpointOutcome(front);
                    assertFalse(story.sw(69)); // CE11
                    assertNotNull(story.afterBattle());
                    assertNotNull(Interpreter.resumeOutcome(this, story.afterBattle(), list));
                } else {
                    results.remove(id);
                    front.tick();
                    assertEquals(troop, story.battle().troop());
                    results.put(id, outcome);
                    front.tick();
                    assertFalse(front.running());
                }
                assertNull(story.battle());
                assertEquals(outcome == 0, story.self(map, id, "D"));
                assertEquals(outcome == 1, story.self(map, id, "B"));
                story.setSelf(map, id, "D", false);
                story.setSelf(map, id, "B", false);
            }
        }
    }

    @Test void onlyVerifiedOrdinaryPatrolsCanBeStruck() {
        for (int[] pos : List.of(new int[] {2, 68}, new int[] {2, 82}, new int[] {5, 35}, new int[] {53, 15},
                new int[] {9, 17}, new int[] {69, 41})) {
            int m = pos[0], e = pos[1];
            var event = StoryData.event(m, e);
            assertTrue(PatrolGroup.strikeable(m, e, story.page(m, event)), m + "/" + e);
            story.setSelf(m, e, "D", true);
            assertFalse(PatrolGroup.strikeable(m, e, story.page(m, event)));
        }
        var pair = story.page(5, StoryData.event(5, 119));
        assertTrue(PatrolGroup.accepts(5, 119, pair));
        assertTrue(PatrolGroup.strikeable(5, 119, pair));
        for (int[] pos : List.of(new int[] {2, 20}, new int[] {51, 95}, new int[] {52, 23},
                new int[] {5, 86}, new int[] {53, 36})) {
            int m = pos[0], e = pos[1];
            for (var page : StoryData.event(m, e).pages())
                assertFalse(PatrolGroup.strikeable(m, e, page), m + "/" + e);
        }
        assertFalse(PatrolGroup.accepts(5, 86, StoryData.event(5, 86).pages().getFirst()));
        assertFalse(PatrolGroup.accepts(53, 36, StoryData.event(53, 36).pages().getFirst()));
    }

    @Test void sentryHoldsItsPostAndStillAcceptsAStrikeWithoutJoiningAnotherFight() {
        var guard = StoryData.event(5, 127);
        var page = story.page(5, guard);
        assertTrue(PatrolGroup.strikeable(5, 127, page));
        assertFalse(PatrolGroup.accepts(5, 127, page));
        try {
            for (int pass = 0; pass < 2; pass++) {
                EventMotion.forget(5);
                var motion = EventMotion.of(5, guard, page);
                EventMotion.wander(5, 127, 2, 5);
                var players = List.of(new int[] {61, 69});
                for (int i = 0; i < 1200; i++) EventMotion.tick(5, story, players);
                assertEquals(61, motion.cellX());
                assertEquals(64, motion.cellY());
                assertEquals(0, motion.wanderFreq);
            }
            var walker = StoryData.event(5, 8);
            var moving = EventMotion.of(5, walker, story.page(5, walker));
            EventMotion.wander(5, 8, 2, 5);
            assertEquals(5, moving.wanderFreq);
            story.setSelf(5, 127, "D", true);
            assertFalse(PatrolGroup.strikeable(5, 127, story.page(5, guard)));
        } finally {
            EventMotion.forget(5);
        }
    }

    @Test void rabbitHoleStillHasFourPatrols() {
        var ids = StoryData.events(51).stream()
                .filter(e -> PatrolGroup.accepts(51, e.id(), story.page(51, e)))
                .map(StoryData.Event::id).sorted().toList();
        assertEquals(List.of(13, 14, 15, 16), ids);
    }

    @Test void missingSecondInterpreterBlocksGroupEscape() {
        begin(16);
        begin(14);
        group.clear();
        assertFalse(group.canEscape(story));
        assertFalse(PatrolGroup.accepts(52, 23, story.page(52, StoryData.event(52, 23))));
    }
}
