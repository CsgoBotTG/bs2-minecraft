package dev.bs2mc.entity;

import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class PatrolNavigationTest {
    @Test void wideMembersAimDownTheCentreOfATwoBlockLaneInEitherDirection() {
        // E43 in the forest and E34 in the cathedral both occupy two columns.
        for (float width : new float[] {1F, 1.294F, 1.8F}) {
            for (int x : new int[] {-7, 0, 7}) {
                var middle = new Vec3(x, 12, -3);
                var node = new BlockPos(x - 1, 12, -4);
                assertEquals(node, PatrolNavigation.nodeAt(middle, width));
                assertEquals(node, PatrolNavigation.nodeAt(middle.add(-0.49, 0, 0.49), width));
                assertEquals(node.east(), PatrolNavigation.nodeAt(middle.add(0.51, 0, 0), width));
                assertEquals(node.west(), PatrolNavigation.nodeAt(middle.add(-0.51, 0, 0), width));
            }
        }
    }

    @Test void aNarrowSahaginKeepsTheSingleBlockGrid() {
        var target = new Vec3(-0.25, 30, 2.15);
        assertEquals(BlockPos.containing(target), PatrolNavigation.nodeAt(target, 0.91F));
    }

    @Test void queenslandStairsLiftTheLeadingEdgeOfAWidePieceOnlyOnAscent() {
        assertEquals(9, PatrolNavigation.wideGroundY(8, 9, 8, 0.6F));
        assertEquals(8, PatrolNavigation.wideGroundY(9, 9, 8, 0.6F));
        assertEquals(7, PatrolNavigation.wideGroundY(9, 8, 7, 0.6F));
        assertEquals(8.5, PatrolNavigation.wideGroundY(8, 9, 8.5, 0.6F));
    }

    @Test void aBishopPressedSidewaysCanClimbWhenItsCornerReachesTheNextRiser() {
        var feet = new Vec3(0.061, 5, 6.487);
        var step = new Vec3(0.5, 6, 5.5);
        assertTrue(PatrolNavigation.againstRiser(feet, step, 0.974F, 0.6F));
        assertFalse(PatrolNavigation.againstRiser(feet.add(0, 0, 0.1), step, 0.974F, 0.6F));
        assertFalse(PatrolNavigation.againstRiser(feet, step.add(0, -1, 0), 0.974F, 0.6F));
        assertFalse(PatrolNavigation.againstRiser(feet, step.add(0, 1, 0), 0.974F, 0.6F));
        assertFalse(PatrolNavigation.againstRiser(feet, step, 1.2F, 0.6F));
    }

    @Test void temporaryObstructionAllowsAnotherPathButASealedRouteHasABudget() {
        var home = new Vec3(3, 8, 8);
        var post = new PatrolNavigation.Post(home);
        var blocked = home.add(5, 0, 0);
        assertFalse(post.ready(blocked, 0));
        post.leave();
        assertTrue(post.ready(blocked, 1));
        post.finishedPath(30);
        assertFalse(post.ready(blocked, 49));
        assertTrue(post.ready(blocked, 50));
        for (int age = 50; age < 300 && post.ready(blocked, age); age += 20) post.finishedPath(age);
        assertFalse(post.ready(blocked, 1000));
        post.leave();
        assertTrue(post.ready(blocked, 1001));
        assertFalse(post.ready(home.add(0.4, 0, 0), 1002));
        assertFalse(post.ready(blocked, 1003));
    }

    @Test void aNewChaseImmediatelyRearmsOnlyItsOwnReturn() {
        var a = new PatrolNavigation.Post(new Vec3(3, 8, 8));
        var b = new PatrolNavigation.Post(new Vec3(3, 8, 10));
        a.leave();
        b.leave();
        a.finishedPath(30);
        b.finishedPath(30);
        a.leave();
        assertTrue(a.ready(Vec3.ZERO, 31));
        assertFalse(b.ready(Vec3.ZERO, 31));
        assertEquals(new BlockPos(2, 8, 7), a.destination(1.3F));
        assertEquals(new BlockPos(2, 8, 9), b.destination(1.3F));
    }

    @Test void onlyAnOccupantOfTheSameFormationSlotCanStopAReturnBesideIt() {
        var home = new Vec3(3, 8, 11);
        var member = new PatrolNavigation.Post(home);
        var other = new PatrolNavigation.Post(new Vec3(3, 8, 11));
        var beside = home.add(0, 0, 1.6);
        member.leave();
        assertTrue(member.ready(beside, 2));
        assertTrue(member.near(beside));
        assertFalse(member.near(home.add(0, 0, 3)));
        assertFalse(member.occupiedBy(member, home));
        assertFalse(member.occupiedBy(new PatrolNavigation.Post(beside), home));
        assertFalse(member.occupiedBy(other, beside));
        assertTrue(member.occupiedBy(other, home.add(0.3, 0, 0)));
        member.arrive();
        member.finishedPath(3);
        assertFalse(member.ready(beside, 33));
    }
}
