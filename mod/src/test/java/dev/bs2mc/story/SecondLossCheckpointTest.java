package dev.bs2mc.story;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.minecraft.nbt.NbtOps;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** The host substitutes the standard CE11 queue for PartyDeath's player countdown. */
class SecondLossCheckpointTest implements Interpreter.Host {
    private StoryState state = new StoryState();
    private Interpreter event;
    private int page, gameOvers;
    private boolean menu, retry;
    private final List<Integer> fights = new ArrayList<>(), transfers = new ArrayList<>();

    public StoryState state() { return state; }
    public void message(String face, int index, int position, String text, List<String> choices, int cancel) {
        menu = !choices.isEmpty();
    }
    public void transfer(int map, int x, int y, int dir) { transfers.add(map); }
    public Interpreter.Battle battle(int troop, boolean escape, boolean lose, boolean boss, int map, int id) {
        state.setBattle(event.checkpoint(map, page, troop));
        fights.add(troop);
        return () -> retry || troop == 309 ? 0 : 2;
    }
    public void battleOver(int result) { state.finishBattle(result); }
    public void gameOver() { fail("already paid for this death"); }
    public void gameOverAfterLoss() { gameOvers++; }
    public boolean chargeDeathGold() { return false; }

    private void saveAndRead() {
        var codec = StoryState.TYPE.codecFactory().create(null);
        state = codec.parse(NbtOps.INSTANCE, codec.encodeStart(NbtOps.INSTANCE, state).getOrThrow()).getOrThrow();
    }

    @ParameterizedTest @CsvSource({"-1,0", "99999,0", "0,1000"})
    void malformedRetryCannotRestartTheFirstBattle(int jump, int delay) {
        Assumptions.assumeTrue(Files.isDirectory(Path.of(System.getProperty("bs2mc.gameDir", ""), "Data")));
        state.setSw(505, true);
        var arena = StoryData.event(175, 6);
        var list = arena.pages().getFirst().list();
        int at = 0;
        while (list.get(at).code() != 301 || list.get(at).i(1) != 310) at++;
        state.retryEnding(0, new BattleCheckpoint.Cursor(at - 1, BattleCheckpoint.Cursor.layout(list),
                Map.of(), Map.of(1, jump), delay));
        saveAndRead();
        assertSame(arena.pages().get(3), state.page(175, arena));
    }

    @ParameterizedTest @CsvSource({"0,false", "1,false", "2,false", "0,true", "1,true", "2,true"})
    void secondLossLeavesNoEndingAndCanBeRetried(int source, boolean restart) {
        Assumptions.assumeTrue(Files.isDirectory(Path.of(System.getProperty("bs2mc.gameDir", ""), "Data")));
        page = source;
        state.setVar(8, page + 1);
        state.setVar(38, 0);
        state.setSw(28, true);
        state.setVar(31, 101);
        var arena = StoryData.event(175, 6);
        event = new Interpreter(this, 175, 6, state.page(175, arena).list());
        state.beginPrologue(event, page);
        boolean restored = false;
        for (int tick = 0; tick < 2000 && event.running(); tick++) {
            event.tick();
            if (event.awaiting()) event.answer(menu ? 1 : 0);
            state.checkpointPrologue(event);
            state.checkpointOutcome(event);
            if (restart && !restored && fights.size() == 2 && state.afterBattle() != null) {
                saveAndRead();
                var saved = state.afterBattle();
                assertEquals(353, saved.root().get(saved.frames().getFirst().index()).code());
                event = Interpreter.resumeOutcome(this, saved, saved.root());
                assertNotNull(event);
                restored = true;
            }
        }
        assertEquals(restart, restored);
        assertEquals(1, gameOvers);
        assertEquals(List.of(309, 310 + page), fights);
        assertFalse(state.pendingEncounter());
        assertNull(state.prologue());
        if (restart) saveAndRead();
        event = new Interpreter(this, 175, 0, StoryData.common(11).list());
        for (int tick = 0; tick < 1000 && event.running(); tick++) {
            event.tick();
            if (event.awaiting()) event.answer(0);
        }
        assertFalse(event.running());
        assertEquals(List.of(101), transfers);
        assertEquals(1, state.var(39));
        assertFalse(state.sw(7));
        for (int i = 507; i <= 514; i++) assertFalse(state.sw(i));
        assertTrue(state.sw(505));
        saveAndRead();
        // The player can change SEN at the bonfire. The saved choice must still win E, never D.
        state.setVar(38, 80);
        var next = state.page(175, arena);
        assertSame(arena.pages().get(page), next);
        retry = true;
        event = new Interpreter(this, 175, 6, next.list());
        state.beginPrologue(event, page);
        if (restart) {
            saveAndRead();
            event = state.prologue().resume(this);
            assertNotNull(event);
        }
        for (int tick = 0; tick < 2000 && event.running(); tick++) {
            event.tick();
            if (event.awaiting()) {
                assertFalse(menu, "the original ending choice must not be replayed");
                event.answer(0);
            }
            state.checkpointPrologue(event);
            state.checkpointOutcome(event);
        }
        assertFalse(event.running());
        assertEquals(List.of(309, 310 + page, 310 + page), fights);
        assertEquals(List.of(101, 121), transfers);
        assertTrue(state.sw(511));
        assertFalse(state.sw(510));
        assertFalse(state.sw(509));
        assertFalse(state.pendingEncounter());
        saveAndRead();
        assertSame(arena.pages().get(3), state.page(175, arena));
    }
}
