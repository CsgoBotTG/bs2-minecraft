package dev.bs2mc.data;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** VX Ace's element rule: the attack's element that hurts most counts; no element - 1. */
class ElementRateTest {
    private static EnemyData hollow() {
        return new EnemyData(1, "hollow", "", 0, new int[8], 0, 0, 0, 0, "", List.of(), 1, 1, Map.of(9, 1.2, 3, 0.5), List.of());
    }

    @Test
    void weaknessAndResistance() {
        EnemyData e = hollow();
        assertEquals(1.0, e.elementsMaxRate(List.of()), 1e-9);
        assertEquals(1.0, e.elementsMaxRate(List.of(1)), 1e-9);          // physical: it says nothing
        assertEquals(1.2, e.elementsMaxRate(List.of(1, 9)), 1e-9);       // a light blade: the weakness counts
        assertEquals(0.5, e.elementsMaxRate(List.of(3)), 1e-9);          // fire alone: resisted
        assertEquals(1.0, e.elementsMaxRate(List.of(3, 1)), 1e-9);       // fire and physical: the better one
    }
}
