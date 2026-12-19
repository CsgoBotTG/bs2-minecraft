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
                panels.add(new Panel(floor(side,start,edge), floor(side,end,edge),
                        new Point(side,2,end,0xFF020104), new Point(side,2,start,0xFF020104)));
            }
        }
        return List.copyOf(panels);
    }
}
