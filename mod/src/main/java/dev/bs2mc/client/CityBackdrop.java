package dev.bs2mc.client;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/** Static, unreachable silhouettes outside each Lutwidge map. All units are blocks. */
final class CityBackdrop {
    private CityBackdrop() {}

    record Point(float x, float y, float z, int colour) {}
    record Panel(Point a, Point b, Point c, Point d) {}
    record Row(List<Panel> panels, boolean eastWest, float depth, int colour) {
        Point at(float x, float y, int tint) {
            return eastWest ? new Point(x, y, depth, tint) : new Point(depth, y, x, tint);
        }

        void strip(float x, float w, float y, float l, float r, int base, int top) {
            panels.add(new Panel(at(x, y, base), at(x+w, y, base), at(x+w, r, top), at(x, l, top)));
        }

        void roofs(float from, float to, Random rnd, boolean far) {
            for (float x = from; x < to;) {
                float w = Math.min(9 + rnd.nextInt(11), to - x);
                float y = (far ? 19 : 9) + rnd.nextInt(far ? 14 : 9);
                boolean tower = w > 7 && rnd.nextInt(far ? 5 : 10) == 0;
                if (tower) y += far ? 12 : 5;
                float ridge = y + (tower ? 16 : 4 + rnd.nextInt(6));
                float shoulder = tower ? 0.45F : rnd.nextBoolean() ? 0.5F : 0.24F;
                int roof = colour + (rnd.nextBoolean() ? 0x020202 : 0);
                strip(x, w, -24, y, y, colour, colour);
                strip(x, w, -62, -24, -24, 0xFF1E1822, colour);
                strip(x, w*shoulder, y, y, ridge, roof, roof);
                if (shoulder < 0.5F) strip(x+w*shoulder, w*(1-2*shoulder), y, ridge, ridge, roof, roof);
                strip(x+w*(1-shoulder), w*shoulder, y, ridge, y, roof, roof);
                if (!tower && w > 6 && rnd.nextBoolean()) {
                    float top = ridge + 1 + rnd.nextInt(3);
                    strip(x+1.6F, 1, y, top, top, roof, roof);
                    strip(x+1.4F, 1.4F, top, top+0.4F, top+0.4F, roof, roof);
                }
                if (!far && w > 8 && rnd.nextInt(6) == 0) {
                    // Recessed, dim amber. Offset from the façade to avoid depth flicker.
                    var windows = new Row(panels, eastWest, depth - Math.copySign(0.25F, depth), 0);
                    for (int i = 0; i < 2; i++) {
                        windows.strip(x+2+i*1.1F, 0.8F, y-4, y-2, y-2, 0xFF574137, 0xFF362C28);
                    }
                }
                x += w;
            }
        }
    }

    static boolean city(int id) { return id == 2 || id == 3 || id == 4 || id == 5 || id == 8 || id == 58 || id == 130 || id == 153; }

    static List<Panel> build(int id, int width, int length) {
        return build(id, width, length, false);
    }

    static List<Panel> build(int id, int width, int length, boolean skyDome) {
        if (!city(id)) return List.of();
        var out = new ArrayList<Panel>();
        var random = new Random(id);
        for (boolean alongX : new boolean[]{true, false}) {
            float span = alongX ? width : length;
            for (int sign : new int[]{-1, 1}) {
                float edge = sign < 0 ? 0 : alongX ? length : width;
                if (!skyDome) {
                    var sky = new Row(out, alongX, edge + sign*74, 0);
                    sky.strip(-74, span+148, -40, 4, 4, 0xFF1E1920, 0xFF56434C);
                    sky.strip(-74, span+148, 4, 60, 60, 0xFF56434C, 0xFF211B29);
                    sky.strip(-74, span+148, 60, 130, 130, 0xFF211B29, 0xFF1E1822);
                }
                new Row(out, alongX, edge + sign*52, 0xFF28232D).roofs(-52, span+52, random, true);
                new Row(out, alongX, edge + sign*28, 0xFF15131B).roofs(-28, span+28, random, false);
            }
        }
        return List.copyOf(out);
    }
}
