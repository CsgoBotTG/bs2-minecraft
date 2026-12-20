package dev.bs2mc.client;

import dev.bs2mc.client.CityBackdrop.Panel;
import dev.bs2mc.client.CityBackdrop.Point;
import java.util.ArrayList;
import java.util.List;

/** 175 is a single black strip surrounded by impassable black tiles. Keep the
 * void, but show the actual two-block width during the approach and T309. */
final class LastCorridor {
    static final List<Panel> PANELS = build();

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

    private static List<Panel> build() {
        var panels = new ArrayList<Panel>();
        for (int z = 0; z < 50; z += 2) {
            double glow = Math.exp(-Math.pow((z - 6) / 5.0, 2));
            int centre = 0xFF17131D + (int)(glow * 30) * 0x010101;
            int edge = 0xFF08060D;
            int thread = 0xFF4E394F + (int)(glow * 50) * 0x010101;
            for (int sign : new int[]{-1, 1}) {
                float side = 21 + sign * .996F;
                float in = side - sign * .085F;
                float start = sign > 0 ? z : z+2, end = sign > 0 ? z+2 : z;
                panels.add(new Panel(floor(21,start,centre), floor(21,end,centre),
                        floor(in,end,edge), floor(in,start,edge)));
                panels.add(new Panel(floor(in,start,thread), floor(in,end,edge),
                        floor(side,end,edge), floor(side,start,thread)));
                if (z % 4 == 0 && z < 48) side(panels, side, sign > 0 ? z : z+4, sign);
                if (z == 48) panels.add(new Panel(floor(side,start,edge), floor(side,end,edge),
                        new Point(side,12,end,0xFF020104), new Point(side,12,start,0xFF020104)));
            }
        }
        return List.copyOf(panels);
    }
}
