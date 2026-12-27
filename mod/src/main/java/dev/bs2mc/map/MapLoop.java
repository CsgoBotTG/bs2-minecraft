package dev.bs2mc.map;

import dev.bs2mc.story.StoryData;
import net.minecraft.world.phys.Vec3;

/** VX scroll_type bits: 1 north/south, 2 west/east. An edge can loop for scenery
 * while every player passage is closed (the procession on 103). */
final class MapLoop {
    private MapLoop() {}

    static Vec3 landing(MapLayout m, Vec3 last, Vec3 now) {
        if (!CellPath.local(m, last, now) || Math.abs(last.y - now.y) > 3) return null;
        var grid = StoryData.passage(m.mapId());
        if (grid == null || grid.scrollType() == 0 || grid.width() != m.width() || grid.height() != m.height()) return null;
        int spanX = m.width() * MapLayout.BLOCKS, spanZ = m.height() * MapLayout.BLOCKS;
        int dx = now.x < m.ox() ? -1 : now.x >= m.ox() + spanX ? 1 : 0;
        int dz = now.z < m.oz() ? -1 : now.z >= m.oz() + spanZ ? 1 : 0;
        if (dx == 0 && dz == 0) return null;
        if (dx != 0 && (grid.scrollType() & 2) == 0 || dz != 0 && (grid.scrollType() & 1) == 0)
            return dx != 0 && dz != 0 ? last : null;
        // On a diagonal dash use the row at the actual edge, not an overshoot outside
        // the layout. Like VX diagonal movement, at least one order through a corner must be open.
        double px = now.x, pz = now.z;
        if (dx != 0 && dz == 0) {
            double t = (m.ox() + (dx < 0 ? 0 : spanX) - last.x) / (now.x - last.x);
            pz = last.z + t * (now.z - last.z);
        } else if (dz != 0 && dx == 0) {
            double t = (m.oz() + (dz < 0 ? 0 : spanZ) - last.z) / (now.z - last.z);
            px = last.x + t * (now.x - last.x);
        }
        int x = Math.clamp(m.cellX((int) Math.floor(px)), 0, m.width() - 1);
        int y = Math.clamp(m.cellY((int) Math.floor(pz)), 0, m.height() - 1);
        int tx = dx == 0 ? x : dx > 0 ? 0 : m.width() - 1;
        int ty = dz == 0 ? y : dz > 0 ? 0 : m.height() - 1;
        int ew = dx > 0 ? 6 : 4, ns = dz > 0 ? 2 : 8;
        if (dx != 0 && dz != 0) {
            boolean acrossFirst = open(m, grid, x, y, tx, y, ew) && open(m, grid, tx, y, tx, ty, ns);
            boolean alongFirst = open(m, grid, x, y, x, ty, ns) && open(m, grid, x, ty, tx, ty, ew);
            if (!acrossFirst && !alongFirst) return last;
        } else if (!open(m, grid, x, y, tx, ty, dx != 0 ? ew : ns)) return last;
        return new Vec3(dx == 0 ? Math.clamp(px, m.ox() + 0.5, m.ox() + spanX - 0.5)
                               : m.ox() + (tx + 0.5) * MapLayout.BLOCKS,
                m.top(tx, ty) + 1.0,
                dz == 0 ? Math.clamp(pz, m.oz() + 0.5, m.oz() + spanZ - 0.5)
                        : m.oz() + (ty + 0.5) * MapLayout.BLOCKS);
    }

    private static boolean open(MapLayout m, StoryData.Passage grid, int x, int y, int tx, int ty, int dir) {
        return m.top(x, y) != MapLayout.NO_TOP && m.top(tx, ty) != MapLayout.NO_TOP
                && grid.passable(x, y, dir) && grid.passable(tx, ty, 10 - dir);
    }

    static boolean adjacent(int map, long dx, long dy) {
        var grid = StoryData.passage(map);
        return grid != null && (dx <= 1 || (grid.scrollType() & 2) != 0 && dx == grid.width() - 1)
                && (dy <= 1 || (grid.scrollType() & 1) != 0 && dy == grid.height() - 1);
    }
}
