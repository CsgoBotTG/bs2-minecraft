package dev.bs2mc.client;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class RegionSkyTest {
    @Test void lowDetailOceanOnlyFillsTheTwoWinterbellCrossings() {
        var ocean = RegionSky.basicOcean(353, false);
        assertSame(ocean, RegionSky.basicOcean(356, false));
        assertFalse(ocean.isEmpty());
        assertTrue(ocean.size() <= 64);
        for (int id=1; id<=410; id++) {
            assertTrue(RegionSky.basicOcean(id, true).isEmpty());
            if (id != 353 && id != 356) assertTrue(RegionSky.basicOcean(id, false).isEmpty());
        }
        var edges = new java.util.HashMap<CityBackdrop.Point,Integer>();
        for (var panel : ocean) {
            for (var p : java.util.List.of(panel.a(), panel.b(), panel.c(), panel.d())) {
                assertTrue(Math.sqrt(p.x()*p.x()+p.y()*p.y()+p.z()*p.z())*.0058 < 1);
                assertEquals(255, p.colour() >>> 24);
                if (p.y() == 0) edges.merge(p, 1, Integer::sum);
            }
        }
        assertEquals(2, edges.keySet().stream().map(CityBackdrop.Point::colour).distinct().count());
        assertTrue(edges.values().stream().allMatch(n -> n == 2), "both sides of the horizon must close");
    }

    @Test void underwaterShaftsFadeIntoTheCap() {
        for (var region : new Region[]{Region.OYSTERS, Region.ABYSS}) {
            int shafts = 0;
            for (var panel : RegionSky.build(region)) {
                var end = panel.c();
                double distance = Math.hypot(end.x(), end.z());
                if (Math.abs(distance - 97) > .01 || end.y() < distance) continue;
                assertEquals(region.zenith, end.colour(), region.name());
                assertEquals(region.zenith, panel.d().colour(), region.name());
                assertNotEquals(region.zenith, panel.a().colour(), region.name());
                shafts++;
            }
            assertTrue(shafts > 0);
        }
    }
}
