package dev.bs2mc.combat;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import org.junit.jupiter.api.Test;

class TelegraphDataTest {
    private static TelegraphData mark(AttackZone z, long end) {
        return TelegraphData.of(z, 64.1, true, false, 100, end);
    }

    @Test
    void allFourWarningsAgreeOnGuardAndEvade() {
        var zone = AttackZone.circle(0, 0, 3);
        assertEquals(0xFF6A1A, TelegraphData.of(zone, 0, true, false, 0, 12).color());
        assertEquals(0xFF5FD0, TelegraphData.of(zone, 0, false, false, 0, 12).color());
        assertEquals(0x9A4CFF, TelegraphData.of(zone, 0, true, true, 0, 12).color());
        assertEquals(0xB0001E, TelegraphData.of(zone, 0, false, true, 0, 12).color());
    }

    @Test
    void fastComboAndExecutionReleaseOnTheSameFourTickCue() {
        for (long end : new long[]{108, 112, 120, 140, 180}) {
            var t = mark(AttackZone.sector(1, 0, -1.5, 6, .5), end);
            assertEquals(0, t.release(end - 5, .99F));
            assertEquals(0, t.release(end - 4, 0));
            assertEquals(.125F, t.release(end - 4, .5F));
            assertEquals(.75F, t.release(end - 1, 0));
            assertEquals(1, t.release(end, 0));
            assertEquals(1, t.release(end + 1, 0));
        }
        assertEquals(0, TelegraphData.NONE.release(140, .75F));
    }

    @Test
    void dialogueResumesEachUnspentPartAtItsOwnBeat() {
        for (long end : new long[]{120, 124, 132}) {
            var t = mark(AttackZone.line(2, 3, 0.1, 12, 1.4), end);
            var resumed = t.delayed(87);
            assertEquals(t.progress(116, .75F), resumed.progress(203, .75F));
            assertEquals(t.release(116, .75F), resumed.release(203, .75F));
            assertEquals(t.end() - 116, resumed.end() - 203);
            assertEquals(t.zone(), resumed.zone());
            assertEquals(t.color(), resumed.color());
            assertEquals(t.y(), resumed.y());
            assertEquals(1F, resumed.progress(resumed.end(), 0));
        }
    }

    @Test
    void cancelledWarningsStayGoneAndNewSwingGetsItsOwnClock() {
        assertSame(TelegraphData.NONE, TelegraphData.NONE.delayed(40));
        assertNull(TelegraphData.NONE.zone());
        assertFalse(TelegraphData.NONE.covers(0, 0, .3));
        assertEquals(0, TelegraphData.NONE.progress(104, .5F));
        var t = mark(AttackZone.circle(0, 0, 2), 120);
        assertEquals(0, t.progress(95, .5F));
        assertEquals(.8F, t.progress(t.end() - TelegraphData.FLASH_TICKS, 0));
        assertEquals(1, t.progress(124, .5F));
    }

    @Test
    void longShotsCannotHideAFullSidestepAtTheFarEnd() {
        var line = mark(AttackZone.line(0, 0, Math.PI - .01, 24, 1.4), 124);
        assertTrue(line.matches(AttackZone.line(0, 0, Math.PI - .012, 24, 1.4), 64.1));
        assertFalse(line.matches(AttackZone.line(0, 0, -Math.PI + .02, 24, 1.4), 64.1));
        assertFalse(line.matches(AttackZone.line(0, 0, line.aim(), 12, 1.4), 64.1));
        assertFalse(line.matches(line.zone(), 64.6));
        var circle = mark(AttackZone.circle(0, 0, 3), 120);
        assertTrue(circle.matches(AttackZone.circle(0, .12, 3), 64.1));
        assertFalse(circle.matches(AttackZone.circle(0, .24, 3), 64.1));
        assertFalse(TelegraphData.NONE.matches(circle.zone(), 64.1));
    }

    @Test
    void warningsUseTheSameHeightAsTheVictimSearch() {
        var t = TelegraphData.of(AttackZone.circle(0, 0, 2), 64, true, false, 1, 21);
        assertFalse(t.overlapsHeight(60, 62, 2, false));
        assertTrue(t.overlapsHeight(60, 62, 2, true));
        assertTrue(t.overlapsHeight(60.5, 62.3, 2, false));
        assertTrue(t.overlapsHeight(67.5, 69.3, 2, false));
        assertFalse(t.overlapsHeight(68, 69.8, 2, false));
        assertFalse(t.overlapsHeight(69, 70.8, 2, true));
    }

    @Test
    void warningAndImpactShareTheSameFootprint() {
        for (var zone : List.of(AttackZone.line(0, 0, 0, 8, 2), AttackZone.circle(0, 0, 4),
                AttackZone.sector(0, 0, .5, 4, .5))) {
            var t = mark(zone, 120);
            assertEquals(zone, t.zone());
            assertTrue(t.covers(2, .5, .3));
            assertFalse(t.covers(-1, -6, .3));
        }
    }
}
