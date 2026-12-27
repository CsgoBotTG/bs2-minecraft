package dev.bs2mc.client;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class CityBackdropTest {
    @Test
    void skylineStaysOutsideTheMapAndDoesNotMoveBetweenVisits() {
        for (int id : new int[]{2, 3, 4, 5, 8, 58, 130, 153}) {
            var panels = CityBackdrop.build(id, 200, 180);
            assertEquals(panels, CityBackdrop.build(id, 200, 180));
            assertTrue(panels.size() > 100 && panels.size() < 2000);
            for (var q : panels) {
                var points = List.of(q.a(), q.b(), q.c(), q.d());
                assertTrue(points.stream().allMatch(p -> p.x() <= -27)
                        || points.stream().allMatch(p -> p.x() >= 227)
                        || points.stream().allMatch(p -> p.z() <= -27)
                        || points.stream().allMatch(p -> p.z() >= 207));
                for (var p : points) assertEquals(255, p.colour() >>> 24);
            }
        }
    }

    @Test
    void noSkylineInTheParkHospitalOrOtherMaps() {
        for (int id : new int[]{6, 9, 12, 51, 66, 0}) assertTrue(CityBackdrop.build(id, 100, 100).isEmpty());
    }
}
