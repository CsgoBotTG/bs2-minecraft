package dev.bs2mc.combat;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.bs2mc.combat.BossMoves.Family;
import dev.bs2mc.combat.BossMoves.Plan;
import dev.bs2mc.data.SkillData;
import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.Test;

class BossPhasePatternTest {
    private static SkillData skill(int id, int scope, int repeats) {
        return new SkillData(id, "", 1, "a.atk * 3", 20, 1, scope, 0, repeats, "");
    }

    private static Plan plan(Family family, SkillData skill, int phase) {
        return BossMoves.plan(family, skill, 0, 0, .6, 6, 0, new Random(1),
                (a, max) -> max, (x, z) -> true, phase);
    }

    private static boolean hit(Plan p, double at, double x, double z) {
        return p.parts().stream().anyMatch(q -> q.at() == at && q.zone().contains(x, z, .225));
    }

    @Test
    void initialPhaseAndExecutionsRetainTheOriginalPlan() {
        var lethal = new SkillData(458, "", 1, "a.atk * 3", 20, 1, 1, 0, 1, "",
                List.of(new SkillData.Effect(21, 1, 1, 0)));
        for (Family family : Family.values()) {
            var s = skill(29, 6, 1);
            var base = BossMoves.plan(family, s, 0, 0, .6, 6, 0, new Random(1), (a, max) -> max, (x, z) -> true);
            assertEquals(base, plan(family, s, 0));
            assertEquals(plan(family, lethal, 0), plan(family, lethal, 2));
        }
    }

    @Test
    void sweptHalfAndCentreJetOpenForTheSecondBeat() {
        var sweep = plan(Family.SWEEP, skill(76, 2, 1), 1);
        assertTrue(hit(sweep, 0, 4, -1));
        assertFalse(hit(sweep, .8, 4, -1));
        assertTrue(hit(sweep, .8, 4, 1));
        var breath = plan(Family.BREATH, skill(10, 2, 1), 1);
        assertTrue(hit(breath, 0, 4, 0));
        assertFalse(hit(breath, 0, 4, 1.5));
        assertFalse(hit(breath, .85, 4, 0));
        assertTrue(hit(breath, .85, 4, 1.5));
        assertEquals(1, breath.cap());
    }

    @Test
    void clippedSecondThrustStopsAndGrabHasAReachableBlindSide() {
        var thrust = BossMoves.plan(Family.THRUST, skill(117, 1, 1), 0, 0, .6, 6, 0, new Random(1),
                (a, max) -> a == 0 ? max : 2, (x, z) -> true, 1);
        assertEquals(2, thrust.parts().getLast().zone().radius());
        var grab = plan(Family.GRAB, skill(210, 1, 1), 1);
        assertTrue(hit(grab, 0, 6, 0));
        assertFalse(hit(grab, .95, 6, 0));
        assertTrue(hit(grab, .95, 2, -1));
        assertFalse(hit(grab, .95, 2, 1));
    }

    @Test
    void rainLeavesARetreatLaneAndVolleyClosesFromBothEdges() {
        var rain = plan(Family.RAIN, skill(29, 6, 1), 1);
        assertTrue(hit(rain, 0, 6, 0));
        assertFalse(rain.parts().stream().anyMatch(q -> q.zone().contains(8.5, 0, .225)));
        var volley = plan(Family.VOLLEY, skill(24, 1, 3), 1);
        assertFalse(hit(volley, 0, 6, 0));
        assertTrue(hit(volley, 1.2, 6, 0));
        assertEquals(3, volley.cap());
    }

    @Test
    void twoBeatsOfTheStarCannotDoubleDamage() {
        var star = plan(Family.STAR_SPIN, skill(144, 5, 2), 1);
        assertTrue(hit(star, 0, 6, 0));
        assertFalse(hit(star, .9, 6, 0));
        assertFalse(star.canHit(1, false));
        assertEquals(1, star.damageHits());
    }

    @Test
    void novaLeavesTheInnerDiscAndQuakeLetsThePlayerStepBackIntoIt() {
        var nova = plan(Family.NOVA, skill(143, 2, 1), 1);
        assertFalse(hit(nova, 0, 2, 0));
        assertTrue(hit(nova, 0, 6, 0));
        for (int i = 0; i < 360; i++) {
            double a = Math.toRadians(i);
            assertFalse(hit(nova, 0, 8.5 * Math.cos(a), 8.5 * Math.sin(a)));
        }
        var quake = plan(Family.QUAKE, skill(297, 2, 1), 1);
        assertTrue(hit(quake, 0, 3, 0));
        assertFalse(hit(quake, 1.05, 3, 0));
        assertTrue(hit(quake, 1.05, 6, 0));
        assertEquals(1, quake.cap());
    }

    @Test
    void latticeOrientsItsExitAlongANarrowHallAndNeverAcrossAnInteriorGap() {
        for (var id : new int[]{531, 748, 776, 898, 942}) {
            var lattice = BossMoves.plan(Family.LATTICE, skill(id, 2, 2), 0, 0, .6, 6, 0, new Random(2000006),
                    (a, max) -> max, (x, z) -> Math.abs(z) <= .15 && x >= 5.5, 1);
            assertTrue(hit(lattice, 0, 6, 0));
            assertFalse(hit(lattice, 0, 7.5, 0));
            assertFalse(hit(lattice, .9, 7.5, 0));
            var trapped = BossMoves.plan(Family.LATTICE, skill(id, 2, 2), 0, 0, .6, 6, 0, new Random(2000006),
                    (a, max) -> max, (x, z) -> Math.abs(Math.hypot(x - 6, z) - .75) > .1, 1);
            assertFalse(hit(trapped, 0, 6, 0));
            assertFalse(hit(trapped, .9, 6, 0));
        }
    }

    @Test
    void lanceCutsThreeDifferentChordsAndSkipsInvalidOrigins() {
        var lance = plan(Family.BLINK_CHAIN, skill(939, 1, 1), 1);
        assertEquals(3, lance.parts().stream().map(q -> q.zone().aim()).distinct().count());
        assertTrue(lance.parts().stream().allMatch(q -> q.zone().contains(6, 0, .225)));
        var hall = BossMoves.plan(Family.BLINK_CHAIN, skill(939, 1, 1), 0, 0, .6, 6, 0, new Random(1),
                (a, max) -> max, (x, z) -> Math.abs(z) <= .15 && x >= 3, 1);
        assertEquals(1, hall.parts().size());
        assertEquals(3, hall.parts().getFirst().zone().x());
        assertEquals(1, hall.cap());
    }

    @Test
    void movingWaveLeavesTheWaterBehindItSafeAndStopsAtTheWall() {
        var wave = BossMoves.plan(Family.WAVE, skill(239, 2, 1), 0, 0, .6, 6, 0, new Random(1),
                (a, max) -> 8, (x, z) -> true, 1);
        assertTrue(hit(wave, 0, 2, 0));
        assertFalse(hit(wave, .6, 2, 0));
        assertTrue(hit(wave, .6, 6, 0));
        assertFalse(hit(wave, .6, 8.5, 0));
        assertFalse(wave.canHit(1, false));
    }

    @Test
    void harvestHasSixReadablePassesAndWalkableShelterInAGallery() {
        var harvest = BossMoves.plan(Family.STRIPES, skill(346, 2, 6), 0, 0, .6, 6, 0, new Random(1),
                (a, max) -> max, (x, z) -> Math.abs(z) < .15 && x >= 5.9, 1);
        assertEquals(3, harvest.cap());
        assertEquals(6, harvest.parts().stream().map(BossMoves.Part::at).distinct().count());
        for (int i = 0; i < 6; i++) {
            double time = i * 1.2;
            assertEquals(24L * i, Math.round(time * 20));
            assertFalse(hit(harvest, time, i % 2 == 0 ? 7.5 : 6, 0));
            assertTrue(hit(harvest, time, i % 2 == 0 ? 6 : 7.5, 0));
        }
    }

    @Test
    void roarLeavesBothFlanksAndCleaveLeavesTheOuterArc() {
        var roar = plan(Family.ROAR, skill(312, 2, 1), 1);
        assertTrue(hit(roar, 0, 3, 0));
        assertTrue(hit(roar, 1, -3, 0));
        for (double side : new double[]{-3, 3}) {
            assertFalse(hit(roar, 0, 0, side));
            assertFalse(hit(roar, 1, 0, side));
        }
        var cleave = plan(Family.EXECUTE, skill(55, 1, 1), 1);
        assertTrue(hit(cleave, 0, 5, 0));
        assertFalse(hit(cleave, .95, 5, 0));
        assertTrue(hit(cleave, .95, 2, 0));
    }
}
