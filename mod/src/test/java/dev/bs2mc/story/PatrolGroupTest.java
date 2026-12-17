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

    private void begin(int id) {
        var page = story.page(51, StoryData.event(51, id));
        assertTrue(PatrolGroup.accepts(51, id, page));
        if (front != null) group.demote(story, front);
        front = new Interpreter(this, 51, id, page.list());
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
        for (int id : List.of(1, 3, 4)) {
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

    @Test void onlyTheFourOriginalPatrolsCanOverlap() {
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
