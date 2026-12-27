package dev.bs2mc.story;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import net.minecraft.nbt.NbtOps;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** Original event commands with the combat result supplied by the host. */
class VictoryRewardCheckpointTest implements Interpreter.Host {
    private StoryState state = new StoryState();
    private Interpreter scene;
    private int room, page, fights, drops, answer;

    @BeforeEach void requireData() {
        org.junit.jupiter.api.Assumptions.assumeTrue(Files.isDirectory(Path.of(System.getProperty("bs2mc.gameDir", ""), "Data")));
    }

    public StoryState state() { return state; }
    public int currentMap() { return room; }
    public void message(String face, int index, int position, String text, List<String> choices, int cancel) {
        answer = room == 43 && (scene.eventId == 11 && page == 0 || fights > 0) && choices.size() > 1 ? 1 : 0;
    }
    public void transfer(int map, int x, int y, int dir) { fail(); }
    public Interpreter.Battle battle(int troop, boolean escape, boolean lose, boolean boss, int map, int id) {
        fights++;
        state.setBattle(scene.checkpoint(map, page, troop).defeated(0, StoryData.troop(troop).members().getFirst().enemyId()));
        return () -> 0;
    }
    public void battleOver(int result) { drops += state.finishBattle(result).size(); }

    private void restart() {
        var codec = StoryState.TYPE.codecFactory().create(null);
        var data = codec.encodeStart(NbtOps.INSTANCE, state).getOrThrow();
        state = codec.parse(NbtOps.INSTANCE, data).getOrThrow();
        var saved = state.afterBattle();
        assertNotNull(saved, scene::where);
        scene = Interpreter.resumeOutcome(this, saved, saved.root());
        assertNotNull(scene);
    }

    @ParameterizedTest @CsvSource({"139,58,351", "16,6,228", "311,5,523"})
    void noItemOrWrongTroopCannotResume(int map, int id, int troop) {
        var root = StoryData.event(map, id).pages().getFirst().list();
        var event = new Interpreter(this, map, id, root);
        int at = 0;
        while (root.get(at).code() != 301) at++;
        assertTrue(event.restoreStack(List.of(new BattleCheckpoint.Cursor(at, BattleCheckpoint.Cursor.layout(root),
                java.util.Map.of(), java.util.Map.of()))));
        assertFalse(StoryState.bossContinuation(event.checkpoint(map, 0, troop)));
    }

    @ParameterizedTest @CsvSource({
            "16,6,490,221", "25,34,493,212", "31,85,495,216", "126,17,497,218",
            "151,39,494,223", "161,116,496,217", "173,15,498,225", "181,11,491,194",
            "184,3,98,199", "357,17,913,230",
            "58,17,59,197", "58,21,59,197", "58,22,59,197", "58,23,59,197",
            "58,24,59,197", "58,25,59,197", "141,9,553,226"
    })
    void grantOnceAcrossTheVictoryMessage(int map, int id, int spent, int item) {
        room = map;
        if (map == 25) state.setSw(492, true);
        if (map == 357) state.setSw(920, true);
        if (map == 58) state.setSw(60, true);
        if (map == 141) state.setSw(163, true);
        var source = StoryData.event(room, id);
        var active = state.page(room, source);
        assertNotNull(active);
        page = source.pages().indexOf(active);
        scene = new Interpreter(this, map, id, active.list());
        boolean onMessage = false, afterGrant = false;
        for (int n = 0; n < 2000 && scene.running(); n++) {
            scene.tick();
            state.checkpointOutcome(scene);
            if (!onMessage && drops == 1 && scene.awaiting() && scene.cursors().size() == 2) {
                assertEquals(0, state.count('i', item));
                if (room != 181) assertNotSame(active, state.page(map, source));
                restart();
                onMessage = true;
                continue;
            }
            if (!afterGrant && room == 181 && scene.awaiting() && state.count('i', item) > 0) {
                assertFalse(state.sw(spent));
                restart();
                afterGrant = true;
                continue;
            }
            if (scene.awaiting()) scene.answer(0);
        }
        assertFalse(scene.running(), scene::where);
        assertFalse(state.pendingEncounter());
        assertTrue(onMessage);
        assertEquals(room == 181, afterGrant);
        assertEquals(1, fights);
        assertEquals(1, drops);
        assertEquals(1, state.count('i', item));
        assertTrue(state.sw(spent));
        assertFalse(state.sw(7));
        if (room == 58 || room == 141) assertEquals(1, state.var(11));
    }

    @ParameterizedTest @CsvSource({
            "2,49,1,181", "11,32,0,551", "13,15,0,551", "114,9,0,551", "147,30,0,95",
            "43,10,0,459", "43,10,1,459", "43,11,2,459", "328,24,0,887",
            "329,112,0,895", "329,112,1,895", "344,9,0,905", "350,6,0,922",
            "351,9,0,944", "351,9,1,943"
    })
    void resumeVictoryBeforeCleanup(int map, int id, int source, int completed) {
        room = map;
        page = source;
        state.setVar(38, room == 43 && page == 2 ? 0 : 100);
        if (room == 43 && page == 1) state.setVar(38, 30);
        if (room == 2) state.setSw(178, true);
        if (room == 11 || room == 13) state.setSw(39, true);
        if (room == 329) {
            state.setSw(889, page == 1);
            state.add('i', 191, 1);
        }
        if (room == 344) state.setVar(886, 2);
        if (room == 351) state.setVar(889 + page, 3);
        var e = StoryData.event(room, id);
        var active = state.page(room, e);
        assertSame(e.pages().get(source), active);
        scene = new Interpreter(this, map, id, active.list());
        boolean resumed = false, paid = false;
        for (int n = 0; n < 3000 && scene.running(); n++) {
            scene.tick();
            state.checkpointOutcome(scene);
            if (!resumed && drops == 1 && scene.awaiting() && scene.cursors().size() == 2) {
                restart();
                resumed = true;
                continue;
            }
            if (!paid && room == 329 && state.count('i', 191) == 0) {
                assertFalse(state.sw(895));
                restart();
                paid = true;
                continue;
            }
            if (scene.awaiting()) scene.answer(answer);
        }
        assertFalse(scene.running(), scene::where);
        assertTrue(resumed);
        assertEquals(room == 329, paid);
        assertTrue(state.sw(completed), "switch " + completed);
        assertFalse(state.pendingEncounter());
        assertEquals(1, fights);
        assertEquals(1, drops);
        if (room == 43) {
            // Page 1 has two separate increments in the source (commands 26 and 50).
            assertEquals(page == 1 ? 2 : 1, state.var(11));
            assertEquals(1, state.count('i', 292));
        }
        if (room == 344) assertEquals(1, state.count('i', 6));
        if (room == 351) assertEquals(4, state.var(889 + page));
        if (room >= 328) assertFalse(state.sw(7));
    }

    @ParameterizedTest @CsvSource({"0", "1"})
    void noBattleBeforeCe12StillFinishesTheItemGrant(int owned) {
        room = 43;
        state.setVar(38, 100);
        state.setSw(460, true);
        state.add('i', 88, owned);
        var event = StoryData.event(room, 11);
        var active = state.page(room, event);
        assertSame(event.pages().getFirst(), active);
        scene = new Interpreter(this, room, 11, active.list());
        state.beginPrologue(scene, 0);
        assertNull(state.prologue());
        boolean resumed = false;
        for (int n = 0; n < 500 && scene.running(); n++) {
            scene.tick();
            state.checkpointPrologue(scene);
            if (!resumed && state.sw(459)) {
                assertTrue(scene.awaiting());
                assertFalse(state.sw(460));
                assertEquals(0, state.count('i', 292));
                var codec = StoryState.TYPE.codecFactory().create(null);
                var data = codec.encodeStart(NbtOps.INSTANCE, state).getOrThrow();
                state = codec.parse(NbtOps.INSTANCE, data).getOrThrow();
                assertNotNull(state.prologue(), scene::where);
                scene = state.prologue().resume(this);
                assertNotNull(scene);
                resumed = true;
                continue;
            }
            if (scene.awaiting()) scene.answer(answer);
        }
        assertTrue(resumed);
        assertFalse(scene.running());
        assertNull(state.prologue());
        assertEquals(0, fights);
        assertEquals(70, state.var(38));
        assertEquals(1, state.count('i', 88));
        assertEquals(1, state.count('i', 292));
    }

    public java.util.function.BooleanSupplier route(int target, dev.bs2mc.data.RObject route, int map, int event) {
        return map == 27 && event == 9 && target == 0 ? () -> false : null;
    }

    @ParameterizedTest @CsvSource({"27,9,2", "27,9,4", "27,9,8", "27,9,10", "5,20,0"})
    void victoryStillCommitsAcrossTheWaitedRoute(int map, int id, int source) {
        room = map;
        page = source;
        if (room == 27) {
            state.setSw(source >= 8 ? 624 : 423, true);
            if (source == 2) state.setSelf(27, 9, "B", true);
            state.setVar(38, source == 2 || source == 8 ? 100 : 0);
        } else {
            state.setVar(38, 0);
            state.setVar(9, 10);
        }
        var e = StoryData.event(room, id);
        var active = state.page(room, e);
        assertSame(e.pages().get(source), active);
        scene = new Interpreter(this, map, id, active.list());
        boolean first = false, second = false;
        for (int n = 0; n < 2000 && scene.running(); n++) {
            scene.tick();
            state.checkpointOutcome(scene);
            if (!first && drops == 1) {
                assertFalse(state.sw(411));
                if (room == 5) assertTrue(state.sw(1098));
                restart();
                first = true;
                continue;
            }
            if (room == 27 && !second && state.sw(411) && !state.sw(424)) {
                restart();
                second = true;
                continue;
            }
            if (scene.awaiting()) scene.answer(answer);
        }
        assertFalse(scene.running(), scene::where);
        assertTrue(first);
        assertEquals(1, drops);
        assertEquals(1, fights);
        assertFalse(state.pendingEncounter());
        if (room == 27) {
            assertEquals(source == 2 || source == 8, second);
            assertTrue(state.sw(411));
            assertTrue(state.sw(424));
        } else {
            assertTrue(state.sw(1097));
            assertTrue(state.sw(1031));
            assertFalse(state.sw(7));
            assertTrue(state.sw(18));
        }
    }
}
