package dev.bs2mc.combat;

import static org.junit.jupiter.api.Assertions.assertEquals;

import dev.bs2mc.data.SkillData;
import org.junit.jupiter.api.Test;

class BossFlurryTest {
    private static int length(int id, int factor, int scope, int repeats) {
        var skill = new SkillData(id, "", 1, "a.atk * " + factor + " - b.def * 2", 20, 1, scope, 0, repeats, "");
        return BossMoves.flurryLength(skill, Moves.plan(skill, Moves.style(skill), true, .6));
    }

    @Test
    void randomTargetsAndRepeatsDetermineTheNumberOfSeparateSwings() {
        assertEquals(2, length(59, 3, 4, 1));
        assertEquals(3, length(123, 3, 1, 3));
        assertEquals(5, length(94, 5, 5, 2));
    }

    @Test
    void leavesPlainHeavyAndDedicatedMovesAlone() {
        assertEquals(0, length(1, 4, 1, 1));
        assertEquals(0, length(59, 6, 4, 1));
        assertEquals(0, length(317, 4, 1, 4));
        assertEquals(0, length(59, 0, 4, 1));
    }
}
