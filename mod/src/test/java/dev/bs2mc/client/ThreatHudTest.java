package dev.bs2mc.client;

import static org.junit.jupiter.api.Assertions.*;

import dev.bs2mc.combat.TelegraphData;
import java.util.List;
import net.minecraft.world.phys.AABB;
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

    private static AABB player(double x, double y, double z) {
        return new AABB(x - .3, y, z - .3, x + .3, y + 1.8, z + .3);
    }

    @Test void aWarningFollowsTheWholeBodyOnStairsAndDuringAFall() {
        var area = due(24).area();
        assertTrue(ThreatHud.threatens(area, player(0, .5, 0), 2, false));
        assertFalse(ThreatHud.threatens(area, player(0, 4, 0), 2, false));
        assertTrue(ThreatHud.threatens(area, player(0, 4, 0), 2, true));
        assertTrue(ThreatHud.threatens(area, player(0, -3.5, 0), 2, false));
        assertFalse(ThreatHud.threatens(area, player(0, -4, 0), 2, false));
        assertFalse(ThreatHud.threatens(TelegraphData.NONE, player(0, 0, 0), 2, true));
    }

    @Test void theBodyMustReachTheTipOfABandOrFanEvenOnAStair() {
        var line = new TelegraphData(3, 0, 0, 0, 0, 4, 0, 1, 0, 1, 24);
        var fan = new TelegraphData(1, 0, 0, 0, -0.5, 4, .5, 0, 0, 1, 24);
        assertTrue(ThreatHud.threatens(line, player(4.2, .5, .7), 2, false));
        assertFalse(ThreatHud.threatens(line, player(4.25, .5, .75), 2, false));
        assertTrue(ThreatHud.threatens(fan, player(4.2, -.5, .2), 2, true));
        assertFalse(ThreatHud.threatens(fan, player(4.25, -.5, .25), 2, true));
    }

    @Test void aDistantCasterCanReachThePlayerAtTheEndOfATwentyMetreShot() {
        var line = new TelegraphData(3, -26, 0, 0, 0, 20 / .75, 0, 1, 0, 1, 24);
        assertTrue(ThreatHud.threatens(line, player(0, 0, 0), 2, false));
        assertFalse(ThreatHud.threatens(line, player(1, 0, 0), 2, false));
    }

    @Test void theWhiteMeterAndFloorWaitForTheSameServerUpdate() {
        var body = player(0, 0, 0);
        var hit = due(24).area();
        var state = new Telegraph.State();
        Telegraph.read(hit, 25, .6F, state);
        var warning = ThreatHud.incoming(hit, List.of(), body, 2, 1, false);
        assertSame(hit, warning.area());
        assertTrue(state.flash);
        assertEquals(1F, warning.area().progress(25, .6F));
        assertEquals(ThreatHud.pulse(hit, 24, 0), ThreatHud.pulse(hit, 25, .6F));
        assertEquals(1F, state.progress);
        Telegraph.read(TelegraphData.NONE, 25, .7F, state);
        assertFalse(state.flash);
        assertEquals(0F, state.progress);
        assertNull(ThreatHud.incoming(TelegraphData.NONE, List.of(), body, 2, 1, false));
    }

    @Test void removingTheFirstWavePromotesTheNextWithoutRestartingIt() {
        var body = player(0, 0, 0);
        var first = due(24).area();
        var second = due(35).area();
        var sameBeat = due(35).area();
        var third = due(43).area();
        var missed = new TelegraphData(2, 15, 0, 0, 0, 4, 0, 0, 0, 1, 21);
        var all = List.of(third, missed, second, first, sameBeat);
        var warning = ThreatHud.incoming(TelegraphData.NONE, all, body, 2, 0, true);
        assertSame(first, warning.area());
        assertEquals(3, warning.blows());
        assertTrue(warning.braced());
        var rest = List.of(third, second, sameBeat);
        warning = ThreatHud.incoming(TelegraphData.NONE, rest, body, 2, 0, true);
        assertSame(second, warning.area());
        assertEquals(2, warning.blows());
        assertEquals(24F / 34, warning.area().progress(25, 0));
        warning = ThreatHud.incoming(TelegraphData.NONE, List.of(third), body, 2, 0, true);
        assertSame(third, warning.area());
        assertEquals(1, warning.blows());
    }

    @Test void edgePatternSurvivesThePerfectGuardFlash() {
        int[] colors = {TelegraphData.ORANGE, TelegraphData.PINK, TelegraphData.PURPLE, TelegraphData.CRIMSON};
        var expected = new Telegraph.Edge[] {Telegraph.Edge.SOLID, Telegraph.Edge.DASHED,
                Telegraph.Edge.DOTTED, Telegraph.Edge.DOUBLE};
        var state = new Telegraph.State();
        for (int i = 0; i < colors.length; i++) {
            var area = new TelegraphData(2, 0, 0, 0, 0, 4, 0, 0, colors[i], 100, 120);
            Telegraph.read(area, 115, .99F, state);
            assertFalse(state.flash);
            assertEquals(expected[i], Telegraph.edge(state.color));
            Telegraph.read(area, 116, 0, state);
            assertTrue(state.flash);
            assertEquals(expected[i], Telegraph.edge(state.color));
        }
    }

    @Test void offscreenPulseUsesTheWindupClockIncludingAfterDialogue() {
        var warning = due(24).area();
        long pause = 1L << 28;
        for (int i = 1; i < 24; i++) {
            float pulse = ThreatHud.pulse(warning, i, 0.4F);
            assertEquals(pulse, ThreatHud.pulse(warning.delayed(pause), pause + i, 0.4F));
            assertTrue(pulse >= 0.09F && pulse <= 1F);
        }
    }
}
