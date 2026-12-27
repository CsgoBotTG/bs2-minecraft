package dev.bs2mc.combat.boss.patterns;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class DashPathTest {
    @Test
    void cannotSkipAnInteriorWallOrMissingStep() {
        assertEquals(1.875, DashPath.clearLength(10, d -> d < 2 || d > 3));
        assertEquals(3.375, DashPath.clearLength(6, d -> d != 3.5));
    }

    @Test
    void testsBothBlinkOriginAndArenaEdgeEvenForShortSteps() {
        assertEquals(0, DashPath.clearLength(4, d -> d > 0));
        assertEquals(1, DashPath.clearLength(1.04, d -> d <= 1.02));
        assertEquals(.07, DashPath.clearLength(.07, d -> true));
        assertEquals(6.47, DashPath.clearLength(6.47, d -> true));
    }
}
