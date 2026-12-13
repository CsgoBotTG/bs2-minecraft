package dev.bs2mc.dev;

import static org.junit.jupiter.api.Assertions.*;

import dev.bs2mc.combat.AttackZone;
import dev.bs2mc.combat.TelegraphData;
import org.junit.jupiter.api.Test;

class DevShotDuelTest {
    private static boolean guard(AttackZone zone, long tick, double x, double z) {
        var area = new TelegraphData(zone.shape().ordinal() + 1, zone.x(), zone.z(), 0, zone.aim(),
                zone.radius(), zone.half(), zone.width(), 0, 20, 40);
        return DevShotDuel.imminent(area, tick, x, z, 0.3);
    }

    @Test void guardOnlyAtTheEndOfTheWarning() {
        var zone = AttackZone.circle(4, 5, 2);
        assertFalse(guard(zone, 35, 4, 5));
        assertTrue(guard(zone, 36, 4, 5));
        assertTrue(guard(zone, 40, 4, 5));
        assertFalse(guard(zone, 41, 4, 5));
        assertFalse(DevShotDuel.imminent(TelegraphData.NONE, 0, 0, 0, 0.3));
    }

    @Test void movementOutsideTheZonePreservesTheAttackWindow() {
        var arc = AttackZone.sector(0, 0, 0, 4, Math.PI / 6);
        assertTrue(guard(arc, 38, 3, 0));
        assertFalse(guard(arc, 38, -3, 0));
        var line = AttackZone.line(0, 0, 0, 6, 2);
        assertTrue(guard(line, 38, 3, 1.25));
        assertFalse(guard(line, 38, 3, 1.5));
        assertFalse(guard(AttackZone.circle(4, 5, 2), 39, 0, 0));
    }
}
