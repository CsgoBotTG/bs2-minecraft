package dev.bs2mc.map;

import net.minecraft.world.phys.Vec3;

/** Resolve steep voxel stairs at block resolution. A cell can contain two distinct double steps. */
final class TreadPath {
    private TreadPath() {}

    @FunctionalInterface
    interface Support {
        boolean clearTread(int x, int feet, int z);
    }

    static boolean descent(MapLayout map, Vec3 from, Vec3 to, double radius, Support support) {
        if (!map.vox() || !CellPath.local(map, from, to) || from.y - to.y < 3) return false;
        if (CellPath.trace(map, from, to, (x, y, at) -> map.top(x, y) == MapLayout.NO_TOP)) return false;
        int feet = (int) Math.round(from.y);
        if (Math.abs(feet - from.y) > .05) return false;
        double dx = to.x - from.x, dz = to.z - from.z;
        // The trailing edge can still be resting on the higher tread after the centre has left it.
        boolean alongZ = Math.abs(dz) >= Math.abs(dx);
        double run = alongZ ? dz : dx;
        if (Math.abs(run) < 1) return false;
        int sign = run > 0 ? 1 : -1;
        double rear = (alongZ ? from.z : from.x) - sign * (radius - 1e-5);
        int start = (int) Math.floor(rear), end = (int) Math.floor(rear + run);
        for (int i = start; ; i += sign) {
            double t = Math.clamp((i + .5 - rear) / run, 0, 1);
            int x = alongZ ? (int) Math.floor(from.x + dx * t) : i;
            int z = alongZ ? i : (int) Math.floor(from.z + dz * t);
            int top = map.top(map.cellX(x), map.cellY(z));
            if (top == MapLayout.NO_TOP) return false;
            int previous = feet;
            int limit = i == start ? feet : feet - MapLayout.BLOCKS;
            while (feet >= limit && !support.clearTread(x, feet, z)) feet--;
            if (feet < limit || feet > top + 1 || feet < top + 1 - MapLayout.BLOCKS) return false;
            if (i != end) continue;
            if (Math.abs(feet - to.y) <= .05) return true;
            // A packet can include the horizontal remainder of the landing tick.
            // Accept the preceding height only just beyond the lip, after verifying
            // that even the final column has a real, reachable lower tread.
            double pastLip = Math.abs(rear + run - (sign > 0 ? end : end + 1));
            return previous > feet && Math.abs(previous - to.y) <= .05 && pastLip <= .5;
        }
    }
}
