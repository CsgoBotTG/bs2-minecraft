package dev.bs2mc.rpg;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class SkillsTest {
    @Test void onlyAnAttachedPoisonEffectReplacesTheStaticTrail() {
        for (int id : new int[] {299, 300}) {
            assertFalse(Skills.drawTrail(id, true));
            assertTrue(Skills.drawTrail(id, false));
        }
        assertTrue(Skills.drawTrail(65, true));
        assertTrue(Skills.drawTrail(0, false));
    }
}
