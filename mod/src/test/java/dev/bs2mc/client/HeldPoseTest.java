package dev.bs2mc.client;

import static org.junit.jupiter.api.Assertions.*;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

class HeldPoseTest {
    private static final HeldIcon ICON = HeldIcon.read(1, 48, 24, (x, y) -> -1);

    @Test void slotAndArtworkChooseTheGrip() {
        for (int gun : new int[]{633, 634, 655, 706, 707})
            assertEquals(HeldPose.GUN, HeldPose.of(gun, false, false));
        for (int shield : new int[]{497, 505, 556})
            assertEquals(HeldPose.SHIELD, HeldPose.of(shield, false, false));
        assertEquals(HeldPose.CONSUMABLE, HeldPose.of(706, true, false));
        assertEquals(HeldPose.BOW, HeldPose.of(428, true, true));
        assertEquals(HeldPose.FIST, HeldPose.of(407, true, true));
        assertEquals(HeldPose.BLADE, HeldPose.of(285, true, true));
        assertEquals(HeldPose.POLE, HeldPose.of(413, true, true));
    }

    @Test void theFistStaysOnTheHiltThroughoutTheSwingForBothSkinWidths() {
        for (int side : new int[]{-1, 1}) for (boolean slim : new boolean[]{false, true})
            for (float swing : new float[]{0, .4F, 1}) {
                var pose = new PoseStack();
                HeldItemView.grip(pose, side, swing, .6F, .2F, 0, HeldPose.BLADE, false);
                pose.pushPose();
                HeldItemView.arm(pose, side, slim);
                // PlayerModel's shoulder and AvatarRenderer's hand roll.
                pose.translate(-side * 5F / 16F, 2F / 16F, 0);
                pose.mulPose(Axis.ZP.rotation(side * .1F));
                var fist = new Vector3f(-side * (slim ? .5F : 1F), 8, 0).div(16);
                pose.last().pose().transformPosition(fist);
                pose.popPose();
                HeldPose.BLADE.first(pose, side, swing, 0, false, ICON);
                assertEquals(0, fist.distance(pose.last().pose().transformPosition(new Vector3f())), 1e-5);
            }
    }

    @Test void bothBarrelsAndArrowsPointForwardAndKeepTheirGripsInPlace() {
        for (var role : new HeldPose[]{HeldPose.BOW, HeldPose.GUN}) for (int side : new int[]{-1, 1}) {
            var pose = new PoseStack();
            role.first(pose, side, 0, 0, false, ICON);
            var view = pose.last().pose();
            assertTrue(view.transformDirection(new Vector3f(-1, 0, 0)).normalize().z < -.8F);
            assertEquals(0, view.transformPosition(new Vector3f()).length(), 1e-5);
            pose.setIdentity();
            pose.mulPose(Axis.XP.rotationDegrees(18)); // ITEM arm lift
            role.third(pose, side, false, ICON);
            assertTrue(view.transformDirection(new Vector3f(-1, 0, 0)).normalize().y > .9F);
            assertEquals(0, view.transformPosition(new Vector3f()).length(), 1e-5);
        }
    }

    @Test void raisedShieldMovesAheadAndInwardWithoutCoveringTheReticle() {
        for (int side : new int[]{-1, 1}) {
            var rest = shield(side, 0, 0);
            var raised = shield(side, 1, 0);
            assertTrue(raised.y > rest.y && raised.z < rest.z);
            assertTrue(side * raised.x < side * rest.x);
            assertTrue(side * shield(side, 1, -side * 12).x > .04F);
        }
    }

    private Vector3f shield(int side, float guard, int x) {
        var pose = new PoseStack();
        HeldItemView.grip(pose, side, 0, 0, 0, guard, HeldPose.SHIELD, true);
        HeldPose.SHIELD.first(pose, side, 0, guard, true, ICON);
        return pose.last().pose().transformPosition(new Vector3f(x, 0, 0));
    }
}
