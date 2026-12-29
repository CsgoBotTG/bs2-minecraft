package dev.bs2mc.client;

import dev.bs2mc.map.MapLayout;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class DinahArenaTest {
    @Test void wallsFollowServerFloorAndRevertForOldWorld() {
        int[] tops = new int[23 * 25];
        Arrays.fill(tops, MapLayout.NO_TOP);
        for (int z = 0; z < 25; z++) tops[z * 23 + 10] = 63;
        var old = map(tops.clone());
        var narrow = LastCorridor.panels(old);
        assertSame(LastCorridor.panels(null), narrow);
        for (int z = 1; z <= 6; z++) Arrays.fill(tops, z*23 + 8, z*23 + 13, 63);
        for (int z = 8; z <= 11; z++) Arrays.fill(tops, z*23 + 9, z*23 + 12, 63);
        var wide = LastCorridor.panels(map(tops));
        assertNotSame(narrow, wide);
        assertSame(narrow, LastCorridor.panels(old));
        for (var q : wide) {
            float z = (q.a().z() + q.b().z() + q.c().z() + q.d().z()) / 4;
            int radius = z >= 2 && z < 14 ? 5 : z >= 16 && z < 24 ? 3 : 1;
            for (var p : List.of(q.a(), q.b(), q.c(), q.d())) {
                assertTrue(Math.abs(p.x() - 21) < radius);
                if (p.y() > .02 && q.a().z() != q.b().z())
                    assertEquals(radius, Math.abs(p.x() - 21), .01);
            }
        }
    }

    private static MapLayout map(int[] tops) {
        return new MapLayout(175, 0, 0, 64, 0, 23, 25, new int[0], tops, new int[0], true);
    }
}
