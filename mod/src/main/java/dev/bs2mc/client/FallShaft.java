package dev.bs2mc.client;

import dev.bs2mc.map.MapBuilder;
import java.util.ArrayList;
import java.util.List;

/** Continue the exposed edges of DreamMeadow.collapse below the last row of earth. */
final class FallShaft {
    record Edge(int x, int z, int endX, int endZ) {}

    static final float LIP = -MapBuilder.GROUND - .98F;
    static final float BOTTOM = -32;
    static final List<Edge> EDGES = boundary();

    private FallShaft() {}

    private static boolean inside(int x, int z) {
        return Math.hypot(x + .5, z + .5) <= 4;
    }

    private static List<Edge> boundary() {
        var edges = new ArrayList<Edge>();
        for (int x = -4; x < 4; x++) for (int z = -4; z < 4; z++) {
            if (!inside(x, z)) continue;
            if (!inside(x - 1, z)) edges.add(new Edge(x, z, x, z + 1));
            if (!inside(x + 1, z)) edges.add(new Edge(x + 1, z + 1, x + 1, z));
            if (!inside(x, z - 1)) edges.add(new Edge(x + 1, z, x, z));
            if (!inside(x, z + 1)) edges.add(new Edge(x, z + 1, x + 1, z + 1));
        }
        return List.copyOf(edges);
    }
}
