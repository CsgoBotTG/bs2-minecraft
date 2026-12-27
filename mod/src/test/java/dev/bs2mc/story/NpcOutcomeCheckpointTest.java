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
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class NpcOutcomeCheckpointTest implements Interpreter.Host {
    private StoryState state = new StoryState();
    private Interpreter in;
    private int room, page, answer, fought, result, battles, drops, fades, transfers;

    @BeforeEach void gameData() {
        Assumptions.assumeTrue(Files.isDirectory(Path.of(System.getProperty("bs2mc.gameDir", ""), "Data")));
        state.setVar(38, 100);
    }

    public StoryState state() { return state; }
    public int currentMap() { return room; }
    public void transfer(int map, int x, int y, int dir) {
        room = map;
        transfers++;
    }
    public void message(String face, int index, int pos, String text, List<String> choices, int cancel) {
        answer = (room == 348 || room == 35) && choices.size() == 3
                || (room == 27 || room == 45) && choices.size() == 4 ? 1 : 0;
    }
    public Interpreter.Battle battle(int troop, boolean escape, boolean lose, boolean boss, int map, int event) {
        battles++;
        fought = troop;
        var fight = in.checkpoint(map, page, troop);
        state.setBattle(result == 0 ? fight.defeated(0, StoryData.troop(troop).members().getFirst().enemyId()) : fight);
        return () -> result;
    }
    public void battleOver(int outcome, int map, int event) { drops += state.finishBattle(outcome).size(); }
    public BooleanSupplier route(int target, RObject route, int map, int event) {
        if (target < 0 || drops == 0 || fades > 0 || !route.b("wait")) return null;
        fades++;
        return () -> false; // restart after 205, while the original NPC is fading
    }

    private void start(int map, int event) {
        room = map;
        var e = StoryData.event(map, event);
        var active = state.page(map, e);
        assertNotNull(active);
        page = e.pages().indexOf(active);
        in = new Interpreter(this, map, event, active.list());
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

    private void runToEnd() {
        boolean restored = false;
        for (int n = 0; n < 500 && in.running(); n++) {
            in.tick();
            state.checkpointOutcome(in);
            if (!restored && (fades > 0 || result == 2 && in.awaiting())) {
                restart();
                restored = true;
                continue;
            }
            if (in.awaiting()) in.answer(answer);
        }
        assertTrue(restored);
        assertFalse(in.running(), in::where);
        assertFalse(state.pendingEncounter());
        assertEquals(1, battles);
        assertEquals(result == 0 ? 1 : 0, drops);
        assertEquals(drops, fades);
    }

    @ParameterizedTest @CsvSource({"3,17,686,687", "5,129,684,685", "318,11,879,878",
            "49,43,0,187", "22,3,229,227"})
    void scriptedFadeDoesNotLeaveTheOpponentAvailableAgain(int map, int id, int gate, int spent) {
        if (gate > 0) state.setSw(gate, true);
        start(map, id);
        runToEnd();
        assertTrue(state.sw(spent));
        var source = StoryData.event(map, id);
        assertNotSame(source.pages().get(page), state.page(map, source));
    }

    @ParameterizedTest @CsvSource({"51,11", "312,14", "312,25"})
    void repeatedNpcTemplateChargesSenOnceAcrossTheCommonFade(int map, int id) {
        start(map, id);
        runToEnd();
        assertEquals(95, state.var(38));
        assertTrue(state.self(map, id, "B"));
    }

    @ParameterizedTest @CsvSource({"62,85,616,618,i,81,70", "133,5,453,454,i,291,70", "348,12,0,924,a,218,99"})
    void questGiftsArriveAfterTheNpcIsGone(int map, int id, int gate, int spent, char kind, int gift, int sen) {
        if (gate > 0) {
            state.setSw(14, true);
            state.setSw(gate, true);
        } else state.setSelf(map, id, "C", true);
        start(map, id);
        runToEnd();
        assertTrue(state.sw(spent));
        assertEquals(1, state.count(kind, gift));
        assertEquals(sen, state.var(38));
    }

    @ParameterizedTest @ValueSource(ints = {0, 2})
    void nightmareLossClearsItsOwnGateAfterReturning(int outcome) {
        result = outcome;
        state.setSw(686, true);
        start(3, 17);
        runToEnd();
        assertEquals(outcome == 0, state.sw(687));
        assertEquals(outcome == 0, state.sw(686));
        assertEquals(outcome == 0 ? 0 : 1, transfers);
    }

    @ParameterizedTest @CsvSource({"43,0,false", "43,3,false", "43,0,true", "44,0,false", "44,3,false", "44,0,true"})
    void bothGateGuardsDisappearAfterTheSameVictory(int id, int bill, boolean lowSen) {
        state.setSw(239, true);
        state.setVar(69, bill);
        state.setVar(38, lowSen ? 25 : 100);
        start(35, id);
        runToEnd();
        assertEquals(202, fought);
        assertTrue(state.sw(240));
        assertEquals(lowSen ? 20 : 95, state.var(38));
    }

    @ParameterizedTest @CsvSource({"3,0,199", "4,0,199", "3,228,200", "4,596,366", "3,229,200", "4,597,366"})
    void twinsRememberWhetherTheBattleWasShared(int id, int gate, int troop) {
        state.setSw(14, true);
        state.setSw(591, true);
        if (gate > 0) state.setSw(gate, true);
        start(22, id);
        runToEnd();
        assertEquals(troop, fought);
        assertTrue(state.sw(227));
        assertEquals(troop != 199, state.sw(591));
        assertEquals(70, state.var(38));
    }

    @ParameterizedTest @ValueSource(strings = {"A", "B"})
    void victoryKeepsTheOriginalInvitationPage(String gate) {
        state.setSelf(45, 12, gate, true);
        state.setSw(432, gate.equals("B"));
        start(45, 12);
        runToEnd();
        assertEquals(212, fought);
        assertTrue(state.sw(430));
        assertFalse(state.sw(432));
        assertEquals(70, state.var(38));
    }

    @Test void allyStepsInAtTheOtherSpeaker() {
        state.setSw(420, true);
        state.setSw(423, true);
        start(27, 3);
        runToEnd();
        assertEquals(208, fought);
        assertTrue(state.sw(411));
        assertFalse(state.sw(423));
        assertEquals(70, state.var(38));
    }

    @Test void fightingTheGryphonLaterInTheQuestStillClearsHisPage() {
        state.setVar(88, 5);
        state.setSw(14, true);
        start(57, 59);
        runToEnd();
        assertEquals(209, fought);
        assertTrue(state.sw(411));
        assertEquals(70, state.var(38));
    }

    @ParameterizedTest @CsvSource({"25,0", "25,402", "25,403", "26,0", "27,0", "26,403", "27,402"})
    void theTeaPartyLeavesTheAbsentGuestAlone(int id, int absent) {
        state.setSw(14, true);
        if (absent > 0) state.setSw(absent, true);
        start(156, id);
        runToEnd();
        assertEquals(180 + id, fought);
        assertEquals(absent != 402, state.sw(400));
        assertEquals(absent != 403, state.sw(401));
        assertEquals(id == 25 ? 100 : 70, state.var(38));
    }
}
