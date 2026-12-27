package dev.bs2mc.combat.pressure;

import static org.junit.jupiter.api.Assertions.assertEquals;

import dev.bs2mc.combat.pressure.AttackTempo.Contact;
import java.util.List;
import org.junit.jupiter.api.Test;

class AttackTempoTest {
    @Test
    void leaveSoloOtherTargetsAndDisabledModeAlone() {
        assertEquals(41, AttackTempo.impact(41, 7, List.of(), 15));
        var shot = List.of(new Contact(7, 41));
        assertEquals(41, AttackTempo.impact(41, 8, shot, 15));
        assertEquals(41, AttackTempo.impact(41, 7, shot, 0));
    }

    @Test
    void lobAlreadyInFlightSharesOneDeadlineWithItsDamage() {
        var lob = List.of(new Contact(7, 41));
        assertEquals(56, AttackTempo.impact(41, 7, lob, 15));
        assertEquals(56, AttackTempo.impact(47, 7, lob, 15));
        assertEquals(56, AttackTempo.impact(55, 7, lob, 15));
        assertEquals(57, AttackTempo.impact(57, 7, lob, 15));
    }

    @Test
    void preserveAFreeSlotBeforeTheHeavyBlowWithoutShorteningTheWarning() {
        var group = List.of(new Contact(7, 71), new Contact(7, 41), new Contact(8, 60));
        assertEquals(56, AttackTempo.impact(44, 7, group, 15));
        assertEquals(56, AttackTempo.impact(56, 7, group, 15));
        assertEquals(86, AttackTempo.impact(57, 7, group, 15));
    }

    @Test
    void deferPastOverlappingWindowsInAnyOrderAndReleaseOnCancellation() {
        var group = List.of(new Contact(7, 70), new Contact(7, 43), new Contact(7, 31), new Contact(7, 43));
        assertEquals(85, AttackTempo.impact(31, 7, group, 15));
        assertEquals(85, AttackTempo.impact(31, 7, group.reversed(), 15));
        assertEquals(58, AttackTempo.impact(31, 7, group.subList(1, 4), 15));
    }
}
