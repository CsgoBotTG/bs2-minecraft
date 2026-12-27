package dev.bs2mc.combat.boss.patterns;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.bs2mc.combat.BossMoves;
import dev.bs2mc.combat.BossMoves.Family;
import dev.bs2mc.data.SkillData;
import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.Test;

class DelayedMoveTest {
    private static SkillData source(int id, String note) {
        return new SkillData(id, "", 0, "1", 0, 0, id == 735 ? 11 : 1, 0, 1, note,
                List.of(new SkillData.Effect(21, 73, 1, 0)));
    }

    private static SkillData hit(int id) {
        return new SkillData(id, "", 1, "a.mat * 5", 20, 2, 1, 0, 3, "");
    }

    @Test
    void anExplicitOrbCastWarnsOnceAndSpendsAtMostOneHit() {
        var cast = source(729, "<行動後遅延発動:1,730,3,2,100>");
        var delayed = DelayedMove.resolve(477, cast, DelayedMoveTest::hit);
        assertEquals(730, delayed.impact().id());
        assertEquals(Family.VOLLEY, delayed.family());
        var raw = BossMoves.plan(delayed.family(), delayed.impact(), 0, 0, .6, 6, 0,
                new Random(1), (a, max) -> max, (x, z) -> true);
        var plan = delayed.prepare(raw);
        assertTrue(plan.windup() >= 2);
        assertEquals(.6, plan.parts().get(1).at(), 1e-9);
        assertFalse(plan.canHit(1, false));
        assertEquals(raw.parts().stream().map(BossMoves.Part::zone).toList(),
                plan.parts().stream().map(BossMoves.Part::zone).toList());
    }

    @Test
    void onlyTheConfirmedSelfMarkerCanBecomeAMeteor() {
        var cast = source(735, "<行動後遅延発動:1,736,4,2,100>\n<クールタイム:5>");
        assertEquals(Family.RAIN, DelayedMove.resolve(567, cast, DelayedMoveTest::hit).family());
        assertNull(DelayedMove.resolve(477, cast, DelayedMoveTest::hit));
        assertNull(DelayedMove.resolve(567, cast, i -> null));
        assertNull(DelayedMove.resolve(567, cast, i -> hit(1)));
    }

    @Test
    void turnEndChanceAndUnlistedForcedSpellsAreNotSubstituted() {
        for (String note : List.of("<遅延発動:1,730,3,2,100>", "<行動後遅延発動:1,730,3,2,20>",
                "<行動後遅延発動:1,732,3,2,100>")) {
            assertNull(DelayedMove.resolve(477, source(729, note), DelayedMoveTest::hit));
        }
        assertNull(DelayedMove.resolve(489, source(771, "<行動後遅延発動:1,640,3,2,100>"), DelayedMoveTest::hit));
    }
}
