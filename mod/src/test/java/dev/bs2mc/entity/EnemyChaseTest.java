package dev.bs2mc.entity;

import dev.bs2mc.map.MapWorld;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class EnemyChaseTest {
    @Test void losingSightInsideMeleeOrProjectileRangeStillRequiresAPath() {
        for (double reach : new double[] {3, 9}) {
            assertFalse(EnemyCombatGoal.shouldChase(2, reach, true));
            assertTrue(EnemyCombatGoal.shouldChase(2, reach, false));
            assertTrue(EnemyCombatGoal.shouldChase(reach + 1, reach, true));
        }
    }

    @Test void navigationAppliesTheMapBonusOnceAndDoesNotAccelerateForever() {
        double start = EnemyCombatGoal.chaseSpeed(0, 6, 0.2);
        double middle = EnemyCombatGoal.chaseSpeed(4, 6, 0.2);
        double full = EnemyCombatGoal.chaseSpeed(8, 6, 0.2);
        assertEquals(1, start);
        assertTrue(start < middle && middle < full);
        assertEquals(1 + MapWorld.PACE_UP, full * full, 1e-9);
        assertEquals(full, EnemyCombatGoal.chaseSpeed(400, 6, 0.2));
    }

    @Test void onlySlowerPatrolsClosePartOfTheGapOutsideEightBlocks() {
        double pace = 1 + MapWorld.PACE_UP;
        assertEquals(1, Math.pow(EnemyCombatGoal.chaseSpeed(8, 8, 0.2), 2) / pace, 1e-9);
        assertEquals(1.125, Math.pow(EnemyCombatGoal.chaseSpeed(8, 11, 0.2), 2) / pace, 1e-9);
        assertEquals(1.25, Math.pow(EnemyCombatGoal.chaseSpeed(8, 14, 0.2), 2) / pace, 1e-9);
        double fast = 0.28;
        double input = Math.pow(fast * EnemyCombatGoal.chaseSpeed(8, 30, fast), 2) / pace;
        assertEquals(fast * fast + (0.098 - fast * fast) / 4, input, 1e-9);
        assertEquals(1, Math.pow(EnemyCombatGoal.chaseSpeed(8, 30, 0.34), 2) / pace, 1e-9);
    }
}
