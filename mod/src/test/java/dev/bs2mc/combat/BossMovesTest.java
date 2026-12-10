package dev.bs2mc.combat;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.bs2mc.data.SkillData;
import java.util.Random;
import org.junit.jupiter.api.Test;

class BossMovesTest {
    private static SkillData skill(int id, int dmgType, String formula, int hitType, int scope, int repeats) {
        return new SkillData(id, "s" + id, dmgType, formula, 20, hitType, scope, 0, repeats, "");
    }

    private static BossMoves.Plan plan(BossMoves.Family f, SkillData s) {
        return BossMoves.plan(f, s, 0, 0, 0.6, 6, 0, new Random(1), (a, max) -> max, (x, z) -> true);
    }

    @Test
    void familiesByTheGameNumbers() {
        assertEquals(BossMoves.Family.CHARGE, BossMoves.family(skill(53, 1, "a.atk * 8 - b.def * 2", 1, 1, 1)));
        assertEquals(BossMoves.Family.CROSS, BossMoves.family(skill(801, 1, "a.mat * 4", 2, 1, 1)));
        assertEquals(BossMoves.Family.STRIPES, BossMoves.family(skill(940, 1, "a.atk * 4", 1, 1, 1)));
        // a recovery, a buff: no move
        assertNull(BossMoves.family(skill(53, 3, "100", 0, 11, 1)));
        // a plain attack: none either (a plain blow)
        assertNull(BossMoves.family(skill(1, 1, "a.atk * 4 - b.def * 2", 1, 1, 1)));
    }

    @Test
    void aCrossLiesThroughThePlayer() {
        BossMoves.Plan p = plan(BossMoves.Family.CROSS, skill(801, 1, "a.mat * 4", 2, 1, 1));
        assertEquals(5, p.parts().size());                  // a pentagram
        for (BossMoves.Part part : p.parts()) assertTrue(part.zone().contains(6, 0, 0.3));
        assertTrue(p.windup() >= Moves.MIN_WINDUP);
    }

    @Test
    void stripesComeInThreePasses() {
        BossMoves.Plan p = plan(BossMoves.Family.STRIPES, skill(940, 1, "a.atk * 4", 1, 2, 2));
        assertEquals(3, p.parts().stream().mapToDouble(BossMoves.Part::at).distinct().count());
        assertTrue(p.length() > p.windup());
    }

    @Test
    void aRainBeginsWhereThePlayerStands() {
        BossMoves.Plan p = plan(BossMoves.Family.RAIN, skill(29, 1, "a.mat * 3", 2, 2, 3));
        assertTrue(p.parts().size() >= 3);
        assertTrue(p.parts().getFirst().zone().contains(6, 0, 0.3));
        assertFalse(p.parts().get(1).zone().contains(6, 0, 0.0) && p.parts().get(1).at() == 0);
    }
}
