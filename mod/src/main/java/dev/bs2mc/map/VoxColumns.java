package dev.bs2mc.map;

import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.Arrays;

/** The solid shell, collision barriers and scenery that a .vox requests on the server.
 * One bit per height within a 64-block slice. The client can intentionally omit invisible faces,
 * so derive the shell from solid runs, never from the render mesh. */
final class VoxColumns {
    private final VoxMap map;
    private final int row;
    private final long[] solid, props;
    private final LongOpenHashSet lamps = new LongOpenHashSet();
    private int bottom, next;
    private long valid;

    VoxColumns(VoxMap map) {
        this.map = map;
        bottom = map.y0;
        row = map.sx+2;
        solid = new long[row*(map.sz+2)]; // empty rim: border blocks are exposed
        props = new long[map.sx*map.sz];
        for (var q : map.free) if (q.lit()) lamps.add(VoxMap.key(q.x(),q.y(),q.z()));
    }

    /** Mask of [start,end), clipped to this slice. Shifting by 64 would wrap around in Java. */
    static long span(int start, int end) {
        if (start >= 64 || end <= 0 || start >= end) return 0;
        return (-1L << Math.max(0,start)) & (-1L >>> Math.max(0,64-end));
    }

    @FunctionalInterface
    interface Visitor {
        void visit(int x, int z, int bottom);
    }

    /** Stop only between columns, never halfway through a 64-block mask. */
    boolean advance(int limit, Visitor visitor) {
        int end = map.y0+map.sy+MapBuilder.CLEAR;
        while (bottom < end && limit-- > 0) {
            if (next == 0) slice(bottom,end);
            visitor.visit(next % map.sx, next / map.sx, bottom);
            if (++next == props.length) {
                next = 0;
                bottom += 64;
            }
        }
        return bottom >= end;
    }

    void slice(int y, int end) {
        bottom = y;
        valid = span(0,end-y);
        for (int z=0;z<map.sz;z++) for (int x=0;x<map.sx;x++) {
            var runs = map.runs(x,z);
            long bits = 0;
            for (int i=0;i<runs.length;i+=2) bits |= span(runs[i]-y,runs[i+1]-y);
            solid[(z+1)*row+x+1] = bits;
        }
        Arrays.fill(props,0);
        for (var q : map.free) {
            int dy=q.y()-y;
            if (dy>=0 && dy<64 && q.x()>=0 && q.x()<map.sx && q.z()>=0 && q.z()<map.sz)
                props[q.z()*map.sx+q.x()] |= 1L << dy;
        }
    }

    /** Reused by the build loop until the next column. */
    long tiles, barriers, scenery;

    long column(int x, int z, boolean blocked, boolean clearOld) {
        int i = (z+1)*row+x+1;
        long here=solid[i];
        long below=here<<1, above=here>>>1;
        if ((here&1)!=0 && map.isSolid(x,bottom-1,z)) below |= 1;
        if (here<0 && map.isSolid(x,bottom+64,z)) above |= Long.MIN_VALUE;
        long buried = above & below & solid[i-1] & solid[i+1] & solid[i-row] & solid[i+row];
        tiles = here & ~buried;
        scenery = props[z*map.sx+x] & ~here;
        barriers = 0;
        if (blocked) {
            int top=map.top(x/MapLayout.BLOCKS,z/MapLayout.BLOCKS);
            if (top!=VoxMap.NO_TOP) barriers = span(top+1-bottom,top+1-bottom+MapBuilder.SHUT) & ~here;
        }
        return clearOld ? valid : (tiles|scenery|barriers)&valid;
    }

    // MapWorld.supportCell places a 6x6 invisible floor around either credits entrance.
    // An old layout can be rebuilt in the background after a reader has already logged in.
    boolean creditsSupport(int x, int y, int z) {
        if (map.mapId != 121 || y != -1 || map.top(x / MapLayout.BLOCKS, z / MapLayout.BLOCKS) != VoxMap.NO_TOP)
            return false;
        int dx = x - (14 * MapLayout.BLOCKS + 1);
        if (dx < -3 || dx >= 3) return false;
        for (int row = 12; row <= 13; row++) {
            int dz = z - (row * MapLayout.BLOCKS + 1);
            if (dz >= -3 && dz < 3 && map.top(14, row) == VoxMap.NO_TOP) return true;
        }
        return false;
    }

    boolean lit(int x, int y, int z) {
        return !lamps.isEmpty() && lamps.contains(VoxMap.key(x,y,z));
    }
}
