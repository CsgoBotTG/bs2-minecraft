package dev.bs2mc.guide.yard;

import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class CourtBoundsTest {
    @Test void shopSpawnAndApproachAreClearOfLampPlinths() {
        for (int x = 5; x < 8; x++) assertFalse(Court.LAMP_BASES.contains(new BlockPos(x,0,5)));
    }

    @Test void boundariesAreRelativeToThePupilsOwnCentre() {
        for (int origin : new int[]{0,128}) {
            Court court = new Court(null,origin);
            double centre = origin + .5;
            assertTrue(court.contains(centre,78,.5));
            assertFalse(court.contains(centre,77.99,.5));
            assertFalse(court.contains(128.5-origin,80,.5));
            for (int s : new int[]{-1,1}) {
                assertTrue(court.contains(centre+s*12,80,.5-s*12));
                assertFalse(court.contains(centre+s*12.01,80,.5));
                assertFalse(court.contains(centre,80,.5+s*12.01));
            }
        }
    }
}
