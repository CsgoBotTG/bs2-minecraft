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
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class DuchessCheckpointTest implements Interpreter.Host {
    private StoryState state = new StoryState();
    private Interpreter in;
    private int room, page, answer, battles, drops, fades, response;

    @BeforeEach void gameData() {
        Assumptions.assumeTrue(Files.isDirectory(Path.of(System.getProperty("bs2mc.gameDir", ""), "Data")));
        state.setVar(38, 100);
    }

    public StoryState state() { return state; }
    public int currentMap() { return room; }
    public void transfer(int map, int x, int y, int dir) {
        fail("Unexpected transfer");
    }
    public void message(String face, int index, int pos, String text, List<String> choices, int cancel) {
        answer = choices.size() == 4 ? response : 0;
    }
    public Interpreter.Battle battle(int troop, boolean escape, boolean lose, boolean boss, int map, int event) {
        battles++;
        var fight = in.checkpoint(map, page, troop);
        state.setBattle(fight.defeated(0, StoryData.troop(troop).members().getFirst().enemyId()));
        assertNull(state.prologue());
        return () -> 0;
    }
    public void battleOver(int outcome, int map, int event) { drops += state.finishBattle(outcome).size(); }
    public BooleanSupplier route(int target, RObject route, int map, int event) {
        if (target < 0 || drops == 0) return null;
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
        state.beginPrologue(in, page);
    }

    private void restart() {
        var codec = StoryState.TYPE.codecFactory().create(null);
        var data = codec.encodeStart(NbtOps.INSTANCE, state).getOrThrow();
        state = codec.parse(NbtOps.INSTANCE, data).getOrThrow();
        if (drops == 0) {
            assertNotNull(state.prologue(), in::where);
            in = state.prologue().resume(this);
            assertNotNull(in);
            return;
        }
        var saved = state.afterBattle();
        assertNotNull(saved, in::where);
        in = Interpreter.resumeOutcome(this, saved, saved.root());
        assertNotNull(in);
    }


    private void save() {
        state.checkpointPrologue(in);
        state.checkpointOutcome(in);
    }

    @ParameterizedTest @CsvSource({"17,false,90,false", "20,false,91,true", "22,true,65,true", "17,true,66,false"})
    void tributeSurvivesPageChangeAndTheFadeBeforeTheAutorun(int event, boolean met, int meat, boolean dodo) {
        state.setSw(196, dodo);
        state.setSw(213, met);
        state.setSw(217, met);
        if (!met) state.add('i', 20, 1);
        state.add('i', meat, 1);
        response = 1;
        start(80, event);
        boolean choice = false, fade = false;
        for (int n = 0; n < 700 && in.running(); n++) {
            in.tick();
            save();
            if (!choice && in.awaiting() && answer == 1) {
                assertTrue(state.sw(213));
                restart();
                choice = true;
                continue;
            }
            if (!fade && state.count('i', meat) == 0 && !state.sw(218)) {
                restart();
                fade = true;
                continue;
            }
            if (in.awaiting()) {
                in.answer(answer);
                save();
            }
        }
        assertTrue(choice && fade);
        assertFalse(in.running(), in::where);
        assertTrue(state.sw(217) && state.sw(218));
        assertEquals(0, state.count('i', 20));
        assertEquals(0, state.count('i', meat));
        assertEquals(0, battles);
        assertEquals(100, state.var(38));
        assertNull(state.prologue());
    }

    @ParameterizedTest @CsvSource({"80,17,false,0", "80,22,true,2", "80,20,false,2",
            "57,24,false,0", "57,24,true,0"})
    void alternateFightsKeepTheChosenBranchUntilTheOpponentDisappears(int map, int event, boolean alternate, int pick) {
        response = pick;
        state.setSw(map == 80 ? 213 : 15, alternate);
        start(map, event);
        for (int n = 0; n < 700 && in.running(); n++) {
            in.tick();
            save();
            if (fades > 0) {
                restart();
                break;
            }
            if (in.awaiting()) in.answer(answer);
        }
        assertEquals(1, fades);
        for (int n = 0; n < 100 && in.running(); n++) {
            in.tick();
            save();
            if (in.awaiting()) in.answer(0);
        }
        assertFalse(in.running(), in::where);
        assertFalse(state.pendingEncounter());
        assertNull(state.prologue());
        assertEquals(1, battles);
        assertEquals(1, drops);
        assertEquals(map == 80 ? 70 : 99, state.var(38));
        assertTrue(map == 80 ? state.sw(215) : state.self(map, event, "A"));
    }
}
