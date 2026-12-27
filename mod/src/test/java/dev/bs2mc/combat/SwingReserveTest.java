package dev.bs2mc.combat;

import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;

class SwingReserveTest {
    @Test
    void emptyClicksDoNotPayOrMoveTheRecoveryDeadline() {
        var swing = new PlayerCombat.Swing();
        assertTrue(swing.begin(0, 1, .2, true));
        assertTrue(swing.contact(0, 0, false));
        for (int t = 1; t <= 31; t++) {
            double stamina = Math.max(0, t - 29) * PlayerCombat.STAMINA_REGEN / 20;
            assertFalse(swing.begin(t, 1, stamina, true));
            assertFalse(swing.contact(t, stamina, false));
        }
        assertTrue(swing.begin(32, 1, .0675, true));
        assertTrue(swing.contact(32, 0, false));
    }

    @Test
    void separateContactsInOneTickShareOnePayment() {
        var swing = new PlayerCombat.Swing();
        assertTrue(swing.begin(10, .3F, 1, true));
        assertFalse(swing.begin(10, .3F, .9, true));
        assertTrue(swing.contact(10, .9, false));
        assertFalse(swing.begin(10, 1, .9, true));
    }

    @Test
    void aLastPaidSwingAllowsItsSweepButNotASecondClick() {
        var swing = new PlayerCombat.Swing();
        assertTrue(swing.begin(42, .5F, .08, true));
        assertFalse(swing.contact(42, 0, true));
        assertTrue(swing.contact(42, 0, false));
        assertTrue(swing.contact(42, 0, true));
        assertTrue(swing.contact(42, 0, true));
        assertFalse(swing.begin(42, 1, 0, true));
        assertFalse(swing.contact(42, 0, false));
        assertFalse(swing.contact(43, 0, true));
    }

    @Test
    void thresholdSurvivesRoundoffAndAnIndependentHeroCanStillAttack() {
        var swing = new PlayerCombat.Swing();
        double limit = 1;
        for (int i = 0; i < 4; i++) limit -= PlayerCombat.CHARGED_STAMINA;
        limit -= PlayerCombat.DODGE_STAMINA;
        assertFalse(swing.begin(12, 1, limit, true));
        assertFalse(swing.contact(12, limit, false));
        assertTrue(new PlayerCombat.Swing().begin(12, 1, .0525, true));
        assertTrue(swing.begin(12, 1, limit, false), "legacy setting");
    }

    @Test
    void guardUsesTwoBuffLevelsAndOneRoundingAfterTraits() {
        assertEquals(144, PlayerCombat.guardStat(96, 1));
        assertEquals(133, PlayerCombat.guardStat(89, 1));
        assertEquals(106, PlayerCombat.guardStat(89, .8));
        assertEquals(1, PlayerCombat.guardStat(1, .5));
        int[] a = {46000, 3000, 230, 110, 6, 50, 250, 150};
        int[] b = {5239, 181, 166, PlayerCombat.guardStat(96, 1), 125, 89, 256, 193};
        assertEquals(546, Formula.parse("a.atk * 3 - b.def * 1").eval(a, b));
    }
}
