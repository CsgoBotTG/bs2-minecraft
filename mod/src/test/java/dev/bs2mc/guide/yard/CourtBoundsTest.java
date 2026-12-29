package dev.bs2mc.guide.yard;

import dev.bs2mc.guide.lessons.DoorCrossing;
import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class CourtBoundsTest {
    @Test void dashCanCrossBetweenServerTicksButMustStayInTheDoorway() {
        var route = new DoorCrossing();
        // Recorded server samples at the same gate with different packet timing.
        assertFalse(route.crossed(0,-2.194));
        assertFalse(route.crossed(0,-4.879628));
        assertTrue(route.crossed(0,-5.358422));
        assertFalse(route.crossed(0,-8.2));
        assertFalse(route.crossed(0,0));
        assertFalse(route.crossed(0,-4.608));
        assertTrue(route.crossed(0,-6.46));
        assertFalse(route.crossed(-.15,-3.2));
        assertTrue(route.crossed(.12,-5.4));
        assertFalse(route.crossed(2,-3.3));
        assertFalse(route.crossed(0,-4.9));
        assertFalse(route.crossed(0,-5.5));
        assertFalse(route.crossed(0,0));
        assertFalse(route.crossed(0,-8.2));
    }

    @Test void knockbackOntoTheThresholdPreservesTheFirstCrossing() {
        var route = new DoorCrossing();
        // Server samples from the escape attempt, including the slight rebound at tick 29.
        assertFalse(route.crossed(.316,-2.576));
        assertFalse(route.crossed(.172,-4.623));
        assertFalse(route.crossed(.026,-4.509));
        assertFalse(route.crossed(.008,-4.495));
        assertFalse(route.crossed(.271,-4.871));
        assertFalse(route.crossed(.356,-5.023));
        assertTrue(route.crossed(.430,-5.257));
        assertFalse(route.crossed(.473,-5.485));
    }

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
