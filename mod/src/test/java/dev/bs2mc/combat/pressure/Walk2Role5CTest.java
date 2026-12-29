package dev.bs2mc.combat.pressure;

import dev.bs2mc.combat.BossMoves;
import dev.bs2mc.combat.Moves;
import dev.bs2mc.combat.boss.patterns.BossCadence;
import dev.bs2mc.data.EnemyData;
import dev.bs2mc.combat.boss.decision.ArenaBoundary;
import dev.bs2mc.data.GameFiles;
import dev.bs2mc.data.SkillData;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Random;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class Walk2Role5CTest {
    @Test void fogChecksTheCurrentSideAsWellAsMembership() {
        assertTrue(ArenaBoundary.contact(0, false, 40, 0));
        assertFalse(ArenaBoundary.contact(20, false, 18, 0));
        assertTrue(ArenaBoundary.contact(20, true, -19.39, 0));
        assertFalse(ArenaBoundary.contact(20, true, 0, 19.4));
        assertFalse(ArenaBoundary.contact(20, true, 14, -14));
        assertTrue(ArenaBoundary.contact(20, true, -12, 12));
    }

    @Test void nextAttackerMustRespectAResolvedContactAndAnOngoingChain() {
        var previous = new RecentContacts();
        previous.record(3, 100, 15);
        long first = previous.earliest(3, 113, 15);
        assertEquals(115, first);
        assertEquals(113, previous.earliest(4, 113, 15));
        assertEquals(124, PairedTempo.wave(0, 101, first, 124, 7, 15));
        assertEquals(125, PairedTempo.wave(1, 100, 108, 125, 7, 15));
        assertEquals(135, PairedTempo.wave(1, 100, 130, 120, 7, 15));
    }

    @Test void mixedWavesNeverShortenTheNewWarningOrMissBothEvadeWindows() {
        for (int step = 0; step <= 5; step++) {
            for (int next = 8; next <= 45; next++) {
                for (int committed = 0; committed <= 60; committed++) {
                    long due = PairedTempo.wave(step, 0, next, committed, 7, 15);
                    assertTrue(due >= next);
                    long gap = Math.abs(due - committed);
                    assertTrue(gap < 7 || gap >= 15);
                }
            }
        }
    }

    @Test void grabsAndThrustsCutAnOrbitButLeaveTheReversalOpen() throws Exception {
        var root = Path.of(System.getProperty("bs2mc.gameDir", ""));
        org.junit.jupiter.api.Assumptions.assumeTrue(Files.isDirectory(root.resolve("Data")));
        var skills = SkillData.loadAll(GameFiles.open(root, null));
        for (int direction : new int[]{-1, 1}) {
            var orbit = new OrbitCut();
            double rate = direction * Math.PI / 100;
            for (int tick = 0; tick <= 400; tick++) {
                double angle = tick * rate;
                double x = 6 * Math.cos(angle), z = 6 * Math.sin(angle);
                var lead = orbit.lead(tick, 1, x, z, x, z);
                if (tick < 6) {
                    assertNull(lead);
                    continue;
                }
                assertNotNull(lead);
                if (tick % 20 != 0) continue;
                for (int id : new int[]{210, 269, 279, 772}) {
                    var skill = skills.get(id);
                    var family = BossMoves.family(skill);
                    assertTrue(family == BossMoves.Family.GRAB || family == BossMoves.Family.THRUST);
                    var plan = BossMoves.plan(family, skill, 0, 0, .6, .75 * (x + lead.x()), .75 * (z + lead.z()),
                            new Random(0), (a, max) -> max, (px, pz) -> true);
                    var lane = plan.parts().getFirst().zone();
                    double continued = angle + rate * Math.round(plan.windup() * 20);
                    assertTrue(lane.contains(4.5 * Math.cos(continued), 4.5 * Math.sin(continued), .225), id + " " + plan + " angle=" + continued);
                    assertFalse(lane.contains(.75 * x, .75 * z, .225));
                    assertFalse(lane.contains(4.5 * Math.cos(2 * angle - continued), 4.5 * Math.sin(2 * angle - continued), .225));
                }
            }
            assertNull(orbit.lead(401, 1, 6, -direction * .2, 6, -direction * .2));
            assertNull(orbit.lead(402, 2, 6, -direction * .4, 6, -direction * .4));
        }
    }

    @Test void dinahDoubleCrushGetsTwoHeavyWarningsInBothForms() throws Exception {
        var root = Path.of(System.getProperty("bs2mc.gameDir", ""));
        org.junit.jupiter.api.Assumptions.assumeTrue(Files.isDirectory(root.resolve("Data")));
        var game = GameFiles.open(root, null);
        var enemies = EnemyData.loadAll(game);
        var skill = SkillData.loadAll(game).get(522);
        var plan = Moves.plan(skill, Moves.style(skill), true, .7);
        assertEquals(2, plan.hits());
        assertTrue(plan.heavy());
        assertFalse(plan.blockable());
        assertEquals(0, BossMoves.flurryLength(skill, plan));
        assertEquals(1.5, Moves.recoverTime(plan));
        for (int id : new int[]{268, 269}) {
            assertTrue(enemies.get(id).actions().stream().anyMatch(a -> a.skillId() == 522
                    && a.conditionType() == 1 && a.param1() == 6 && a.param2() == 6));
            assertTrue(BossCadence.series(id, skill, plan));
            assertFalse(BossCadence.series(id, skill, plan.asExecution()));
            assertFalse(BossCadence.series(id, Moves.PLAIN_ATTACK, plan));
        }
        assertFalse(BossCadence.series(185, skill, plan));
    }
}
