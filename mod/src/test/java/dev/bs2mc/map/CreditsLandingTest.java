package dev.bs2mc.map;

import static org.junit.jupiter.api.Assertions.*;

import java.util.Arrays;
import net.minecraft.nbt.NbtOps;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

class CreditsLandingTest {
    private static MapLayout empty(int map) {
        int[] tops = new int[30 * 24];
        Arrays.fill(tops, MapLayout.NO_TOP);
        return new MapLayout(map, 0, 25600, 64, 3072, 30, 24, new int[0], tops, new int[0], true);
    }

    @Test void bothCreditEntrancesAreSavedAndRequireSupportOnRevival() {
        var m = empty(121);
        var codec = PartyPosition.TYPE.codecFactory().create(null);
        var party = PartyPosition.TYPE.factory().create(null);
        for (int y : new int[]{12, 13}) {
            assertTrue(MapWorld.creditsCell(m, 14, y));
            assertEquals(new Vec3(25629, 64, 3073 + 2 * y),
                    MapWorld.transferPoint(m, 14, y, true, at -> true));
            assertNull(MapWorld.transferPoint(m, 14, y, true, at -> false));
            party.remember(m, 14, y, 0);
            var saved = codec.encodeStart(NbtOps.INSTANCE, party).getOrThrow().asCompound().orElseThrow();
            var arrival = saved.getCompound("arrival").orElseThrow();
            assertEquals(121, arrival.getIntOr("map", 0));
            assertEquals(14, arrival.getIntOr("x", 0));
            assertEquals(y, arrival.getIntOr("y", 0));
            party = codec.parse(NbtOps.INSTANCE, saved).getOrThrow();
        }
    }

    @Test void ordinaryPitsAndExistingFloorsAreUnchanged() {
        var m = empty(121);
        assertFalse(MapWorld.creditsCell(empty(185), 14, 13));
        assertFalse(MapWorld.creditsCell(m, 14, 14));
        assertNull(MapWorld.transferPoint(m, 13, 13, true, at -> true));
        m.tops()[14 + 13 * m.width()] = 69;
        assertFalse(MapWorld.creditsCell(m, 14, 13));
        assertEquals(70, MapWorld.transferPoint(m, 14, 13, true, at -> true).y);
    }
}
