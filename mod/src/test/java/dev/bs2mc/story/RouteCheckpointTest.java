package dev.bs2mc.story;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** Compare original event lists through the world codec. The host supplies combat results and movement. */
class RouteCheckpointTest implements Interpreter.Host {
    private StoryState state = new StoryState();
    private Interpreter event;
    private int here, page, result;
    private List<String> choices;
    private final List<Integer> transfers = new ArrayList<>(), fights = new ArrayList<>(), drops = new ArrayList<>();

    public StoryState state() { return state; }
    public int currentMap() { return here; }
    public void transfer(int map, int x, int y, int dir) {
        transfers.add(map);
        here = map;
    }
    public void message(String face, int index, int position, String text, List<String> options, int cancel) {
        choices = options;
    }
    public Interpreter.Battle battle(int troop, boolean escape, boolean lose, boolean boss, int map, int id) {
        fights.add(troop);
        state.setBattle(event.checkpoint(map, page, troop).defeated(0, StoryData.troop(troop).members().getFirst().enemyId()));
        assertNull(state.prologue());
        assertNull(state.afterBattle());
        return () -> result;
    }
    public void battleOver(int result) { drops.addAll(state.finishBattle(result)); }

    private void start(int map, int id, int source) {
        Assumptions.assumeTrue(Files.isDirectory(Path.of(System.getProperty("bs2mc.gameDir", ""), "Data")));
        here = map;
        page = source;
        event = new Interpreter(this, map, id, StoryData.event(map, id).pages().get(source).list());
        state.beginPrologue(event, source);
    }

    private void reload() {
        int delay = event.troopDelay();
        String where = event.where();
        state.checkpointOutcome(event);
        state.checkpointPrologue(event);
        var codec = StoryState.TYPE.codecFactory().create(null);
        var data = codec.encodeStart(NbtOps.INSTANCE, state).getOrThrow();
        state = codec.parse(NbtOps.INSTANCE, data).getOrThrow();
        var outcome = state.afterBattle();
        if (outcome == null) {
            assertNotNull(state.prologue(), where);
            event = state.prologue().resume(this);
        } else {
            assertNull(state.prologue());
            event = Interpreter.resumeOutcome(this, outcome, outcome.root());
        }
        assertNotNull(event, where);
        assertEquals(delay, event.troopDelay(), where);
    }

    private void answer(int pick) {
        List<String> before = choices;
        reload();
        event.tick();
        assertTrue(event.awaiting(), event::where);
        assertEquals(before, choices);
        event.answer(pick);
        reload();
    }

    private void finish() {
        for (int tick = 0; tick < 2000 && event.running(); tick++) {
            event.tick();
            if (event.awaiting()) event.answer(0);
        }
        assertFalse(event.running(), event::where);
        state.checkpointOutcome(event);
        state.checkpointPrologue(event);
        assertFalse(state.pendingEncounter());
        assertNull(state.prologue());
    }

    @Test void oldCursorsWithoutDelayRemainReadable() {
        var old = new CompoundTag();
        old.putInt("index", 2);
        old.putInt("layout", 123);
        old.put("branches", new CompoundTag());
        old.put("jumps", new CompoundTag());
        var cursor = BattleCheckpoint.Cursor.CODEC.parse(NbtOps.INSTANCE, old).getOrThrow();
        assertEquals(0, cursor.delay());
        assertEquals(old, BattleCheckpoint.Cursor.CODEC.encodeStart(NbtOps.INSTANCE, cursor).getOrThrow());
    }

    @Test void dinahChangesFormOnceAfterTheRemainderOfTheTroopWait() {
        start(175, 6, 0);
        var commands = StoryData.troop(309).pages().get(1).list();
        var effects = new ArrayList<Integer>();
        Interpreter.Troop listener = (code, c) -> effects.add(code == 336 ? c.i(1) : code);
        var live = new Interpreter(this, 0, 0, commands).troop(309, 1, listener);
        live.tick();
        for (int tick = 0; tick < 7; tick++) live.tick();
        assertEquals(13, live.troopDelay());
        assertEquals(0, live.cursors().getLast().delay()); // only Round owns a troop wait
        var round = new BattleCheckpoint.Round(1, 5, false, List.of(0, 0, -1), 1, live.cursors(), live.troopDelay());
        var saved = BattleCheckpoint.Round.CODEC.encodeStart(NbtOps.INSTANCE, round).getOrThrow();
        var resumed = new Interpreter(this, 0, 0, commands).troop(309, 1, listener);
        assertTrue(resumed.resumePage(BattleCheckpoint.Round.CODEC.parse(NbtOps.INSTANCE, saved).getOrThrow()));
        for (int tick = 0; tick < 12; tick++) resumed.tick();
        assertTrue(effects.isEmpty());
        resumed.tick();
        assertFalse(resumed.running());
        assertEquals(List.of(337, 269), effects);
    }

    private int dinah(boolean restart) {
        state.setVar(8, 1);
        state.setVar(38, 0);
        start(175, 6, 0);
        boolean before = false, after = false;
        int tick = 0;
        for (; tick < 2000 && event.running(); tick++) {
            event.tick();
            if (event.awaiting()) {
                if (choices.isEmpty()) event.answer(0);
                else if (restart) answer(1);
                else event.answer(1);
            } else if (restart && !before && fights.isEmpty() && event.troopDelay() == 9) {
                reload();
                before = true;
            } else if (restart && !after && fights.size() == 2 && event.troopDelay() == 49) {
                reload(); // 230 after the second victory, before S511
                after = true;
            }
        }
        assertFalse(event.running(), event::where);
        assertEquals(List.of(309, 310), fights);
        assertEquals(2, drops.size());
        assertEquals(List.of(121), transfers);
        assertTrue(state.sw(511));
        if (restart) assertTrue(before && after);
        return tick;
    }

    @Test void dinahKeepsBothWaitsAndPaysEachBattleOnce() {
        assertEquals(new RouteCheckpointTest().dinah(false), dinah(true));
    }

    @ParameterizedTest @ValueSource(ints = {0, 1})
    void cycleCounterSurvivesTheWaitInsideCe201(int source) {
        state.setSw(514, true);
        state.setSw(524, source == 1);
        state.setVar(10, 6);
        state.setVar(9, 10);
        if (source == 1) state.add('a', 131, 1);
        state.add('i', 74, 2);
        start(101, 11, source);
        for (int tick = 0; tick < 300 && state.var(47) == 0; tick++) {
            event.tick();
            if (event.awaiting()) {
                if (choices.isEmpty()) event.answer(0);
                else answer(0);
            }
        }
        assertEquals(2, state.var(47));
        assertEquals(20, event.troopDelay());
        assertFalse(state.sw(514));
        assertEquals(1, state.count('i', 74));
        reload();
        finish();
        assertFalse(state.sw(514));
        assertEquals(source == 1, state.sw(524));
        assertEquals(source == 1, state.sw(517));
        assertEquals(1, state.count('i', 74));
        assertEquals(2, state.var(47));
        assertEquals(List.of(110), transfers);
    }

    @Test void chaosResumeDoesNotGrantDustOrAdvanceTheFloorTwice() {
        state.setSw(653, true);
        state.setSw(862, true);
        state.setVar(870, 3);
        state.setVar(119, 4);
        start(202, 10, 1);
        for (int tick = 0; tick < 300 && state.count('i', 95) == 0; tick++) {
            event.tick();
            if (event.awaiting()) answer(0);
        }
        assertEquals(1, state.count('i', 95));
        reload();
        for (int tick = 0; tick < 300 && state.var(119) == 4; tick++) event.tick();
        assertEquals(5, state.var(119));
        reload();
        finish();
        assertEquals(1, state.count('i', 95));
        assertFalse(state.sw(862));
        assertEquals(3, state.var(60));
        assertEquals(5, state.var(119));
        assertEquals(1, transfers.size());
    }

    @Test void squirrelBonusPrecedesTheFloorChange() {
        start(203, 20, 0);
        for (int tick = 0; tick < 50 && state.var(119) == 0; tick++) event.tick();
        int bonus = state.var(119);
        assertTrue(bonus >= 2 && bonus <= 4);
        reload();
        finish();
        assertEquals(bonus + 1, state.var(119));
        assertEquals(1, transfers.size());
    }

    @Test void chaosBossChoiceAfterVictory() {
        start(271, 11, 0);
        boolean answered = false;
        for (int tick = 0; tick < 1000 && event.running() && !answered; tick++) {
            event.tick();
            if (event.awaiting()) {
                if (choices.isEmpty()) event.answer(0);
                else {
                    answer(1);
                    answered = true;
                }
            }
        }
        assertTrue(answered);
        finish();
        assertEquals(List.of(539), fights);
        assertEquals(1, drops.size());
        assertEquals(List.of(291), transfers);
    }

    @ParameterizedTest @ValueSource(ints = {2, 11, 21})
    void chaosLossChargesOnceAndFinishesCleanupAfterReturning(int id) {
        result = 2;
        state.setVar(855, 501);
        state.setSw(859, true);
        state.add('i', 95, 1);
        start(203, id, id == 21 ? 0 : 1);
        untilDeath();
        state.setVar(855, 0);
        reload();
        for (int tick = 0; tick < 300 && here != 202; tick++) {
            event.tick();
            if (event.awaiting()) event.answer(0);
        }
        assertEquals(202, here);
        reload();
        finish();
        assertEquals(1, fights.size());
        assertTrue(drops.isEmpty());
        assertEquals(1, state.var(39));
        assertEquals(List.of(202), transfers);
        assertFalse(state.sw(859));
        assertEquals(0, state.count('i', 95));
    }

    @ParameterizedTest @ValueSource(ints = {1, 14, 21})
    void nestedChaosVictoryReopensOnlyTheMessage(int roll) {
        state.setVar(863, roll);
        start(263, 3, 0);
        for (int tick = 0; tick < 200 && !state.sw(791); tick++) event.tick();
        assertTrue(state.sw(791));
        assertTrue(event.awaiting());
        assertEquals(1, drops.size());
        reload(); // map → CE295 → CE12 or CE297
        var wrongTroop = event.checkpoint(263, 0, roll == 1 ? 526 : 514);
        assertNull(Interpreter.resumeOutcome(this, wrongTroop, wrongTroop.root()));
        finish();
        assertEquals(1, fights.size());
        assertEquals(1, drops.size());
        assertFalse(state.sw(7));
        assertTrue(transfers.isEmpty());
    }

    @ParameterizedTest @ValueSource(ints = {1, 14, 21})
    void nestedChaosBossLossResumesInsideItsOwnBranch(int roll) {
        result = 2;
        state.setVar(863, roll);
        state.setSw(859, true);
        state.add('i', 95, 1);
        start(263, 3, 0);
        untilDeath();
        reload();
        finish();
        assertEquals(List.of(roll == 1 ? 514 : roll == 14 ? 526 : 533), fights);
        assertEquals(List.of(202), transfers);
        assertEquals(1, state.var(39));
        assertEquals(0, state.count('i', 95));
    }

    private void untilDeath() {
        for (int tick = 0; tick < 500 && state.var(39) == 0; tick++) {
            event.tick();
            if (event.awaiting()) event.answer(0);
        }
        assertEquals(1, state.var(39));
    }

    @ParameterizedTest @ValueSource(ints = {214, 280})
    void directChaosDeathCannotRepeatTheCharge(int map) {
        start(map, map == 214 ? 6 : 29, 0);
        untilDeath();
        reload();
        finish();
        assertEquals(List.of(202), transfers);
        assertEquals(1, state.var(39));
    }

    @Test void chaosDrinkIsGrantedBeforeItsSwitch() {
        start(208, 42, 0);
        for (int tick = 0; tick < 100 && state.count('i', 60) == 0; tick++) {
            event.tick();
            if (event.awaiting()) event.answer(0);
        }
        assertEquals(1, state.count('i', 60));
        assertFalse(state.sw(789));
        reload();
        finish();
        assertTrue(state.sw(789));
        assertEquals(1, state.count('i', 60));
    }

    @Test void finalArenaRewardOnlyOnce() {
        start(408, 5, 0);
        for (int tick = 0; tick < 1000 && state.count('i', 84) == 0; tick++) {
            event.tick();
            if (event.awaiting()) event.answer(0);
        }
        assertEquals(50, state.count('i', 84));
        reload();
        finish();
        assertEquals(List.of(627), fights);
        assertEquals(50, state.count('i', 84));
        assertEquals(List.of(202), transfers);
    }

    @Test void firstArenaLossResumesCe296() {
        state.setVar(879, 4);
        result = 2;
        start(408, 9, 0);
        untilDeath();
        reload();
        finish();
        assertEquals(List.of(622), fights);
        assertEquals(1, state.var(39));
        assertEquals(0, state.var(879));
        assertEquals(List.of(202), transfers);
    }

    @Test void bossDoorRestoresAcrossMapAndCommonEventBoundaries() {
        state.setVar(117, 9);
        state.setSw(664, true);
        state.setSw(677, true);
        start(203, 22, 3);
        event.tick();
        assertTrue(state.sw(678));
        reload();
        for (int tick = 0; tick < 100 && here != 271; tick++) event.tick();
        assertEquals(271, here);
        assertEquals(1, state.var(119));
        assertFalse(state.sw(678));
        reload();
        finish();
        assertEquals(List.of(271), transfers);
        assertEquals(1, state.var(119));
    }

    @Test void missingRootAndChangedLayoutsAreRejected() {
        start(271, 11, 0);
        var frames = event.cursors();
        assertNull(new PrologueCheckpoint(271, 11, 1, frames).resume(this));
        assertNull(new PrologueCheckpoint(271, 19, 0, frames).resume(this));
        assertNull(new PrologueCheckpoint(203, 22, 3, frames).resume(this));
        assertFalse(PrologueCheckpoint.supports(203, 22, 0));
        assertFalse(PrologueCheckpoint.supports(203, 9999, 0));
        assertFalse(PrologueCheckpoint.supports(203, 22, -1));
        var missing = event.checkpoint(271, 99, 539);
        assertFalse(missing.chaosBattle());
        assertNull(Interpreter.resumeOutcome(this, missing, missing.root()));
    }

    @Test void nestedChoiceKeepsOneKeyChargeBeforeTheSwitch() {
        state.setVar(866, 5); // 202/e30 #685 exits the event below this threshold
        state.add('i', 47, 2);
        start(202, 30, 0);
        int menu = 0;
        for (int tick = 0; tick < 600 && state.count('i', 47) == 2; tick++) {
            event.tick();
            if (!event.awaiting()) continue;
            if (choices.isEmpty()) event.answer(0);
            else answer(List.of(2, 1, 0).get(menu++));
        }
        assertEquals(3, menu);
        assertEquals(1, state.count('i', 47));
        assertFalse(state.sw(546));
        reload();
        finish();
        assertEquals(1, state.count('i', 47));
        assertTrue(state.sw(546));
    }
}
