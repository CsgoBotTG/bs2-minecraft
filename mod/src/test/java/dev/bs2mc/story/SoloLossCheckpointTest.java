package dev.bs2mc.story;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import net.minecraft.nbt.NbtOps;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class SoloLossCheckpointTest implements Interpreter.Host {
    private StoryState state = new StoryState();
    private Interpreter in;
    private int map, page, battles, returns;

    public StoryState state() { return state; }
    public int currentMap() { return map; }
    public void message(String face, int index, int pos, String text, List<String> choices, int cancel) {}
    public void transfer(int dest, int x, int y, int dir) {
        map = dest;
        returns++;
    }
    public Interpreter.Battle battle(int troop, boolean escape, boolean lose, boolean boss, int room, int id) {
        battles++;
        state.setBattle(in.checkpoint(room, page, troop));
        return () -> -1;
    }
    public void battleOver(int result, int room, int event) {
        assertEquals(2, result);
        assertTrue(state.finishBattle(result).isEmpty());
    }

    private void restart() {
        var codec = StoryState.TYPE.codecFactory().create(null);
        var data = codec.encodeStart(NbtOps.INSTANCE, state).getOrThrow();
        state = codec.parse(NbtOps.INSTANCE, data).getOrThrow();
        var saved = state.afterBattle();
        assertNotNull(saved, in::where);
        assertNull(state.prologue());
        in = Interpreter.resumeOutcome(this, saved, saved.root());
        assertNotNull(in);
    }

    @ParameterizedTest @CsvSource({"6,54,14", "66,32,84", "69,16,14", "153,27,0", "5,127,0", "76,7,0", "78,58,0",
            "167,7,0", "167,71,440", "5,48,31", "332,13,0", "336,34,0", "340,6,31",
            "8,3,0", "15,30,0", "35,55,0", "35,70,15", "35,71,0", "54,4,14", "329,129,900",
            "22,3,14", "22,4,14"})
    void soloLossResumesTheDeathMessageAndTheReturnWithoutStartingAnotherFight(int room, int event, int gate) {
        Assumptions.assumeTrue(Files.isDirectory(Path.of(System.getProperty("bs2mc.gameDir", ""), "Data")));
        map = room;
        state.setSw(69, true);
        if (gate != 0) state.setSw(gate, true);
        var source = StoryData.event(map, event);
        var active = state.page(map, source);
        page = source.pages().indexOf(active);
        in = new Interpreter(this, map, event, active.list());
        state.beginPrologue(in, page);
        for (int n = 0; n < 100 && state.battle() == null; n++) {
            in.tick();
            if (in.awaiting()) in.answer(0);
        }
        if (room == 167) {
            assertTrue(state.sw(440));
            if (gate == 0) assertNotSame(active, state.page(map, source));
        }
        var saved = state.battle();
        assertNotNull(saved, in::where);
        assertNull(state.prologue());
        assertFalse(PatrolGroup.valid(state, saved));
        assertTrue(saved.endsInDeathEvent());
        in = Interpreter.resumeBattle(this, saved, saved.root());
        assertNotNull(in);
        assertTrue(in.resumeDefeat());
        in.tick();
        state.checkpointOutcome(in);
        assertTrue(in.awaiting(), in::where);
        assertFalse(state.sw(69));
        assertEquals(0, state.var(39));
        restart();
        in.tick();
        assertTrue(in.awaiting());
        in.answer(0);
        in.tick();
        state.checkpointOutcome(in);
        assertEquals(1, state.var(39));
        restart();
        for (int n = 0; n < 500 && in.running(); n++) {
            in.tick();
            if (in.awaiting()) in.answer(0);
            state.checkpointOutcome(in);
        }
        assertFalse(in.running(), in::where);
        assertEquals(1, state.var(39));
        assertEquals(1, battles);
        assertEquals(1, returns);
        assertEquals(101, map);
        assertEquals(0, state.var(4));
        if (room == 167) assertFalse(state.self(room, event, "A"));
        assertFalse(state.pendingEncounter());
        assertFalse(state.self(room, event, "D"));
        assertFalse(state.self(room, event, "B"));
    }
}
