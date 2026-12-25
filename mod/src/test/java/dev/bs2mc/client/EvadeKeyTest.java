package dev.bs2mc.client;

import static org.junit.jupiter.api.Assertions.*;

import dev.bs2mc.combat.PlayerCombat;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

class EvadeKeyTest {
    @Test void delayedFloorOnlyHoldsTheTransferPoint() {
        var feet = new Vec3(25, 64, 27);
        var landing = new EvadeKey.Landing(feet, 10);
        assertTrue(landing.waiting(feet, 10));
        assertTrue(landing.waiting(feet.add(0, -0.08, 0), 89));
        assertFalse(landing.waiting(feet, 190));
        assertFalse(landing.waiting(feet, 0));
        assertFalse(landing.waiting(feet.add(0.5, 0, 0), 11));
        assertFalse(landing.waiting(feet.add(0, -1, 0), 11));
    }

    @Test void transferCancelsOnlyRemainingImpulsesAndKeepsCooldown() {
        var walk = new Vec3(0.1, -0.07, 0.2);
        for (int elapsed = 0; elapsed <= 4; elapsed++) {
            var dash = new EvadeKey.Dash();
            dash.start(100, 1, -1);
            for (int i = 0; i < elapsed; i++) {
                Vec3 velocity = dash.step(walk, true, false);
                assertEquals(0.95, velocity.horizontalDistance(), 1e-9);
                assertEquals(-velocity.x, velocity.z);
                assertEquals(walk.y, velocity.y);
            }
            dash.cancel();
            assertSame(Vec3.ZERO, dash.step(Vec3.ZERO, true, false));
            assertSame(walk, dash.step(walk, true, false));
            assertFalse(dash.ready(100 + PlayerCombat.EVADE_COOLDOWN - 1));
            assertTrue(dash.ready(100 + PlayerCombat.EVADE_COOLDOWN));
        }
    }

    @Test void withoutArrivalAllFourTicksRemain() {
        var dash = new EvadeKey.Dash();
        dash.start(100, 0, 1);
        for (int i = 0; i < 4; i++) assertEquals(new Vec3(0, 0, 0.95), dash.step(Vec3.ZERO, true, false));
        assertSame(Vec3.ZERO, dash.step(Vec3.ZERO, true, false));
    }

    @Test void fallingFromAStairEndsThrustButKeepsGravityAndStrafing() {
        var dash = new EvadeKey.Dash();
        dash.start(1, 0, 1);
        assertEquals(0.95, dash.step(Vec3.ZERO, true, false).z);
        assertEquals(0.95, dash.step(new Vec3(0, 0.2, 0.8), false, false).z);
        var fall = new Vec3(0.08, -0.0784, 0.86);
        var trimmed = dash.step(fall, false, false);
        assertEquals(0.22, trimmed.z, 1e-8);
        assertEquals(fall.x, trimmed.x);
        assertEquals(fall.y, trimmed.y);
        assertFalse(dash.active());
        assertSame(fall, dash.step(fall, false, false));
    }

    @Test void glancingImpactNeverRestoresOrReversesTheBlockedAxis() {
        var dash = new EvadeKey.Dash();
        dash.start(1, 1, 1);
        dash.step(Vec3.ZERO, true, false);
        var next = dash.step(new Vec3(0, -0.2, 0.64), false, true);
        assertEquals(0, next.x);
        assertEquals(-0.2, next.y);
        assertEquals(0.22, next.z, 1e-8);
        assertFalse(dash.active());
    }

    @Test void airborneTailKeepsFallingAndSidewaysMotionWithoutAnotherDash() {
        var dash = new EvadeKey.Dash();
        dash.start(1, -1, 0);
        for (int i = 0; i < 4; i++) dash.step(Vec3.ZERO, true, false);
        assertTrue(dash.active());
        var velocity = new Vec3(-0.865, -0.2, 0.07);
        assertEquals(-0.22, dash.step(velocity, true, false).x, 1e-8);
        assertFalse(dash.active());
        assertSame(velocity, dash.step(velocity, true, false));
        dash.start(30, 0, 1);
        for (int i = 0; i < 4; i++) dash.step(Vec3.ZERO, true, false);
        var reverse = new Vec3(-0.05, -0.25, -0.5);
        assertSame(reverse, dash.step(reverse, true, false));
        dash.reset();
        assertTrue(dash.ready(0));
    }
}
