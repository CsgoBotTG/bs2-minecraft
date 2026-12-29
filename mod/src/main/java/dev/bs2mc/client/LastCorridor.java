package dev.bs2mc.client;

import dev.bs2mc.client.CityBackdrop.Panel;
import dev.bs2mc.client.CityBackdrop.Point;
import dev.bs2mc.map.MapLayout;
import java.util.AbstractList;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/** Trace the actual black floor, including on servers still using the narrow 175. */
final class LastCorridor {
    private static final List<Panel> LANE = build(false);
    private static final List<Panel> ARENA = build(true);

    // WorldAtmosphere submits a static batch. Snapshot the server placement
    // once per draw, including when switching worlds without a client restart.
    static final List<Panel> PANELS = new AbstractList<>() {
        private List<Panel> current() { return panels(ClientMaps.find(175)); }
        public Iterator<Panel> iterator() { return current().iterator(); }
        public int size() { return current().size(); }
        public Panel get(int i) { return current().get(i); }
    };

    static List<Panel> panels(MapLayout map) {
        if (map == null || !map.vox() || map.width() != 23 || map.height() != 25) return LANE;
        int floor = map.oy() - 1;
        return map.top(8,4) == floor && map.top(12,4) == floor
                && map.top(9,9) == floor && map.top(11,9) == floor ? ARENA : LANE;
    }

    private LastCorridor() {}

    private static Point floor(float x, float z, int colour) {
        return new Point(x, .012F, z, colour);
    }

    // A soft four-block cadence gives a distance cue while backing away.
    // The seams stay on the wall so they cannot be mistaken for attack markers.
    private static void side(List<Panel> panels, float x, float z, int sign) {
        float[] depth = {0, .76F, 1.94F, 2F, 2.06F, 3.24F, 4};
        int[] light = {0, 3, 10, 31, 10, 3, 0};
        for (int i = 1; i < depth.length; i++) {
            float a = z + sign * depth[i-1], b = z + sign * depth[i];
            int left = 0xFF100B18 + light[i-1] * 0x010101;
            int right = 0xFF100B18 + light[i] * 0x010101;
            panels.add(new Panel(floor(x,a,0xFF08060D), floor(x,b,0xFF08060D),
                    new Point(x,1.3F,b,right), new Point(x,1.3F,a,left)));
            panels.add(new Panel(new Point(x,1.3F,a,left), new Point(x,1.3F,b,right),
                    new Point(x,5,b,0xFF020104), new Point(x,5,a,0xFF020104)));
        }
        panels.add(new Panel(new Point(x,5,z,0xFF020104), new Point(x,5,z+sign*4,0xFF020104),
                new Point(x,12,z+sign*4,0xFF020104), new Point(x,12,z,0xFF020104)));
    }

    private static int radius(int z) {
        if (z >= 2 && z < 14) return 5;
        if (z >= 16 && z < 24) return 3;
        return 1;
    }

    private static void endWall(List<Panel> panels, float x, float a, float b, boolean across) {
        float x1 = across ? a : x, x2 = across ? b : x;
        float z1 = across ? x : a, z2 = across ? x : b;
        var left = new Point(x1,1.3F,z1,0xFF241A2D);
        var right = new Point(x2,1.3F,z2,0xFF241A2D);
        panels.add(new Panel(floor(x1,z1,0xFF4E394F), floor(x2,z2,0xFF4E394F), right, left));
        panels.add(new Panel(left, right, new Point(x2,12,z2,0xFF020104), new Point(x1,12,z1,0xFF020104)));
    }

    private static List<Panel> build(boolean wide) {
        var panels = new ArrayList<Panel>();
        for (int z = 0; z < 50; z += 2) {
            double glow = Math.exp(-Math.pow((z - 6) / 5.0, 2));
            int centre = 0xFF17131D + (int)(glow * 30) * 0x010101;
            int edge = 0xFF08060D;
            int thread = 0xFF4E394F + (int)(glow * 50) * 0x010101;
            for (int sign : new int[]{-1, 1}) {
                int r = wide ? radius(z) : 1;
                float side = 21 + sign * (r - .004F);
                float in = side - sign * .085F;
                float start = sign > 0 ? z : z+2, end = sign > 0 ? z+2 : z;
                panels.add(new Panel(floor(21,start,centre), floor(21,end,centre),
                        floor(in,end,edge), floor(in,start,edge)));
                panels.add(new Panel(floor(in,start,thread), floor(in,end,edge),
                        floor(side,end,edge), floor(side,start,thread)));
                if (!wide || z >= 24) {
                    if (z % 4 == 0 && z < 48) side(panels, side, sign > 0 ? z : z+4, sign);
                    if (z == 48) panels.add(new Panel(floor(side,start,edge), floor(side,end,edge),
                            new Point(side,12,end,0xFF020104), new Point(side,12,start,0xFF020104)));
                    continue;
                }
                if (r == 1) {
                    endWall(panels,side,start,end,false);
                    continue;
                }
                if (radius(z-2) == 1) endWall(panels,z+.004F,21+sign*.996F,side,true);
                if (radius(z+2) == 1) endWall(panels,z+1.996F,side,21+sign*.996F,true);
                if ((z - (r == 5 ? 2 : 16)) % 4 == 0)
                    side(panels, side, sign > 0 ? z : z+4, sign);
            }
        }
        return List.copyOf(panels);
    }
}
