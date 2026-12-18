package dev.bs2mc.client;

import java.util.List;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class CottageBackdropTest {
    @Test void noTreesInsideThePlayableAreaOrInTheHouse() {
        for (int id : new int[]{20,70}) {
            int w = id == 20 ? 70 : 60, h = id == 20 ? 86 : 60;
            var panels = CottageBackdrop.build(id,w,h);
            assertEquals(panels,CottageBackdrop.build(id,w,h));
            assertTrue(panels.size() > 200 && panels.size() < 2000);
            for (var q : panels) {
                var points = List.of(q.a(),q.b(),q.c(),q.d());
                assertTrue(points.stream().allMatch(p -> p.x() <= -22)
                        || points.stream().allMatch(p -> p.x() >= w+22)
                        || points.stream().allMatch(p -> p.z() <= -22)
                        || points.stream().allMatch(p -> p.z() >= h+22)
                        || points.stream().allMatch(p -> p.y() == 96));
            }
        }
        for (int id : new int[]{0,6,21,66,68,69}) assertTrue(CottageBackdrop.build(id,60,60).isEmpty());
    }

    @Test void stormChangesTheSky() {
        assertNotEquals(CottageBackdrop.build(20,60,60).getFirst().c().colour(),
                CottageBackdrop.build(70,60,60).getFirst().c().colour());
    }
}
