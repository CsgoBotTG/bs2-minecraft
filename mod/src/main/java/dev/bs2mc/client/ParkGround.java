package dev.bs2mc.client;

import dev.bs2mc.map.VoxMap;
import net.neoforged.neoforge.client.model.quad.BakedColors;

/** Ground colours shared at block corners. No new sprites, geometry or per-frame work. */
final class ParkGround {
    private static final int SIZE = 150;
    private static final int STRIDE = SIZE + 1;
    private final int[] colours = new int[STRIDE * STRIDE];

    static ParkGround create(VoxMap map) {
        return map.mapId == 6 && map.sx == SIZE && map.sz == SIZE ? new ParkGround(map.free) : null;
    }

    ParkGround(Iterable<VoxMap.Free> props) {
        var shade = new float[colours.length];
        var light = new float[colours.length];
        for (var prop : props) {
            var p = prop.pos();
            float x = prop.x() + (p[0] + p[6]) / 2;
            float y = prop.y() + (p[1] + p[7]) / 2;
            float z = prop.z() + (p[2] + p[8]) / 2;
            if (prop.lit()) {
                spot(light, x, z, 6, 0.34F);
            } else if (prop.bothSides() && Math.abs(prop.normal()[1]) < 0.1F && y >= 0.8F && y <= 1.1F) {
                // A tree's two crossed planes share a single footprint.
                spot(shade, x, z, 4.5F, 0.33F);
                spot(shade, x, z, 1.8F, 0.58F);
            }
        }
        // 6/e5 is stationary on its only page, centred on cell (37,54).
        spot(shade, 75, 109, 5.1F, 0.78F);
        for (int z = 0; z <= SIZE; z++) {
            for (int x = 0; x <= SIZE; x++) {
                int i = z * STRIDE + x;
                double patches = Math.sin(x * 0.31 + z * 0.23) * Math.sin(z * 0.45 - x * 0.17)
                        + 0.55 * Math.cos(x * 0.62 - z * 0.49);
                double value = (0.72 + patches * 0.075) * (1 - shade[i]);
                colours[i] = 0xFF000000 | channel(value * 0.87 + light[i]) << 16
                        | channel(value + light[i] * 0.79) << 8 | channel(value * 1.08 + light[i] * 0.53);
            }
        }
    }

    private static int channel(double v) {
        return Math.clamp((int) (v * 255), 0, 255);
    }

    private static void spot(float[] field, float x, float z, float radius, float power) {
        for (int b = Math.max(0, (int) (z - radius)); b <= Math.min(SIZE, z + radius); b++) {
            for (int a = Math.max(0, (int) (x - radius)); a <= Math.min(SIZE, x + radius); a++) {
                float distance = (x-a)*(x-a) + (z-b)*(z-b);
                float t = Math.max(0, 1 - distance / (radius * radius));
                int i = b * STRIDE + a;
                field[i] = Math.max(field[i], power * t * t);
            }
        }
    }

    BakedColors surface(int x, int y, int z) {
        if (y != -1 || x < 0 || z < 0 || x >= SIZE || z >= SIZE) return BakedColors.DEFAULT;
        int n = z * STRIDE + x;
        // TileModel.CUBE[UP] runs NW, SW, SE, NE.
        return BakedColors.of(colours[n], colours[n + STRIDE], colours[n + STRIDE + 1], colours[n + 1]);
    }
}
