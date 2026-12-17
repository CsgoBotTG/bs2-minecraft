package dev.bs2mc.client;

import static org.junit.jupiter.api.Assertions.*;

import dev.bs2mc.combat.TelegraphData;
import org.junit.jupiter.api.Test;

class ThreatHudTest {
    @Test void narrowWindowWarnsAboutAFlankingEnemySooner() {
        assertTrue(ThreatHud.horizontalHalfAngle(70, 320, 240) < 47);
        assertTrue(ThreatHud.horizontalHalfAngle(70, 854, 480) > 47);
        assertEquals(35, ThreatHud.horizontalHalfAngle(70, 400, 400), 0.001);
    }

    private static ThreatHud.Warning due(long tick) {
        return new ThreatHud.Warning(new TelegraphData(2, 0, 0, 0, 0, 4, 0, 0, 0, 1, tick), 1, false);
    }

    @Test void twoSimultaneousAttackersTakePriorityOverLaterHits() {
        var warnings = new ThreatHud.Warnings();
        var a = due(10);
        var b = due(10);
        warnings.add(due(30));
        warnings.add(a);
        warnings.add(due(20));
        warnings.add(b);
        warnings.add(due(11));
        assertSame(a, warnings.first);
        assertSame(b, warnings.second);
    }
}
