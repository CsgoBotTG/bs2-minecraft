package dev.bs2mc.combat;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class GroggyTest {
    /** The Headless Hollow (enemy 1): ATK 55, DEF 10, MDF 10, 180 HP, stun rate 2 → 20 × 25 × 0.5 / √2 ≈ 230 (the VR mod's). */
    @Test
    void sizeFromStats() {
        assertEquals(230, Groggy.max(new int[] {180, 50, 55, 10, 6, 10, 12, 8}, 2.0));
        // Frederick (enemy 10): 5000 HP, stun rate 0.5
        assertEquals(2087, Groggy.max(new int[] {5000, 600, 88, 30, 6, 30, 80, 30}, 0.5));
        assertEquals(0, Groggy.max(new int[] {180, 50, 55, 10, 6, 10, 12, 8}, 0.0), "stun-proof: no gauge");
    }

    @Test
    void oneAttackTakesAtMostATenth() {
        assertEquals(52 * 0.5, Groggy.blow(52, 0, 0.5, 1000), 1e-9);
        assertEquals(52 * 1.4, Groggy.blow(52, 1, 1, 1000), 1e-9, "a weapon that stuns 100% takes 40% more");
        assertEquals(23, Groggy.blow(52, 0, 1, 230), 1e-9, "capped at 10%");
        assertEquals(0, Groggy.blow(52, 0, -1, 230), 1e-9);
    }

    @Test
    void tenthCappedHitBreaksEvenWithAFractionalCap() {
        for (double max : new double[]{759, 662, 1012, 36379, 759 * 1.35}) {
            double left = max;
            double hit = Groggy.blow(100000, 1, 1, max);
            for (int i = 1; i < 10; i++) {
                left = Groggy.remaining(left, hit, max);
                assertTrue(left > 0);
            }
            assertTrue(Groggy.remaining(left, hit - .001, max) > 0);
            assertEquals(0, Groggy.remaining(left, hit, max));
        }
    }

    @Test
    void fillsFivePercentASecond() {
        assertEquals(50, Groggy.regen(1000, 1.0), 1e-9);
        assertTrue(Groggy.DELAY == 3);
    }

    @Test
    void theBarNeverPromisesAnInterruptionWhileTheEnemyCanStillSwing() {
        assertEquals(-1F, Groggy.bar(0, 0));
        assertEquals(1F, Groggy.bar(759, 759));
        assertEquals(61 / 62F, Groggy.bar(758, 759));
        assertEquals(.5F, Groggy.bar(379.5, 759));
        assertEquals(1 / 62F, Groggy.bar(1, 759));
        assertEquals(0F, Groggy.bar(0, 759));
    }
}
