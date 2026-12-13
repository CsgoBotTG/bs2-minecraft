package dev.bs2mc.client;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class PartyViewTest {
    @Test void sharedArrivalOnlyHidesTheOverlappingBody() {
        assertTrue(PartyView.inside(0, 2.59, 0, 0.96, 2.88));
        assertTrue(PartyView.inside(-0.3, 2.59, 0.4, 0.96, 2.88));
        assertFalse(PartyView.inside(0.5, 2.59, 0, 0.96, 2.88));
        assertFalse(PartyView.inside(0, 2.59, -0.5, 0.96, 2.88));
        assertFalse(PartyView.inside(0, 2.59, 0, 0.96, 0.96));
        assertFalse(PartyView.inside(0, -0.1, 0, 0.96, 2.88));
    }
}
