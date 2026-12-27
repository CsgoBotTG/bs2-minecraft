package dev.bs2mc.combat.boss.patterns;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.bs2mc.combat.BossMoves;
import dev.bs2mc.combat.BossMoves.Family;
import dev.bs2mc.combat.Moves;
import dev.bs2mc.data.SkillData;
import java.util.List;
import org.junit.jupiter.api.Test;

class TheaterMovesTest {
    private static SkillData skill(int id) {
        return new SkillData(id, "", 1, "10000", 0, 0, 2, 0, 1, "");
    }

    @Test
    void onlyTheStageRoleReinterpretsTheSkill() {
        assertEquals(Family.QUAKE, TheaterMoves.family(567, skill(776)));
        assertEquals(Family.LATTICE, TheaterMoves.family(489, skill(776)));
        assertEquals(Family.CROSS, TheaterMoves.family(560, skill(428)));
        assertEquals(Family.CROSS, TheaterMoves.family(568, skill(428)));
        assertEquals(BossMoves.family(skill(428)), TheaterMoves.family(282, skill(428)));
        assertNull(TheaterMoves.family(563, skill(859)));
        assertNull(TheaterMoves.family(563, null));
    }

    @Test
    void checkmateIsStillAnExecution() {
        var checkmate = new SkillData(342, "", 1, "10000000", 0, 0, 2, 0, 1, "",
                List.of(new SkillData.Effect(21, 1, 1, 0)));
        assertEquals(Family.CHESS, TheaterMoves.family(577, checkmate));
        assertTrue(Moves.executes(checkmate));
    }

    @Test
    void eachFaceWarnsOncePerPipButCanOnlyHitOnce() {
        for (int face = 1; face <= 6; face++) {
            int id = face == 1 ? 851 : face + 858;
            assertEquals(Family.RAIN, TheaterMoves.family(563, skill(id)));
            var plan = TheaterMoves.dice(id, 4, 6, Math.PI / 3, (x, z) -> true);
            assertEquals(face, plan.parts().size());
            assertEquals(face, plan.parts().stream().map(BossMoves.Part::at).distinct().count());
            assertEquals(1, plan.parts().stream().filter(q -> q.zone().contains(4, 6, .225)).count());
            assertEquals(1, plan.cap());
        }
    }

    @Test
    void rotationAvoidsTheEdgeAndAClippedFaceCannotMultiplyDamage() {
        var four = TheaterMoves.dice(862, 0, 0, 0, (x, z) -> x >= -.01);
        assertEquals(4, four.parts().size());
        assertTrue(four.parts().stream().allMatch(q -> q.zone().x() >= -.01));
        var six = TheaterMoves.dice(864, 0, 0, 0, (x, z) -> false);
        assertEquals(1, six.parts().size());
        assertEquals(1, six.damageHits());
    }
}
