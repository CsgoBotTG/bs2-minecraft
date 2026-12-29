package dev.bs2mc.combat.pressure;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class PatrolOpeningTest {
    @Test void bothOrderingsLeaveOneSharedEvadeOrASecondPress() {
        for (long proposed = 10; proposed <= 90; proposed++) {
            long committed = 50;
            long actual = PairedTempo.opening(proposed, committed, 7, 15);
            assertTrue(actual >= proposed);
            assertTrue(actual - proposed <= 14);
            long gap = Math.abs(actual - committed);
            assertTrue(gap < 7 || gap >= 15);
            if (Math.abs(proposed - committed) < 7 || Math.abs(proposed - committed) >= 15)
                assertEquals(proposed, actual);
        }
    }
}
