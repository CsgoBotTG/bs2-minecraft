package dev.bs2mc.combat;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.bs2mc.combat.pressure.AttackTempo;
import java.util.List;
import org.junit.jupiter.api.Test;

class PressureResponseTest {
    @Test
    void oneDodgeCoversSimultaneousBlowsButNotTheGapBeforeTheNextDodge() {
        long first = 8617;
        long second = first + PlayerCombat.IFRAME_TICKS;
        var dodge = new PlayerCombat.Dodge();
        assertTrue(dodge.begin(first, 1));
        assertTrue(dodge.active(first));
        assertFalse(dodge.active(second));
        assertFalse(dodge.begin(second, 1 - PlayerCombat.DODGE_STAMINA));

        long delayed = AttackTempo.impact(second, 1, List.of(new AttackTempo.Contact(1, first)), PlayerCombat.EVADE_COOLDOWN);
        assertFalse(dodge.begin(delayed, PlayerCombat.EMPTY_STAMINA));
        assertTrue(dodge.begin(delayed, 1 - PlayerCombat.DODGE_STAMINA));
        assertTrue(dodge.active(delayed));
    }

    @Test
    void fiveSeparateWarningsLeaveEnoughStaminaToAnswerEachFromFullWithoutRegen() {
        var dodge = new PlayerCombat.Dodge();
        double stamina = 1;
        var impacts = new java.util.ArrayList<AttackTempo.Contact>();
        for (int i = 0; i < 5; i++) {
            long end = AttackTempo.impact(100, 1, impacts, PlayerCombat.EVADE_COOLDOWN);
            impacts.add(new AttackTempo.Contact(1, end));
            assertTrue(dodge.begin(end - TelegraphData.FLASH_TICKS, stamina));
            stamina -= PlayerCombat.DODGE_STAMINA;
            assertTrue(dodge.active(end));
        }
        assertTrue(stamina > PlayerCombat.DODGE_STAMINA);
    }
}
