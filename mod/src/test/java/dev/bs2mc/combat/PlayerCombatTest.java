package dev.bs2mc.combat;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class PlayerCombatTest {
    @Test
    void theFourTickCueFitsInsideTheExistingSevenTickDodge() {
        var dodge = new PlayerCombat.Dodge();
        long hit = 8617; // throne room: E202 and E204 release together
        long flash = hit - TelegraphData.FLASH_TICKS;
        assertFalse(dodge.active(flash));
        assertTrue(dodge.begin(flash, 1));
        assertFalse(dodge.active(flash - 1));
        for (long tick = flash; tick <= flash + 6; tick++) assertTrue(dodge.active(tick));
        assertFalse(dodge.active(flash + 7));
        assertFalse(dodge.begin(flash + 14, 1));
        assertTrue(dodge.begin(flash + 15, 1));
    }

    @Test
    void overlapAndRejectedInputsCannotRestartTheGustOrExtendTheWindow() {
        var dodge = new PlayerCombat.Dodge();
        assertFalse(dodge.begin(90, PlayerCombat.EMPTY_STAMINA));
        assertFalse(dodge.active(91));
        assertTrue(dodge.begin(91, 1));
        assertTrue(dodge.firstContact());
        assertFalse(dodge.firstContact());
        assertFalse(dodge.begin(96, 1));
        assertFalse(dodge.firstContact());
        assertFalse(dodge.active(98));
        assertTrue(dodge.begin(106, 1));
        assertTrue(dodge.firstContact());
    }
}
