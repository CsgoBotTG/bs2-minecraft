package dev.bs2mc.client;

import java.util.List;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ParkTrailTest {
    private final ParkGround ground = new ParkGround(List.of());

    private boolean worn(int x, int z) {
        int colour = ground.surface(x, -1, z).color(0);
        return (colour >> 16 & 255) > (colour & 255);
    }

    @Test
    void pathCrossesTheLoopAndTurnsBeforeTheReturnRegion() {
        for (int x = -6; x <= 8; x++) assertTrue(worn(Math.floorMod(x, 150), 97));
        assertEquals(ground.surface(149, -1, 97).color(3), ground.surface(0, -1, 97).color(0));
        assertTrue(worn(119, 89));
        // Region 7 calls CE67 at (58,48) and (8,48).
        assertFalse(worn(117, 97));
        assertFalse(worn(17, 97));
    }

    @Test
    void northernGapKeepsTheEastAndWestBranchesDistinct() {
        for (int z = 39; z <= 63; z++) assertTrue(worn(53, z));
        assertFalse(worn(55, 41));
        assertFalse(worn(49, 61));
        assertFalse(worn(75, 109));
    }
}
