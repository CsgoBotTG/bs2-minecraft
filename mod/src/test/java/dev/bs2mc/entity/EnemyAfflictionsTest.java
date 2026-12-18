package dev.bs2mc.entity;

import dev.bs2mc.data.StateData;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class EnemyAfflictionsTest {
    private static final StateData POISON = new StateData(2, "Poison", 0, 10, 10, 1, false, 100, "", "",
            List.of(new StateData.Feature(22, 7, -0.02), new StateData.Feature(11, 18, 1.5)));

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
