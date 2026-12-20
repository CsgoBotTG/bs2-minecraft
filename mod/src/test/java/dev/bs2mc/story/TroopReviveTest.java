package dev.bs2mc.story;

import dev.bs2mc.entity.EnemyAfflictions;
import net.minecraft.nbt.NbtOps;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class TroopReviveTest {
    @Test void onlyTheFinalDeathOfEachSlotDropsLoot() {
        var battle = new BattleCheckpoint(80, 80, 14, 6, 196, List.of(), -1, -1,
                List.of(), List.of(), List.of()).revealed(1).defeated(1, 168).defeated(0, 167);
        assertEquals(168, battle.fallenForm(1, 0));
        var alive = battle.revive(1).withMagic(new BattleCheckpoint.Magic(1, 168, 0, EnemyAfflictions.Saved.EMPTY));
        var codec = BattleCheckpoint.CODEC;
        var saved = codec.encodeStart(NbtOps.INSTANCE, alive).getOrThrow();
        var loaded = codec.parse(NbtOps.INSTANCE, saved).getOrThrow();
        assertEquals(List.of(1), loaded.revived());
        assertEquals(List.of(1), loaded.revealed());
        assertEquals(List.of(0), loaded.defeated());
        assertEquals(List.of(167), loaded.dropForms());
        assertSame(loaded, loaded.revive(1));
        var dead = loaded.defeated(1, 168).revive(1).defeated(1, 168);
        assertEquals(List.of(1), dead.revived());
        assertTrue(dead.magic().isEmpty());
        var state = new StoryState();
        state.setBattle(dead);
        assertEquals(List.of(167, 168), state.finishBattle(0));
        assertTrue(state.finishBattle(0).isEmpty());
    }

    @Test void legacyDeathsWithoutFormsDoNotConsumeAnotherSlotsDrop() {
        var battle = new BattleCheckpoint(5, 5, 1, 0, 24, List.of(), -1, -1,
                List.of(0), List.of(1, 2), List.of()).defeated(2, 20).defeated(1, 20);
        assertEquals(17, battle.fallenForm(0, 17));
        assertEquals(List.of(20, 20), battle.revive(0).dropForms());
        assertEquals(List.of(20), battle.revive(2).dropForms());
        assertTrue(battle.revive(2).revive(1).dropForms().isEmpty());
    }
}
