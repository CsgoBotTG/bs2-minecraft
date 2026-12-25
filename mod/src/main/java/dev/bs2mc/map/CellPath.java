package dev.bs2mc.map;

import net.minecraft.world.phys.Vec3;

/** Cells crossed between two accepted positions. The destination is handled by the normal tick. */
final class CellPath {
    private CellPath() {}

    interface Visitor {
        boolean stop(int x, int y, Vec3 inside);
    }

    // A full dodge plus a running step can arrive in one tick. Never trace across a map or a long warp.
    static boolean local(MapLayout m, Vec3 from, Vec3 to) {
        return from != null && m.covers((int) Math.floor(from.x), (int) Math.floor(from.z))
                && Math.abs(to.y - from.y) <= 2 * MapWorld.FALL_OFF
                && to.subtract(from).horizontalDistanceSqr() <= 64;
    }

    static boolean trace(MapLayout m, Vec3 from, Vec3 to, Visitor visitor) {
        if (!local(m, from, to)) return false;
        int x = m.cellX((int) Math.floor(from.x)), y = m.cellY((int) Math.floor(from.z));
        int endX = m.cellX((int) Math.floor(to.x)), endY = m.cellY((int) Math.floor(to.z));
        if (Math.abs(endX - x) + Math.abs(endY - y) < 2) return false;
        int sx = Integer.compare(endX, x), sy = Integer.compare(endY, y);
        double dx = to.x - from.x, dz = to.z - from.z;
        while (x != endX || y != endY) {
            double tx = x == endX ? Double.POSITIVE_INFINITY : (edge(m.ox(), x, sx) - from.x) / dx;
            double ty = y == endY ? Double.POSITIVE_INFINITY : (edge(m.oz(), y, sy) - from.z) / dz;
            double enter = Math.min(tx, ty);
            // An exact corner touches neither of the two side cells.
            if (tx <= enter + 1e-10) x += sx;
            if (ty <= enter + 1e-10) y += sy;
            // Some exits (85/e3) occupy the outermost row. Keep the path up to the edge.
            if (!m.inside(x, y) || x == endX && y == endY) break;
            double leave = Math.min(x == endX ? 1 : (edge(m.ox(), x, sx) - from.x) / dx,
                    y == endY ? 1 : (edge(m.oz(), y, sy) - from.z) / dz);
            if (leave > enter && visitor.stop(x, y, from.lerp(to, (enter + leave) * 0.5))) return true;
        }
        return false;
    }

    private static double edge(int origin, int cell, int dir) {
        return origin + (cell + (dir > 0 ? 1 : 0)) * MapLayout.BLOCKS;
    }

    /** A drop accelerates after the lip. A straight interpolation can put the player below
     * the last floor before the pit, even though that floor supported the start of this tick. */
    static Vec3 surface(Vec3 from, Vec3 to, Vec3 at, int top) {
        if (top == MapLayout.NO_TOP || at.y >= top + 1.0) return at;
        double support = top + 1.0;
        if (Math.abs((to.y < from.y ? from.y : to.y) - support) > 0.1) return at;
        return new Vec3(at.x, support, at.z);
    }

    /** A jump over descending steps can be several blocks above the current tread.
     * Follow only a short, continuous descent from a known floor, never a drop to another storey. */
    static boolean stairs(MapLayout m, Vec3 safe, Vec3 at) {
        if (!local(m, safe, at) || at.y > safe.y + 1.3) return false;
        int start = m.top(m.cellX((int) Math.floor(safe.x)), m.cellY((int) Math.floor(safe.z)));
        if (start == MapLayout.NO_TOP || Math.abs(safe.y - start - 1) > 0.1) return false;
        int end = m.top(m.cellX((int) Math.floor(at.x)), m.cellY((int) Math.floor(at.z)));
        if (end == MapLayout.NO_TOP || end >= start || at.y < end + 1.0) return false;
        class Descent implements Visitor {
            int previous = start;
            public boolean stop(int x, int y, Vec3 inside) {
                int next = m.top(x, y);
                if (next > previous || next < previous - MapLayout.BLOCKS) return true;
                previous = next;
                return false;
            }
        }
        var path = new Descent();
        return !trace(m, safe, at, path) && end <= path.previous && end >= path.previous - MapLayout.BLOCKS;
    }

    // Both clock tower flights descend south. The lower half has solid
    // footing one block below the cell marker, which records the high tread.
    static boolean lowTread(MapLayout m, Vec3 at) {
        if (!m.vox() || m.mapId() != 157 && m.mapId() != 160) return false;
        int x = m.cellX((int) Math.floor(at.x)), y = m.cellY((int) Math.floor(at.z));
        int top = m.top(x, y);
        return top != MapLayout.NO_TOP && Math.abs(at.y - top) <= 0.1
                && at.z >= m.oz() + y * MapLayout.BLOCKS + 1 && m.top(x, y + 1) == top - MapLayout.BLOCKS;
    }

    // Horizontal movement can finish after the vertical collision. The
    // damage event may report the preceding tread's height above the first
    // block of the next cell. Require the exact adjacent two-step descent.
    private static Vec3 supportedTread(MapLayout m, Vec3 pos) {
        int x = m.cellX((int) Math.floor(pos.x)), y = m.cellY((int) Math.floor(pos.z));
        int top = m.top(x, y);
        if (top == MapLayout.NO_TOP) return null;
        if (Math.abs(pos.y - top - 1) <= .1) return pos;
        if (lowTread(m, pos)) return pos.add(0, 1, 0);
        if ((m.mapId() == 157 || m.mapId() == 160) && Math.abs(pos.y - top - 2) <= .1
                && pos.z < m.oz() + y * MapLayout.BLOCKS + 1 && m.top(x, y-1) == top + MapLayout.BLOCKS)
            return pos.add(0, -1, 0);
        return null;
    }

    // At dash speed a player can leave one tread and land several steps lower.
    static boolean stairLanding(MapLayout m, Vec3 safe, Vec3 at) {
        if (!m.vox() || !local(m, safe, at) || safe.y - at.y < 3) return false;
        Vec3 start = supportedTread(m, safe), end = supportedTread(m, at);
        return start != null && end != null && stairs(m, start, end);
    }

    /** A step down briefly has no onGround packet. Use the same two-block rise as the stair assist. */
    static boolean nearFloor(double feet, int top) {
        return top != MapLayout.NO_TOP && feet >= top + 0.5 && feet <= top + 1 + MapLayout.BLOCKS + 1e-4;
    }
}
