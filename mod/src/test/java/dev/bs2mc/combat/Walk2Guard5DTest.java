package dev.bs2mc.combat;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class Walk2Guard5DTest {
    @Test
    void theLastDodgeLeavesNoGuardOrFreeParry() {
        double left = 1;
        for (int i = 0; i < 4; i++) left -= PlayerCombat.CHARGED_STAMINA;
        var dodge = new PlayerCombat.Dodge();
        assertTrue(dodge.begin(10, left));
        left -= PlayerCombat.DODGE_STAMINA;
        assertFalse(PlayerCombat.ready(left));
        assertFalse(dodge.begin(25, left));
        assertFalse(new PlayerCombat.Swing().begin(25, 1, left, true));
        assertTrue(dodge.begin(40, left + PlayerCombat.STAMINA_REGEN / 20));
    }

    @Test
    void roundedBarAndServerAgreeAcrossTheThreshold() {
        assertEquals(.05F, PlayerCombat.shownStamina(.05));
        for (int i = 0; i <= 400; i++) {
            double stamina = i / 400.0;
            assertEquals(PlayerCombat.ready(stamina),
                    PlayerCombat.ready(PlayerCombat.shownStamina(stamina)), "reserve " + stamina);
        }
    }

    @Test
    void lookingAtTheFloorStillLeavesTheBackExposed() {
        for (int yaw : new int[]{0, 90, 180, -90, 405}) {
            for (int offset : new int[]{-180, -101, -99, 0, 99, 101, 180}) {
                double angle = Math.toRadians(yaw + offset);
                assertEquals(Math.abs(offset) < PlayerCombat.GUARD_ARC,
                        PlayerCombat.facing(yaw, -Math.sin(angle), Math.cos(angle)));
            }
        }
        assertTrue(PlayerCombat.facing(90, 0, 0));
    }
}
