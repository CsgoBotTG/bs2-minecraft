package dev.bs2mc.client;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class DaylightTest {
    @Test void lightFallsOnTheGroundBelowTheEdgeAndDoesNotPaintAnotherFloor() {
        for (int base : new int[]{-13,0,20}) {
            int tint = 0xffeeddee;
            var light = new Daylight(Region.ROSES,tint,16,16,(x,z) -> base+(z<4 ? 6 : 0));
            int contact = light.colour(4*17+7,base);
            int penumbra = light.colour(7*17+7,base);
            assertTrue((contact&255)<(penumbra&255));
            assertTrue((penumbra&255)<(tint&255));
            assertEquals(tint,light.colour(4*17+7,base+6));
            assertEquals(tint,light.colour(2*17+7,base+6));
            assertEquals(tint,light.colour(15*17+7,base));
        }
    }

    @Test void lightComesFromTheCemeteryMoonAndDoesNotTreatTheRimAsAWall() {
        int tint = 0xffced3ec;
        var light = new Daylight(Region.CHURCHYARD,tint,30,30,(x,z) -> z==15 ? 8 : 0);
        assertNotEquals(tint,light.colour(12*31+12,0));
        assertEquals(tint,light.colour(18*31+12,0));
        assertEquals(tint,light.colour(30*31+30,0));
        assertEquals(tint,light.colour(0,0));
        var empty = new Daylight(Region.ROSES,tint,1,1,(x,z) -> Short.MIN_VALUE);
        for (int i=0;i<4;i++) assertEquals(tint,empty.colour(i,0));
    }

    @Test void twilightPreservesTheRegionsAndLeavesTheSeaFloorAndPanoramasAlone() {
        for (int id : new int[]{33,35,36,37,38,39,41,44,46,47,57,86,96,126,164}) {
            var region = Region.at(id);
            var weather = SkyWeather.at(region);
            assertNotNull(weather);
            assertTrue(weather.period > 0);
            assertEquals(region.zenith,SkyWeather.sunset(region,0));
            assertEquals(region.rim,SkyWeather.sunset(region,1));
            assertEquals(region.near,SkyWeather.sunset(region,1.2F));
        }
        for (int id : new int[]{45,121,139,141,163,175}) assertNull(SkyWeather.at(Region.at(id)));
    }
}
