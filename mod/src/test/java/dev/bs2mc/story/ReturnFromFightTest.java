package dev.bs2mc.story;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import net.minecraft.nbt.NbtOps;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class ReturnFromFightTest implements Interpreter.Host {
    private StoryState state = new StoryState();
    private Interpreter in;
    private int room, answer, side, page, troop, result, fights, drops, arrivals;

    @BeforeEach void gameData() {
        Assumptions.assumeTrue(Files.isDirectory(Path.of(System.getProperty("bs2mc.gameDir", ""), "Data")));
    }

    public StoryState state() { return state; }
    public int currentMap() { return room; }
    public void message(String face, int index, int pos, String text, List<String> choices, int cancel) {
        answer = (room == 194 || room == 74) && choices.size() == 2 ? side : 0;
    }
    public void transfer(int map, int x, int y, int dir) {
        room = map;
        state.visitMap(map);
        if (fights > 0) arrivals++;
    }
    public Interpreter.Battle battle(int id, boolean escape, boolean lose, boolean boss, int map, int event) {
        fights++;
        troop = id;
        var fight = in.checkpoint(map, page, troop);
        state.setBattle(result == 0 ? fight.defeated(0, StoryData.troop(id).members().getFirst().enemyId()) : fight);
        return () -> result;
    }
    public void battleOver(int outcome, int map, int event) {
        drops += state.finishBattle(outcome).size();
    }

    private void start(int map, int id) {
        room = map;
        var e = StoryData.event(map, id);
        var active = state.page(map, e);
        assertNotNull(active);
        page = e.pages().indexOf(active);
        in = new Interpreter(this, map, id, active.list());
    }

    private void restart() {
        var codec = StoryState.TYPE.codecFactory().create(null);
        var data = codec.encodeStart(NbtOps.INSTANCE, state).getOrThrow();
        state = codec.parse(NbtOps.INSTANCE, data).getOrThrow();
        var saved = state.afterBattle();
        assertNotNull(saved, in::where);
        in = Interpreter.resumeOutcome(this, saved, saved.root());
        assertNotNull(in);
    }

    private void runWithReturn() {
        boolean before = false, after = false;
        for (int n = 0; n < 2000 && in.running(); n++) {
            in.tick();
            state.checkpointOutcome(in);
            if (!before && fights > 0 && state.battle() == null && in.awaiting()) {
                restart();
                before = true;
            } else if (!after && arrivals == 1 && in.running()) {
                restart();
                after = true;
            } else if (in.awaiting()) in.answer(answer);
        }
        assertTrue(before);
        assertFalse(in.running());
        assertEquals(1, arrivals);
        assertEquals(1, fights);
        assertEquals(result == 0 ? 1 : 0, drops);
        assertFalse(state.pendingEncounter());
    }

    @ParameterizedTest @CsvSource({"3,0,327,121", "3,520,328,189", "17,523,328,189"})
    void theChosenEndingSurvivesTheBattleDialogueAndMapChange(int event, int gate, int expected, int dest) {
        if (gate > 0) state.setSw(gate, true);
        start(179, event);
        runWithReturn();
        assertEquals(expected, troop);
        assertEquals(dest, room);
        assertEquals(dest == 121, state.sw(512));
        for (int id : List.of(69, 67, 13)) assertFalse(state.hasCompanion(id));
        if (room == 121) assertEquals(3, state.page(room, StoryData.event(room, 1)).trigger());
    }

    @ParameterizedTest @ValueSource(ints = {0, 2})
    void firstEncounterWithMirandaCannotStrandTheParty(int outcome) {
        result = outcome;
        state.setSw(626, true);
        state.setSw(7, true);
        state.companion(71, true);
        start(252, 5);
        runWithReturn();
        assertEquals(371, troop);
        assertFalse(state.hasCompanion(71));
        assertFalse(state.sw(7));
        assertEquals(result == 0, state.sw(627));
        assertEquals(result == 0 ? 252 : 101, room);
    }

    @ParameterizedTest @ValueSource(ints = {0, 2})
    void mirandaRematchResumesAfterCountingAndAfterTheNinthReward(int outcome) {
        result = outcome;
        state.setSelf(252, 16, "B", true);
        state.setSelf(252, 16, "C", true);
        state.setVar(114, 8);
        start(252, 16);
        boolean counted = false, awarded = false;
        for (int n = 0; n < 500 && in.running(); n++) {
            in.tick();
            state.checkpointOutcome(in);
            if (!counted && (state.var(114) > 8 || state.var(115) > 0)) {
                restart();
                counted = true;
            } else if (!awarded && state.count('w', 421) > 0) {
                assertFalse(state.sw(628));
                restart();
                awarded = true;
            } else if (in.awaiting()) in.answer(answer);
        }
        assertTrue(counted);
        assertFalse(in.running());
        assertFalse(state.pendingEncounter());
        assertEquals(1, fights);
        assertEquals(371, troop);
        assertEquals(result == 0, awarded);
        assertEquals(result == 0, state.sw(628));
        assertEquals(result == 0 ? 1 : 0, state.count('w', 421));
        assertEquals(result == 0 ? 9 : 8, state.var(114));
        assertEquals(result == 0 ? 0 : 1, state.var(115));
    }

    private void resumeQuest() {
        boolean restored = false;
        for (int n = 0; n < 1200 && in.running(); n++) {
            in.tick();
            state.checkpointOutcome(in);
            if (!restored && fights > 0 && state.battle() == null && in.running()) {
                restart();
                restored = true;
            } else if (in.awaiting()) in.answer(answer);
        }
        assertTrue(restored);
        assertFalse(in.running(), in::where);
        assertEquals(1, fights);
        assertEquals(result == 0 ? 1 : 0, drops);
        assertFalse(state.pendingEncounter());
    }

    @ParameterizedTest @CsvSource({"0,0", "0,2", "1,0", "1,2"})
    void takingSidesKeepsOnlyTheChosenOutcomeAcrossTheReturn(int chosen, int outcome) {
        side = chosen;
        result = outcome;
        state.setVar(31, 101);
        start(194, 8);
        resumeQuest();
        assertEquals(325 + side, troop);
        assertFalse(state.hasCompanion(69));
        assertFalse(state.hasCompanion(67));
        assertEquals(result == 0 && side == 0, state.sw(519));
        assertEquals(result == 0 && side == 1, state.sw(520));
        assertEquals(result == 2 ? 1 : 0, state.count('i', 79));
        assertEquals(result == 2 ? 101 : 194, room);
    }

    @ParameterizedTest @ValueSource(ints = {0, 2})
    void actor61DoesNotStayInThePartyAfterTheRescue(int outcome) {
        result = outcome;
        state.setVar(88, 2);
        state.setVar(31, 101);
        state.setVar(38, 40);
        start(104, 8);
        resumeQuest();
        assertEquals(210, troop);
        assertFalse(state.hasCompanion(61));
        assertEquals(result == 0 ? 3 : 2, state.var(88));
        if (result == 0) assertEquals(41, state.var(38));
    }

    @ParameterizedTest @ValueSource(ints = {0, 1})
    void bothAnswersReturnToTheSameForestAfterTheFight(int pick) {
        state.setSw(580, true);
        state.setSw(579, true);
        state.setVar(38, 100);
        start(74, 13);
        side = pick;
        runWithReturn();
        assertEquals(194, troop);
        assertEquals(37, room);
        assertTrue(state.sw(204) && state.sw(584) && state.sw(585));
        assertFalse(state.sw(579));
        assertEquals(70, state.var(38));
    }
}
