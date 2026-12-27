package dev.bs2mc.guide.lessons;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class DoorCrossingTest {
    @Test void walkingAroundTheWallAndBackingIntoTheDoorDoesNotCountAsAnEscape() {
        var route = new DoorCrossing();
        assertFalse(route.crossed(0,0));
        assertFalse(route.crossed(7,-4));
        assertFalse(route.crossed(0,-6));
        assertFalse(route.crossed(0,-4));
        assertFalse(route.crossed(0,-6));
        assertFalse(route.crossed(0,-3));
        assertFalse(route.crossed(.2,-4));
        assertTrue(route.crossed(.2,-6));
    }

    @Test void walkingAndSprintingThroughEitherEdgeCountOnce() {
        for (double speed : new double[]{.1,.21,.32,.47,.68}) {
            for (double x : new double[]{-.3,0,.3}) {
                var route = new DoorCrossing();
                int passes = 0;
                for (double z = 0; z > -8; z -= speed) if (route.crossed(x,z)) passes++;
                assertEquals(1,passes);
            }
        }
    }
}
