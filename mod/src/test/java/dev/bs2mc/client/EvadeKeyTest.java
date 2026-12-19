package dev.bs2mc.client;

import static org.junit.jupiter.api.Assertions.*;

import dev.bs2mc.combat.PlayerCombat;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

class EvadeKeyTest {
    @Test void transferCancelsOnlyRemainingImpulsesAndKeepsCooldown() {
        var walk = new Vec3(0.1, -0.07, 0.2);
        for (int elapsed = 0; elapsed <= 4; elapsed++) {
            var dash = new EvadeKey.Dash();
            dash.start(100, 1, -1);
            for (int i = 0; i < elapsed; i++) {
                Vec3 velocity = dash.step(walk);
                assertEquals(0.95, velocity.horizontalDistance(), 1e-9);
                assertEquals(-velocity.x, velocity.z);
                assertEquals(walk.y, velocity.y);
            }
            dash.cancel();
            assertSame(Vec3.ZERO, dash.step(Vec3.ZERO));
            assertSame(walk, dash.step(walk));
            assertFalse(dash.ready(100 + PlayerCombat.EVADE_COOLDOWN - 1));
            assertTrue(dash.ready(100 + PlayerCombat.EVADE_COOLDOWN));
        }
    }

    @Test void withoutArrivalAllFourTicksRemain() {
        var dash = new EvadeKey.Dash();
        dash.start(100, 0, 1);
        for (int i = 0; i < 4; i++) assertEquals(new Vec3(0, 0, 0.95), dash.step(Vec3.ZERO));
        assertSame(Vec3.ZERO, dash.step(Vec3.ZERO));
    }

    @Test void airborneTailKeepsFallingAndSidewaysMotionWithoutAnotherDash() {
        var dash = new EvadeKey.Dash();
        dash.start(1, -1, 0);
        for (int i = 0; i < 4; i++) dash.step(Vec3.ZERO);
        assertTrue(dash.active());
        var velocity = new Vec3(-0.865, -0.2, 0.07);
        assertEquals(-0.22, dash.step(velocity).x, 1e-8);
        assertFalse(dash.active());
        assertSame(velocity, dash.step(velocity));
        dash.start(30, 0, 1);
        for (int i = 0; i < 4; i++) dash.step(Vec3.ZERO);
        var reverse = new Vec3(-0.05, -0.25, -0.5);
        assertSame(reverse, dash.step(reverse));
        dash.reset();
        assertTrue(dash.ready(0));
    }
}
