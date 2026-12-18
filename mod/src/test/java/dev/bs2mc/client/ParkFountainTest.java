package dev.bs2mc.client;

import static org.junit.jupiter.api.Assertions.*;

import dev.bs2mc.entity.FountainKind;
import java.util.HashSet;
import org.junit.jupiter.api.Test;

class ParkFountainTest {
    @Test void onlyTheParkRowUsesTheTieredMesh() {
        assertEquals(FountainKind.PARK, FountainKind.of("fountain2", 3, 8));
        assertEquals(FountainKind.NONE, FountainKind.of("fountain2", 3, 6)); // 165/e3
        assertEquals(FountainKind.NONE, FountainKind.of("fountain2", 1, 8)); // 319/e20
        for (int direction : new int[]{2, 4})
            assertEquals(FountainKind.LUTWIDGE, FountainKind.of("!$_fountain", 0, direction));
        assertArrayEquals(new int[]{0, 0, 1, 2, 1, 0},
                java.util.stream.IntStream.of(0, 3, 4, 8, 11, 15).map(ParkFountain::frame).toArray());
    }

    private record Point(float x, float y, float z) {
        Point(ParkFountain.Vertex v) {
            this(v.x() + 0F, v.y(), v.z() + 0F); // Coalesce signed zero at the centre.
        }
    }

    private record Edge(Point from, Point to) {}

    @Test void onlyTheGroundContactIsOpenAndEachEdgeOccursOncePerDirection() {
        var mesh = ParkFountain.MESH;
        var edges = new HashSet<Edge>();
        var pools = new HashSet<Float>();
        float high = 0;
        for (int i = 0; i < mesh.size(); i++) {
            var a = mesh.get(i);
            var b = mesh.get(i % 4 == 3 ? i - 3 : i + 1);
            assertTrue(edges.add(new Edge(new Point(a), new Point(b))));
            assertTrue(a.u() >= 33 && a.u() <= 63 && a.v() >= 7 && a.v() <= 92);
            assertEquals(1, a.nx() * a.nx() + a.ny() * a.ny() + a.nz() * a.nz(), 1e-5);
            if (a.color() != -1) {
                assertEquals(1F, a.ny());
                pools.add(a.y());
            }
            high = Math.max(high, a.y());
        }
        assertEquals(FountainKind.PARK_HEIGHT, high);
        assertEquals(3, pools.size());
        for (var edge : edges) {
            boolean onFloor = edge.from.y == 0 && edge.to.y == 0;
            assertEquals(!onFloor, edges.contains(new Edge(edge.to, edge.from)), edge::toString);
        }
    }
}
