package dev.bs2mc.combat;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.bs2mc.combat.BossMoves.Family;
import dev.bs2mc.data.SkillData;
import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.Test;

class BossReachTest {
    @Test
    void directSwingsCannotBeginBehindCover() {
        for (var family : List.of(Family.SWEEP, Family.BREATH, Family.EXECUTE, Family.SPIN, Family.QUAKE, Family.ROAR)) {
            assertTrue(BossMoves.fits(family, 2, .6, false), "legacy " + family);
            assertFalse(BossMoves.fitsArena(family, 2, .6, .225, false), family.toString());
            assertTrue(BossMoves.fitsArena(family, 2, .6, .225, true), family.toString());
        }
    }

    @Test
    void coverAtReleaseAppliesToDirectContactsAndTravellingWaves() {
        for (var family : List.of(Family.SWEEP, Family.BREATH, Family.EXECUTE, Family.SPIN,
                Family.THRUST, Family.GRAB, Family.STAR_SPIN, Family.VOLLEY, Family.QUAKE, Family.ROAR, Family.WAVE, Family.FISSURE)) assertTrue(BossMoves.requiresSight(family));
        // Landing a ground effect, or already at the end of a dash, is not a fresh shot from the enemy.
        for (var family : List.of(Family.CHARGE, Family.BLINK_CHAIN, Family.LEAP, Family.CROSS,
                Family.LATTICE, Family.RAIN, Family.FIELD)) assertFalse(BossMoves.requiresSight(family));
        assertFalse(BossMoves.fitsArena(Family.RAIN, 3, .6, .225, false)); // original requirement at commit
        assertFalse(BossMoves.fitsArena(Family.QUAKE, 3, .6, .225, false));
    }

    @Test
    void stationaryDiscsUseTheSameEdgeAsTheActualHitIncludingTargetRadius() {
        var spin = new SkillData(381, "", 1, "a.atk * 3 - b.def * 1", 20, 1, 5, 0, 1, "");
        var nova = new SkillData(143, "", 1, "500 + a.mat * 4 - b.mdf * 2", 20, 2, 2, 0, 1, "");
        for (var skill : List.of(spin, nova)) {
            var family = BossMoves.family(skill);
            double d = family == Family.SPIN ? 6 : 11;
            for (double body : new double[]{.4, .6, 1.2}) {
                var plan = BossMoves.plan(family, skill, 0, 0, body, d, 0, new Random(1),
                        (angle, max) -> max, (x, z) -> true);
                var zone = plan.parts().getFirst().zone();
                assertTrue(BossMoves.fits(family, d, body, true));
                assertFalse(zone.contains(d, 0, .225));
                assertFalse(BossMoves.fitsArena(family, d, body, .225, true));
                double edge = zone.radius() + .225;
                for (double distance : new double[]{edge - .01, edge, edge + .01}) {
                    assertEquals(zone.contains(distance, 0, .225),
                            BossMoves.fitsArena(family, distance, body, .225, true));
                }
            }
        }
    }
}
