package dev.bs2mc.combat.pressure;

import static org.junit.jupiter.api.Assertions.*;
import dev.bs2mc.combat.PlayerCombat;
import org.junit.jupiter.api.Test;

class GuardTimingTest {
    @Test
    void holdingThroughRecoveryWorksButCannotCreateAFreeParry() {
        var guard = new GuardTiming();
        guard.press(0);
        guard.release(7);
        guard.press(10);
        assertFalse(guard.ready(16));
        assertTrue(guard.ready(17));
        assertFalse(guard.parry(17, PlayerCombat.PERFECT_TICKS));
    }

    @Test
    void prematureTapsDontExtendTheLockOrRefreshTheParry() {
        var guard = new GuardTiming();
        guard.press(10);
        guard.press(13); // release and press within one server tick
        guard.release(15);
        guard.press(18);
        assertFalse(guard.parry(19, PlayerCombat.PERFECT_TICKS));
        guard.release(20);
        assertFalse(guard.ready(22));
        guard.press(23);
        assertTrue(guard.ready(23));
        assertTrue(guard.parry(23 + PlayerCombat.PERFECT_TICKS, PlayerCombat.PERFECT_TICKS));
    }

    @Test
    void aSuccessfulGuardCanBeRaisedAgainImmediatelyAndOtherPlayersKeepTheirOwnWindow() {
        var first = new GuardTiming();
        var second = new GuardTiming();
        assertFalse(first.parry(0, PlayerCombat.PERFECT_TICKS));
        first.press(11);
        second.press(11);
        assertTrue(first.parry(13, PlayerCombat.PERFECT_TICKS));
        first.release(14);
        second.release(14);
        first.press(15);
        second.press(15);
        assertTrue(first.parry(17, PlayerCombat.PERFECT_TICKS));
        assertFalse(second.ready(17));
        assertFalse(first.parry(21, PlayerCombat.PERFECT_TICKS));
    }

    @Test
    void simultaneousFrontHitsAreAllPerfectButOnlyOnePaysOut() {
        var guard = new GuardTiming();
        var guest = new GuardTiming();
        guard.press(10);
        int rewards = 0;
        for (long t : new long[]{10, 10, 12, 15}) {
            assertTrue(guard.parry(t, PlayerCombat.PERFECT_TICKS));
            if (guard.firstReward(10)) rewards++;
        }
        assertEquals(1, rewards);
        assertTrue(guest.firstReward(10));
        guard.release(16);
        guard.press(17);
        assertTrue(guard.parry(18, PlayerCombat.PERFECT_TICKS));
        assertTrue(guard.firstReward(17));
    }
}
