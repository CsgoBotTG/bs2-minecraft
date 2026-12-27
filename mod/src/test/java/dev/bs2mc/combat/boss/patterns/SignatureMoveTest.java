package dev.bs2mc.combat.boss.patterns;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.bs2mc.combat.BossMoves;
import dev.bs2mc.combat.Moves;
import dev.bs2mc.data.EnemyData;
import dev.bs2mc.data.EnemyData.Action;
import dev.bs2mc.data.SkillData;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class SignatureMoveTest {
    private static final SkillData HIT = new SkillData(164, "", 1, "a.atk * 4", 20, 1, 1, 0, 1, "");
    private static final SkillData SHOT = new SkillData(14, "", 1, "a.mat * 5", 20, 2, 1, 0, 1, "");
    private static final SkillData SWEEP = new SkillData(76, "", 1, "a.atk * 4", 20, 1, 1, 0, 1, "");

    private static EnemyData enemy(int id, Action... rows) {
        return new EnemyData(id, "", "", 0, new int[8], 0, 0, 0, 0, "", List.of(rows), 1, 1, Map.of(), List.of());
    }

    private static Action row(int skill) {
        return new Action(skill, 5, 0, 0, 0);
    }

    @Test
    void leaveScriptsEmptyTablesSyntheticAttacksAndSelfBuffsAlone() {
        for (int id : new int[]{184, 185, 268, 269, 270, 271, 272})
            assertNull(SignatureMove.select(enemy(id, row(164)), i -> HIT));
        assertNull(SignatureMove.select(enemy(6), i -> HIT));
        assertNull(SignatureMove.select(enemy(6, row(1)), i -> Moves.PLAIN_ATTACK));
        assertNull(SignatureMove.select(enemy(6, row(164)), i -> null));
        assertNull(SignatureMove.select(enemy(6, row(12)), i -> new SkillData(12, "", 0, "", 0, 0, 11, 0, 1, "")));
        assertNull(SignatureMove.select(enemy(6, row(164)), i -> new SkillData(164, "", 1, "a.atk * 4", 20,
                1, 1, 0, 1, "", List.of(new SkillData.Effect(44, 37, 0, 0)))));
    }

    @Test
    void dontReplaceAConditionalOrLatePhaseSpecial() {
        assertNull(SignatureMove.select(enemy(6, row(164), new Action(164, 9, 4, 31, 0)), i -> HIT));
        assertNull(SignatureMove.select(enemy(6, row(164), new Action(76, 7, 2, 0, .4)), i -> i == 164 ? HIT : SWEEP));
    }

    @Test
    void shortLungeChoosesMeleeAndRequiresAnOpenPath() {
        var move = SignatureMove.select(enemy(6, row(14), row(164)), i -> i == 164 ? HIT : SHOT);
        assertEquals(164, move.skillId());
        assertFalse(move.fits(6, .6, false));
        assertFalse(move.fits(8.1, .6, true));
        assertTrue(move.plan(0, 0, .6, 6, 0, (a, max) -> 4).parts().isEmpty());
        var plan = move.plan(0, 0, .6, 6, 0, (a, max) -> max);
        assertEquals(7.5, plan.parts().getFirst().zone().radius());
        assertEquals(BossMoves.Motion.CHARGE, plan.motion());
        assertTrue(plan.blockable());
        assertEquals(1, plan.cap());
    }

    @Test
    void aCastersFanSharesOneHitAndEachLaneStopsAtItsWall() {
        var move = SignatureMove.select(enemy(44, row(14)), i -> SHOT);
        assertEquals(BossMoves.Family.VOLLEY, move.family());
        var plan = move.plan(0, 0, .6, 8, 0, (a, max) -> a == 0 ? max : 3);
        assertEquals(3, plan.parts().size());
        assertTrue(plan.parts().getFirst().zone().contains(8, 0, .225));
        assertEquals(3, plan.parts().getLast().zone().radius());
        assertFalse(plan.canHit(1, false));
    }
}
