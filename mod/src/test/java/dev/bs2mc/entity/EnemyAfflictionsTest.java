package dev.bs2mc.entity;

import dev.bs2mc.data.StateData;
import net.minecraft.nbt.NbtOps;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class EnemyAfflictionsTest {
    private static final StateData POISON = new StateData(2, "Poison", 0, 10, 10, 1, false, 100, "", "",
            List.of(new StateData.Feature(22, 7, -0.02), new StateData.Feature(11, 18, 1.5)));

    @Test
    void sleepUsesTimeInsteadOfActionsAndOnlyAHitCanWakeItEarly() {
        var sleep = new StateData(6, "Sleep", 4, 3, 5, 1, true, 75, "", "", List.of());
        var effects = new EnemyAfflictions();
        effects.apply(sleep, 3, 10);
        assertTrue(effects.restricted());
        assertFalse(effects.endAction());
        var saved = effects.save();
        effects.restore(saved, 111, id -> sleep);
        assertTrue(effects.restricted());
        assertFalse(effects.onDamage(() -> 75));
        assertTrue(effects.onDamage(() -> 74));
        assertFalse(effects.restricted());
        effects.restore(saved, 111, id -> sleep);
        effects.tick(129, 100);
        assertTrue(effects.restricted());
        effects.tick(130, 100);
        assertFalse(effects.restricted());
        assertEquals(EnemyAfflictions.Saved.EMPTY, effects.save());
    }

    @Test
    void stunAndPoisonEndIndependentlyAndBreakIsNeverRestoredAsSleep() {
        var stun = new StateData(13, "Stun", 4, 1, 1, 1, false, 0, "", "", List.of());
        var effects = new EnemyAfflictions();
        effects.apply(POISON, 10, 0);
        effects.apply(stun, 1, 1);
        assertTrue(effects.restricted());
        assertEquals(7, effects.tick(40, 350));
        assertFalse(effects.onDamage(() -> 0));
        assertTrue(effects.restricted());
        effects.tick(41, 350);
        assertFalse(effects.restricted());
        assertEquals(7, effects.tick(80, 350));
        for (int id : List.of(7, 8)) {
            var broken = new StateData(id, "Break", 4, 2, 2, 1, false, 0, "", "", List.of());
            effects.restore(new EnemyAfflictions.Saved(100,
                    List.of(new EnemyAfflictions.Effect(id, 0, 110))), 80, ignored -> broken);
            assertFalse(effects.restricted());
        }
    }

    @Test
    void refreshKeepsThePulseAndRestartsTheActionCount() {
        var effects = new EnemyAfflictions();
        effects.apply(POISON, 10, 100);
        for (int i = 0; i < 9; i++) effects.endAction();
        assertEquals(0, effects.tick(139, 500));
        effects.apply(POISON, 10, 139);
        effects.endAction();
        assertEquals(10, effects.tick(140, 500));
        assertEquals(0, effects.tick(141, 500));
        assertEquals(1, effects.tick(180, 20));
        for (int i = 0; i < 9; i++) effects.endAction();
        assertTrue(effects.ids().isEmpty());
        assertEquals(0, effects.tick(220, 500));
    }

    @Test
    void loadingKeepsTheNextPulseAndTheLastAction() {
        var before = new EnemyAfflictions();
        before.apply(POISON, 10, 100);
        for (int i = 0; i < 9; i++) before.endAction();
        assertEquals(7, before.tick(140, 350));
        var tag = EnemyAfflictions.Saved.CODEC.encodeStart(NbtOps.INSTANCE, before.save()).getOrThrow();
        var saved = EnemyAfflictions.Saved.CODEC.parse(NbtOps.INSTANCE, tag).getOrThrow();
        var after = new EnemyAfflictions();
        after.restore(saved, 179, id -> id == 2 ? POISON : null);
        assertEquals(before.save(), after.save());
        assertEquals(0, after.tick(179, 350));
        assertEquals(7, after.tick(180, 350));
        assertTrue(after.endAction());
        assertEquals(EnemyAfflictions.Saved.EMPTY, after.save());
        assertEquals(0, after.tick(220, 350));
    }

    @Test
    void elapsedAndUnknownEffectsStayGone() {
        var effects = new EnemyAfflictions();
        effects.apply(POISON, 10, 100);
        var saved = effects.save();
        effects.restore(saved, 139, id -> null);
        assertTrue(effects.ids().isEmpty());
        effects.restore(saved, 1300, id -> POISON);
        assertTrue(effects.ids().isEmpty());
        assertEquals(0, effects.tick(1300, 350));
        effects.restore(saved, 900, id -> POISON);
        assertEquals(7, effects.tick(900, 350));
        assertEquals(0, effects.tick(901, 350));
        assertTrue(effects.remove(2));
        assertFalse(effects.endAction());
        assertEquals(0, effects.tick(940, 350));
    }

    @Test
    void idleTargetTimesOutAndRecoveryStopsDamage() {
        var effects = new EnemyAfflictions();
        effects.apply(POISON, 10, 100);
        assertEquals(10, effects.tick(1260, 500));
        assertEquals(0, effects.tick(1300, 500));
        assertTrue(effects.ids().isEmpty());
        effects.apply(POISON, 10, 1500);
        effects.clear();
        assertEquals(0, effects.tick(1540, 500));
    }
}
