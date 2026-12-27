package dev.bs2mc.combat.pressure;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import org.junit.jupiter.api.Test;

class RecentContactsTest {
    @Test void recoveryStillProtectsTheVictimButNotAnotherPlayer() {
        var history = new RecentContacts();
        history.record(7, 100, 15);
        assertEquals(115, history.earliest(7, 113, 15));
        assertEquals(113, history.earliest(8, 113, 15));
        assertEquals(113, history.earliest(7, 113, 0));
        assertEquals(117, history.earliest(7, 117, 15));
        var future = List.of(new AttackTempo.Contact(7, 129));
        assertEquals(144, AttackTempo.impact(history.earliest(7, 113, 15), 7, future, 15));
    }

    @Test void differentVictimsAndClockReset() {
        var history = new RecentContacts();
        history.record(1, 80, 15);
        history.record(2, 86, 15);
        history.record(1, 88, 15);
        assertEquals(103, history.earliest(1, 90, 15));
        assertEquals(101, history.earliest(2, 90, 15));
        history.record(1, 2, 15);
        assertEquals(10, history.earliest(2, 10, 15));
        assertEquals(17, history.earliest(1, 10, 15));
    }
}
