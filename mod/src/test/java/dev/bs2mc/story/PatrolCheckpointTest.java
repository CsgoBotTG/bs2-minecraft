package dev.bs2mc.story;

import java.util.List;
import java.util.Map;
import dev.bs2mc.entity.EnemyAfflictions;
import dev.bs2mc.entity.EnemyStatus;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class PatrolCheckpointTest {
    // Map 51, page 0, command 1. T1 and T4 each have one visible member at index 0.
    private static BattleCheckpoint patrol(int event, int troop) {
        var cursor = new BattleCheckpoint.Cursor(1, 123, Map.of(), Map.of());
        return new BattleCheckpoint(51, 51, event, 0, troop, List.of(cursor),
                -1, -1, List.of(), List.of(), List.of());
    }

    private static CompoundTag save(StoryState state) {
        return (CompoundTag) StoryState.TYPE.codecFactory().create(null).encodeStart(NbtOps.INSTANCE, state).getOrThrow();
    }

    private static StoryState load(CompoundTag tag) {
        return StoryState.TYPE.codecFactory().create(null).parse(NbtOps.INSTANCE, tag).getOrThrow();
    }

    @Test void firstMemberDeathAndLootStayWithTheirEventInEitherOrder() {
        var hollow = patrol(14, 1);
        var wolf = patrol(16, 4);
        for (boolean hollowFirst : List.of(true, false)) {
            var state = new StoryState();
            state.setBattle(hollowFirst ? hollow : wolf);
            assertTrue(state.putAdditional(hollowFirst ? wolf : hollow));
            assertTrue(state.updateBattle(hollow.defeated(0, 1)));
            state = load(save(state));
            assertEquals(List.of(0), state.battleFor(51, 14).defeated());
            assertEquals(wolf, state.battleFor(51, 16));
            // T4 can die in form 7. A duplicate callback must not award form 5 too.
            var changed = wolf.defeated(0, 7);
            assertSame(changed, changed.defeated(0, 5));
            assertTrue(state.updateBattle(changed));
            state = load(save(state));
            assertEquals(List.of(hollowFirst ? 1 : 7), state.finishBattle(0));
            state = load(save(state));
            assertNull(state.battle());
            assertTrue(state.pendingEncounter());
            assertTrue(state.finishBattle(0).isEmpty());
            state.setBattle(state.additionalBattles().getFirst());
            assertTrue(state.additionalBattles().isEmpty());
            assertEquals(List.of(hollowFirst ? 7 : 1), state.finishBattle(0));
            assertFalse(load(save(state)).pendingEncounter());
        }
    }

    @Test void twoPatrolsOfTheSameTroopHaveSeparateProgressAndKeepJoinOrder() {
        var state = new StoryState();
        var primary = patrol(16, 4);
        var first = patrol(14, 1);
        var second = patrol(13, 1);
        state.setBattle(primary);
        assertTrue(state.putAdditional(first));
        assertTrue(state.putAdditional(second));
        assertTrue(state.updateBattle(first.defeated(0, 1)));
        state = load(save(state));
        assertEquals(List.of(first.defeated(0, 1), second), state.additionalBattles());
        assertTrue(state.removeAdditional(51, 14));
        assertFalse(state.updateBattle(first));
        assertEquals(List.of(second), state.additionalBattles());
        state.clearAdditional();
        state = load(save(state));
        assertEquals(primary, state.battle());
        assertTrue(state.additionalBattles().isEmpty());
    }

    @Test void magicTracksMemberAndEncounterAcrossReinforcementsAndLosses() {
        var state = new StoryState();
        var primary = patrol(14, 1);
        var second = patrol(13, 1);
        state.setBattle(primary);
        assertTrue(state.putAdditional(second));
        var poison = new EnemyAfflictions.Saved(140, List.of(new EnemyAfflictions.Effect(2, 9, 1300)));
        var first = new BattleCheckpoint.Magic(0, 1, 7, poison);
        var other = new BattleCheckpoint.Magic(1, 1, 0, EnemyAfflictions.Saved.EMPTY);
        assertTrue(state.updateBattle(second.withMagic(first).revealed(1).withMagic(other)));
        state = load(save(state));
        assertEquals(primary, state.battle());
        var saved = state.battleFor(51, 13);
        assertEquals(List.of(first, other), saved.magic());
        var killed = saved.defeated(1, 1);
        assertSame(killed, killed.withMagic(other));
        assertTrue(state.updateBattle(killed));
        assertEquals(List.of(first), load(save(state)).battleFor(51, 13).magic());
    }

    @Test void oldSpellEntriesCanOnlyResumeInTheSameForm() {
        var state = new StoryState();
        var legacy = new BattleCheckpoint.Magic(0, 1, 7, EnemyAfflictions.Saved.EMPTY);
        state.setBattle(patrol(14, 1).withMagic(legacy));
        var tag = save(state);
        var battle = tag.getCompoundOrEmpty("battle");
        assertFalse(battle.contains("round"));
        assertFalse(battle.getListOrEmpty("magic").getCompoundOrEmpty(0).contains("status"));
        var entry = load(tag).battle().magic().getFirst();
        assertTrue(entry.matches(1));
        assertFalse(entry.matches(185));
    }

    @Test void formRoundAndBuffsStayWithTheirEncounterAndAreNotLootOnLoss() {
        var state = new StoryState();
        var form = new EnemyStatus(185, 0.25F, 2, 1, 1, List.of(25),
                List.of(new EnemyStatus.Buff(32, 427)));
        var member = new BattleCheckpoint.Magic(0, 184, 0, EnemyAfflictions.Saved.EMPTY, form);
        var cursor = new BattleCheckpoint.Cursor(5, 789, Map.of(0, 1), Map.of());
        var round = new BattleCheckpoint.Round(345, 3, false, List.of(0, 0), 1, List.of(cursor), 7);
        var encounter = new BattleCheckpoint(52, 52, 23, 0, 174, List.of(cursor), -1, -1,
                List.of(), List.of(), List.of()).withMagic(member).withRound(round);
        state.setBattle(encounter);
        var old = patrol(16, 4);
        assertTrue(state.putAdditional(old));
        state = load(save(state));
        assertEquals(encounter, state.battle());
        assertTrue(member.matches(185));
        assertFalse(member.matches(184));
        var restarted = encounter.restartPages().withRound(round);
        assertFalse(restarted.magic().getFirst().matches(185), "stale transformed form returned after a second save");
        assertEquals(EnemyStatus.NONE, restarted.magic().getFirst().status());
        assertEquals(round, state.battle().defeated(0, 184).revive(0).round());
        assertTrue(state.updateBattle(encounter.defeated(0, 184)));
        assertTrue(state.finishBattle(2).isEmpty());
        assertFalse(state.updateBattle(encounter));
        assertEquals(old, state.battleFor(51, 16));
    }

    @Test void oldSingleBattleAndOutcomeNeedNoExtraFields() {
        var state = new StoryState();
        var original = patrol(14, 1);
        state.setBattle(original);
        var tag = save(state);
        assertFalse(tag.contains("additional_battles"));
        assertEquals(original, load(tag).battle());
        tag.put("after_battle", tag.get("battle"));
        tag.remove("battle");
        var restored = load(tag);
        assertNull(restored.battle());
        assertEquals(original, restored.afterBattle());
        assertTrue(restored.additionalBattles().isEmpty());
    }

    @Test void clearingPrimaryDoesNotEraseRevealsOrAllowStaleUpdates() throws Exception {
        var state = new StoryState();
        var first = patrol(14, 1);
        var second = patrol(16, 4);
        state.setBattle(first);
        assertFalse(state.putAdditional(first));
        assertTrue(state.putAdditional(second));
        assertTrue(state.updateBattle(second.revealed(0)));
        assertFalse(state.putAdditional(second));
        assertEquals(first, state.battle());
        assertEquals(0, state.version());
        state.setBattle(null);
        state = load(save(state));
        assertFalse(state.updateBattle(first));
        assertNull(state.battleFor(52, 16));
        assertFalse(state.removeAdditional(52, 16));
        assertEquals(second.revealed(0), state.battleFor(51, 16));
        assertFalse(state.beginNewGame(false, () -> fail()));
        assertTrue(state.beginNewGame(true, () -> {}));
        assertFalse(state.pendingEncounter());
        assertTrue(state.additionalBattles().isEmpty());
    }
}
