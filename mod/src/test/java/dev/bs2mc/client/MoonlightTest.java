package dev.bs2mc.client;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class MoonlightTest {
    @Test void skyIsOpaqueAndCloudsFadeBeforeTheTextureEdges() {
        int[] pixels = Moonlight.bake();
        int w = Moonlight.WIDTH, h = Moonlight.ROWS;
        assertEquals(2*w*h,pixels.length);
        int stars = 0, wisps = 0, holes = 0, maxJoin = 0;
        for (int y=0; y<h; y++) {
            for (int x=0; x<w; x++) {
                int i = y*w+x;
                int sky = pixels[i], opacity = pixels[w*h+i]>>>24;
                if (sky>>>24 != 255) fail("Transparent sky at "+x+","+y);
                if ((y==0 || y>=Moonlight.HORIZON) && opacity != 0) fail("Visible cap at "+x+","+y);
                if ((sky & 255) > 160) stars++;
                if (opacity > 115) wisps++;
                if (opacity == 0) holes++;
            }
            int left = w*(h+y);
            maxJoin = Math.max(maxJoin,Math.abs((pixels[left]>>>24)-(pixels[left+w-1]>>>24)));
        }
        assertTrue(stars > 1000 && stars < 15000);
        assertTrue(holes > 250000 && wisps > 20000);
        assertTrue(maxJoin < 44,"Cloud seam "+maxJoin);
    }

    @Test void keepingTheMoonAboveTheSkylineDoesNotMoveTheTowers() {
        var original = RegionSky.build(Region.COLLEGE);
        var moonlit = RegionSky.build(Region.COLLEGE,true);
        assertTrue(original.size()>moonlit.size());
        assertTrue(original.containsAll(moonlit));
        assertEquals(original.getLast(),moonlit.getLast());
        var city = CityBackdrop.build(2,200,180);
        var streets = CityBackdrop.build(2,200,180,true);
        assertEquals(12, city.size()-streets.size());
        assertTrue(city.containsAll(streets));
    }
}
