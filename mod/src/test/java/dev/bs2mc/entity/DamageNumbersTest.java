package dev.bs2mc.entity;

import static dev.bs2mc.entity.Bs2Enemy.Phase.*;
import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class DamageNumbersTest {
    @Test void firstSampleTransformAndPartyResizeAreNotHits() {
        var numbers = new Bs2Enemy.DamageNumbers();
        numbers.sample(0, 74, 300, 600, 0.1, CHASE);
        numbers.sample(1, 75, 125, 250, 0.1, CHASE);
        numbers.sample(2, 75, 100, 200, 0.1, STAGGER);
        assertTrue(numbers.visible.isEmpty());
        numbers.sample(3, 75, 95, 200, 0.1, RECOVER);
        assertEquals(new Bs2Enemy.DamagePopup(50, 3, true, false), numbers.visible.getFirst());
    }

    @Test void earlierHitExpiringDoesNotMoveTheNextOneAcrossTheEnemy() {
        var numbers = new Bs2Enemy.DamageNumbers();
        numbers.sample(0, 13, 35, 35, 0.1, CHASE);
        numbers.sample(1, 13, 33, 35, 0.1, CHASE);
        numbers.sample(10, 13, 30, 35, 0.1, CHASE);
        assertFalse(numbers.visible.getFirst().left());
        assertTrue(numbers.visible.getLast().left());
        numbers.sample(23, 13, 30, 35, 0.1, CHASE);
        assertEquals(1, numbers.visible.size());
        assertTrue(numbers.visible.getFirst().left());
        numbers.sample(32, 13, 35, 35, 0.1, CHASE);
        assertTrue(numbers.visible.isEmpty());
    }
}
