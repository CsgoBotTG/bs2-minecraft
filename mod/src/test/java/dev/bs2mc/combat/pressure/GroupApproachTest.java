package dev.bs2mc.combat.pressure;

import static org.junit.jupiter.api.Assertions.*;

import dev.bs2mc.combat.pressure.GroupApproach.Member;
import dev.bs2mc.combat.pressure.GroupApproach.Pursuit;
import java.util.List;
import org.junit.jupiter.api.Test;

class GroupApproachTest {
    @Test
    void fiveApproachingFromOneSideKeepTheFrontAndFillFourDistinctSlots() {
        var group = List.of(new Member(4, 6, 0), new Member(3, 6, 0), new Member(2, 6, 0),
                new Member(1, 6, 0), new Member(5, 6, 0));
        assertNull(GroupApproach.flank(group.get(3), group, 3));
        var slots = group.stream().filter(m -> m.id() != 1).map(m -> GroupApproach.flank(m, group, 3)).toList();
        assertEquals(4, slots.stream().distinct().count());
        for (var s : slots) {
            assertTrue(Math.hypot(s.x(), s.z()) < 3);
            assertTrue(Math.abs(s.z()) > 1.5);
        }
        assertEquals(2, slots.stream().filter(s -> s.z() < 0).count());
        assertEquals(slots.getFirst(), GroupApproach.flank(group.getFirst(), group.reversed(), 3));
    }

    @Test
    void noCrossingFromBehindOrInventingAFlankWhenAlone() {
        var follower = new Member(2, 0, -4);
        assertNull(GroupApproach.flank(follower, List.of(), 3));
        assertNull(GroupApproach.flank(follower, List.of(new Member(1, 0, 5)), 3));
        assertNull(GroupApproach.flank(follower, List.of(new Member(1, 0, 0)), 3));
    }

    @Test
    void onlySustainedRetreatBuildsSpeedAndNeverUpToASprint() {
        var run = new Pursuit();
        double normal = Math.sqrt(1.6), base = Math.sqrt((1.25 + 12.0 / 70) * 4 / 3 / 44);
        double speed = normal;
        for (int i = 0; i <= 80; i++) {
            speed = run.speed(i, 1, 0.33 * i, 4, 6, 0, base, normal, 1.6);
            if (i <= 8) assertEquals(normal, speed);
        }
        double walk = Math.pow(base * speed, 2) / (0.098 * 1.6);
        assertTrue(walk > 1 && walk <= 1.120001);
        for (int i = 81; i <= 87; i++) speed = run.speed(i, 1, 26.4, 4, 6, 0, base, normal, 1.6);
        assertEquals(normal, speed);
    }

    @Test
    void strafingAndFastEnemiesDoNotAccelerateAndChangingTargetResetsTheRun() {
        var run = new Pursuit();
        for (int i = 0; i < 40; i++) assertEquals(1.4, run.speed(i, 2, i * .3, 0, 0, -5, .2, 1.4, 1.6));
        for (int i = 40; i < 80; i++) assertEquals(1.4, run.speed(i, 2, i * .3, 0, 5, 0, .35, 1.4, 1.6));
        assertTrue(run.speed(80, 2, 24, 0, 5, 0, .2, 1.4, 1.6) > 1.4);
        assertEquals(1.4, run.speed(81, 3, 24.3, 0, 5, 0, .2, 1.4, 1.6));
        assertEquals(1.4, run.speed(99, 3, 25, 0, 5, 0, .2, 1.4, 1.6));
    }

    @Test
    void obstructedShooterCanTryEitherSideWithoutGivingUpGroundOrCrossingThePlayer() {
        var self = new Member(4, 6, 8);
        var left = GroupApproach.firingPosition(self, false);
        var right = GroupApproach.firingPosition(self, true);
        assertEquals(9.5, Math.hypot(left.x(), left.z()), 1e-6);
        assertEquals(9.5, Math.hypot(right.x(), right.z()), 1e-6);
        assertEquals(4.5, Math.hypot(left.x() - right.x(), left.z() - right.z()), 1e-6);
        assertNull(GroupApproach.firingPosition(new Member(1, 1, 2), false));
    }

    @Test
    void aPairCanUseTheOnlyOpenSideOfABridge() {
        var group = List.of(new Member(1, 5, 0));
        var self = new Member(2, 6, 0);
        var primary = GroupApproach.flank(self, group, 3);
        var alternate = GroupApproach.flank(self, group, 3, true);
        assertEquals(primary.x(), alternate.x());
        assertEquals(primary.z(), -alternate.z());
    }

    @Test
    void aCrowdedShooterGetsOnlyAShortDiagonalStep() {
        var member = new Member(12, 0, -3);
        var right = GroupApproach.withdraw(member, false);
        var left = GroupApproach.withdraw(member, true);
        assertEquals(1.4, right.x(), .001);
        assertEquals(-right.x(), left.x(), .001);
        assertEquals(-4.8, right.z(), .001);
        assertTrue(Math.hypot(right.x(), right.z() + 3) < 2.3);
        assertNull(GroupApproach.withdraw(new Member(12, 0, 0), false));
        assertNull(GroupApproach.withdraw(new Member(12, 0, 3.6), false));
    }
}
