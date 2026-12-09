package dev.bs2mc.combat;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class AttackZoneTest {
    @Test
    void sectorReachesFarButNarrow() {
        AttackZone z = AttackZone.sector(0, 0, 0, 8, 0.5);            // towards +x, 8 blocks, ±0.5 rad
        assertTrue(z.contains(7, 0, 0.3));
        assertTrue(z.contains(5, 2, 0.3));                            // atan(2/5) = 0.38 rad
        assertFalse(z.contains(2, 3, 0.3));                           // 0.98 rad: stepped aside
        assertFalse(z.contains(-2, 0, 0.3));                          // behind
        assertFalse(z.contains(9, 0, 0.3));                           // backed out of reach
        assertTrue(z.contains(8.2, 0, 0.3));                          // the body's edge still in
        assertTrue(z.contains(0.1, 0.1, 0.3));                        // on top of the enemy
    }

    @Test
    void circleAndLine() {
        AttackZone c = AttackZone.circle(10, 10, 3);
        assertTrue(c.contains(12, 12, 0.3));
        assertFalse(c.contains(13, 13, 0.3));
        AttackZone l = AttackZone.line(0, 0, Math.PI / 2, 20, 2);       // towards +z, 2 wide
        assertTrue(l.contains(0.5, 15, 0.3));
        assertFalse(l.contains(2, 15, 0.3));
        assertFalse(l.contains(0, 21, 0.3));
        assertFalse(l.contains(0, -2, 0.3));
    }

    @Test
    void angleDiffWraps() {
        assertEquals(-0.2, AttackZone.angleDiff(Math.PI - 0.1, -Math.PI + 0.1), 1e-9);
        assertEquals(0.3, AttackZone.angleDiff(0.3, 0), 1e-9);
    }
}
