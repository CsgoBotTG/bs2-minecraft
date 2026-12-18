package dev.bs2mc.client;

import dev.bs2mc.client.CityBackdrop.Panel;
import dev.bs2mc.client.CityBackdrop.Point;
import dev.bs2mc.client.CityBackdrop.Row;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/** The same treeline beyond the witch's garden, seen again in storm light. */
final class CottageBackdrop {
    private CottageBackdrop() {}

    static boolean outside(int id) { return id == 20 || id == 70; }

    static List<Panel> build(int id, int width, int length) {
        if (!outside(id)) return List.of();
        boolean storm = id == 70;
        int horizon = storm ? 0xFF59646B : 0xFFA78577;
        int clouds = storm ? 0xFF313848 : 0xFF514452;
        int night = storm ? 0xFF11141F : 0xFF1E1C2B;
        var out = new ArrayList<Panel>();
        // Centre each view on the approach, even though the two clearings have different sizes.
        for (int side = 0; side < 4; side++) {
            boolean alongX = side < 2;
            int sign = side % 2 == 0 ? -1 : 1;
            int edge = sign < 0 ? 0 : alongX ? length : width;
            int span = alongX ? width : length;
            var sky = new Row(out, alongX, edge + sign*60, 0);
            sky.strip(-60, span+120, -40, 8, 8, night, horizon);
            sky.strip(-60, span+120, 8, 40, 40, horizon, clouds);
            sky.strip(-60, span+120, 40, 96, 96, clouds, night);
            for (int layer = 0; layer < 2; layer++) {
                int offset = layer == 0 ? 42 : 22;
                int tint = layer == 0 ? (storm ? 0xFF28323D : 0xFF453A43) : (storm ? 0xFF141C25 : 0xFF182127);
                var row = new Row(out, alongX, edge + sign*offset, tint);
                var rng = new Random(3547L + side*29L + layer);
                row.strip(-offset, span+2*offset, -40, 5, 5, night, tint);
                // Overlapping boughs, broken tips. Keep each tree inside its own strip.
                for (float x = span/2F-90; x < span+offset;) {
                    float w = 3 + rng.nextFloat()*5;
                    float h = (layer == 0 ? 13 : 7) + rng.nextFloat()*12;
                    if (x+w > -offset) {
                        row.strip(x+w*.46F, w*.08F, 5, h*.83F, h*.83F, tint, tint);
                        for (int i = 0; i < 3; i++) {
                            float lo = 4.5F+(h-4.5F)*(.22F*i);
                            float hi = 4.5F+(h-4.5F)*(.56F+.22F*i);
                            float inset = w*.093F*i;
                            float mid = w*(.45F+.1F*rng.nextFloat());
                            row.strip(x+inset, mid-inset, lo, lo, hi, tint, tint);
                            row.strip(x+mid, w-inset-mid, lo, hi, lo, tint, tint);
                        }
                    }
                    x += w;
                }
            }
        }
        out.add(new Panel(new Point(-60,96,-60,night), new Point(width+60,96,-60,night),
                new Point(width+60,96,length+60,night), new Point(-60,96,length+60,night)));
        return List.copyOf(out);
    }
}
