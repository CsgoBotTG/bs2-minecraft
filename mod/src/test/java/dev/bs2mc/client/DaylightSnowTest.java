package dev.bs2mc.client;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class DaylightSnowTest {
    @Test void snowyStreetsReceiveShadeWithoutDoubleLightingOtherRegions() {
        for (int id : new int[]{304,331,339,347}) {
            Region region = Region.at(id);
            assertTrue(Daylight.supports(id,region));
            int snow = 0xffdce6ff;
            var light = new Daylight(region,snow,16,16,(x,z) -> z<4 ? 8 : 0);
            int wall = light.colour(4*17+8,0);
            int shadow = light.colour(7*17+8,0);
            assertTrue((wall&255)<(shadow&255));
            assertTrue((shadow&255)<(snow&255));
            assertEquals(snow,light.colour(15*17+8,0));
            assertEquals(snow,light.colour(4*17+8,8));
        }
        for (int id : new int[]{5,9,66,77,117,139,156,203,353})
            assertFalse(Daylight.supports(id,Region.at(id)),"map "+id);
    }
}
