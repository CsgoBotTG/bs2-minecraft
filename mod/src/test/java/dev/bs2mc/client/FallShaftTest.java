package dev.bs2mc.client;

import java.util.HashSet;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class FallShaftTest {
    @Test
    void wallsMeetTheEarthAndSurroundTheCameraThroughoutTheDrop() {
        var starts = new HashSet<String>();
        var ends = new HashSet<String>();
        int area = 0;
        for (var edge : FallShaft.EDGES) {
            assertTrue(starts.add(edge.x() + "," + edge.z()));
            assertTrue(ends.add(edge.endX() + "," + edge.endZ()));
            int dx = edge.endX() - edge.x(), dz = edge.endZ() - edge.z();
            assertEquals(1, Math.abs(dx) + Math.abs(dz));
            double x = edge.x() + dx * .5, z = edge.z() + dz * .5;
            assertTrue(Math.hypot(x + dz * .5, z - dx * .5) <= 4);
            assertTrue(Math.hypot(x - dz * .5, z + dx * .5) > 4);
            area += edge.x() * dz;
        }
        assertEquals(starts, ends);
        assertEquals(52, Math.abs(area));
        assertEquals(32, starts.size());
        assertTrue(FallShaft.LIP > -3 && FallShaft.LIP < -2.9);
        assertTrue(FallShaft.BOTTOM < 1.62 - 27);
    }
}
