package dev.bs2mc.combat.pressure;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class OrbitCutTest {
    @Test void bothDirectionsCutTheChordWithoutRunningPastTheRing() {
        for (int sign : new int[]{-1, 1}) {
            OrbitCut cut = new OrbitCut();
            for (int t = 0; t <= 12; t++) {
                double a = sign * t * .06;
                double x = 5 * Math.cos(a), z = 5 * Math.sin(a);
                var slot = cut.observe(t, 1, x, z, x, z);
                if (t < 3) { assertNull(slot); continue; }
                assertNotNull(slot);
                assertEquals(5, Math.hypot(x + slot.x(), z + slot.z()), 1e-8);
                assertTrue(sign * (x * slot.z() - z * slot.x()) > 0);
                assertTrue(Math.hypot(x + slot.x() - 5 * Math.cos(a + sign * .42),
                        z + slot.z() - 5 * Math.sin(a + sign * .42)) < .01);
            }
        }
    }

    @Test void reversalLostSightNewTargetAndDashCancelImmediately() {
        for (int reason = 0; reason < 5; reason++) {
            var cut = new OrbitCut();
            for (int i = 0; i < 3; i++) assertNull(cut.observe(i, 1, 4, i * .2, 4, i * .2));
            assertNotNull(cut.observe(3, 1, 4, .6, 4, .6));
            if (reason == 4) cut.reset();
            double z = reason == 0 ? .4 : reason == 1 ? 2 : .8;
            assertNull(cut.observe(reason == 2 ? 5 : 4, reason == 3 ? 2 : 1, 4, z, 4, z));
        }
    }

    @Test void aStraightRetreatOrTinyStrafeDoesNotDivertTheDirectChase() {
        var cut = new OrbitCut();
        for (int i = 0; i < 30; i++) {
            double x = 3 + .2 * i;
            assertNull(cut.observe(i, 1, x, .03 * i, x, .03 * i));
        }
    }
}
