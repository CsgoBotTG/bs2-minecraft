package dev.bs2mc.story;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import net.minecraft.nbt.NbtOps;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;

class AfterBattleTest implements Interpreter.Host {
    private StoryState state = new StoryState();
    private Interpreter event;
    private int result, fights, messages, transfers, source;

    public StoryState state() { return state; }
    // The original speaker fell and already left a stain. A different UUID answers after the restart.
    private int answeringSouls;
    public int gold() { return answeringSouls; }
    public void addGold(int n) { answeringSouls += n; }
    public void message(String face, int index, int position, String text, List<String> choices, int cancel) {
        if (fights > 0) messages++;
    }
    public void transfer(int map, int x, int y, int direction) {
        assertEquals(101, map);
        transfers++;
    }
    public Interpreter.Battle battle(int troop, boolean escape, boolean lose, boolean boss, int map, int id) {
        fights++;
        var active = event.checkpoint(map, source, troop);
        assertNull(Interpreter.resumeOutcome(this, active, active.root()));
        if (troop == 174 && result == 0) {
            active = active.defeated(0, 184);
            assertSame(active, active.defeated(0, 185));
            var nbt = BattleCheckpoint.CODEC.encodeStart(NbtOps.INSTANCE, active).getOrThrow();
            active = BattleCheckpoint.CODEC.parse(NbtOps.INSTANCE, nbt).getOrThrow();
            assertEquals(List.of(184), active.dropForms());
        }
        state.setBattle(active);
        return () -> result;
    }
    public void battleOver(int outcome) {
        StoryBattle.grantDrops(this, state.finishBattle(outcome), false, () -> 0.999);
    }

    private void reload() {
        var codec = StoryState.TYPE.codecFactory().create(null);
        var saved = codec.encodeStart(NbtOps.INSTANCE, state).getOrThrow();
        state = codec.parse(NbtOps.INSTANCE, saved).getOrThrow();
        assertNull(state.battle());
        var branch = state.afterBattle();
        assertNotNull(branch);
        assertNull(Interpreter.resumeBattle(this, branch, branch.root()));
        assertNull(Interpreter.resumeOutcome(this, branch, List.of()));
        event = Interpreter.resumeOutcome(this, branch, branch.root());
        assertNotNull(event);
    }

    private void run(int map, int id, int page, int outcome) {
        Assumptions.assumeTrue(Files.isDirectory(Path.of(System.getProperty("bs2mc.gameDir", ""), "Data")));
        source = page;
        result = outcome;
        event = new Interpreter(this, map, id, StoryData.event(map, id).pages().get(page).list());
        boolean read = false, counted = false, moved = false;
        for (int t = 0; t < 800 && event.running(); t++) {
            event.tick();
            state.checkpointOutcome(event);
            if (event.awaiting()) {
                if (fights == 0) event.answer(0);
                else if (!read) {
                    read = true;
                    reload();
                    if (result == 2) answeringSouls = 73;
                } else event.answer(0);
            } else if (!counted && state.var(39) > 0) {
                counted = true;
                reload();
            } else if (!moved && transfers > 0 && event.running()) {
                moved = true;
                reload();
            }
        }
        assertTrue(read);
        assertFalse(event.running());
        assertFalse(state.pendingEncounter());
        assertEquals(1, fights);
        assertEquals(2, messages);
        if (outcome == 2) {
            assertTrue(counted && moved);
            assertEquals(73, answeringSouls, "a returning party member paid for somebody else's wipe");
            assertEquals(1, transfers);
            assertEquals(1, state.var(39));
            assertTrue(state.sw(28));
            assertFalse(state.sw(56));
            assertEquals(0, state.var(11));
        }
    }

    @Test void firstLossFinishesOnOriginalEventAfterLibraryTransfer() {
        run(52, 23, 0, 2);
        assertTrue(state.self(52, 23, "A"));
        assertFalse(state.self(101, 23, "A"));
    }

    @Test void retryVictoryCountsOnceAcrossVictoryMessageReload() {
        state.setSelf(52, 23, "A", true);
        run(52, 23, 1, 0);
        assertTrue(state.sw(56));
        assertFalse(state.sw(7));
        assertEquals(1, state.var(11));
        assertEquals(0, transfers);
        assertEquals(1, state.count('i', 273));
        assertTrue(state.finishBattle(0).isEmpty());
    }

    @Test void escapedAndLostBattlesDiscardPendingDrops() {
        var root = new Interpreter(this, 52, 23, List.of());
        for (int outcome : List.of(1, 2, 3)) {
            state.setBattle(root.checkpoint(52, 0, 174).defeated(0, 184).revealed(1));
            assertTrue(state.finishBattle(outcome).isEmpty());
            assertTrue(state.finishBattle(0).isEmpty());
        }
    }

    @Test void legacyCheckpointAndTwoMembersOfTheSameForm() {
        var root = new Interpreter(this, 52, 23, List.of());
        var first = root.checkpoint(52, 0, 174).defeated(0, 184);
        var nbt = (net.minecraft.nbt.CompoundTag) BattleCheckpoint.CODEC.encodeStart(NbtOps.INSTANCE, first).getOrThrow();
        nbt.remove("drop_forms");
        var old = BattleCheckpoint.CODEC.parse(NbtOps.INSTANCE, nbt).getOrThrow();
        assertEquals(List.of(0), old.defeated());
        assertTrue(old.dropForms().isEmpty());
        state.setBattle(first.revealed(1).defeated(1, 184));
        assertEquals(List.of(184, 184), state.finishBattle(0));
        assertTrue(state.finishBattle(0).isEmpty());
    }

    @Test void directLossMustMatchTheCommandAtTheSavedPosition() {
        Assumptions.assumeTrue(Files.isDirectory(Path.of(System.getProperty("bs2mc.gameDir", ""), "Data")));
        var commands = StoryData.event(51, 13).pages().getFirst().list();
        var start = new Interpreter(this, 51, 13, commands);
        assertFalse(start.checkpoint(51, 0, 1).endsInDeathEvent());
        var atFight = new BattleCheckpoint.Cursor(1, BattleCheckpoint.Cursor.layout(commands), Map.of(), Map.of());
        assertTrue(start.restoreStack(List.of(atFight)));
        assertTrue(start.checkpoint(51, 0, 1).endsInDeathEvent());
        assertFalse(start.checkpoint(51, 0, 4).endsInDeathEvent());
        assertFalse(start.checkpoint(51, 9, 1).endsInDeathEvent());
    }

    @Test void rabbitHoleLossAlsoFinishesAfterReload() {
        for (int id : List.of(13, 14, 15, 16, 11, 12, 52)) {
            var encounter = new AfterBattleTest();
            encounter.run(51, id, 0, 2);
            assertFalse(encounter.state.self(51, id, "D"));
            assertFalse(encounter.state.self(51, id, "B"));
        }
    }
}
