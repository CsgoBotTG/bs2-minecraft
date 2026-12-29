package dev.bs2mc.client;

import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.bs2mc.map.MapLayout;
import dev.bs2mc.map.VoxMap;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.neoforged.neoforge.client.event.SubmitCustomGeometryEvent;
import net.neoforged.neoforge.client.model.quad.BakedColors;
import org.joml.Matrix4f;

/** Ground colours and the static scenery visible across the horizontal loop of map 6. */
final class ParkGround {
    // One block beyond the end of the park mist. The strip is baked once with the edge blocks.
    static final int DEPTH = 50;
    private static final int SIZE = 150;
    private static final int STRIDE = SIZE + 1;
    private final int[] colours = new int[STRIDE * STRIDE];

    private record Lamp(float x, float y, float z) {}
    private final List<Lamp> lamps = new ArrayList<>();
    private final Map<Integer, List<VoxMap.Free>> across = new HashMap<>();

    static ParkGround create(VoxMap map) {
        return map.mapId == 6 && map.sx == SIZE && map.sz == SIZE ? new ParkGround(map.free) : null;
    }

    ParkGround(Iterable<VoxMap.Free> props) {
        var shade = new float[colours.length];
        var light = new float[colours.length];
        var wear = new float[colours.length];
        // The two long sight lines with no intermediate lamps. Keep the rest
        // of the maze, including the false turns, in unbroken grass.
        // On row 48, negative X continues west from cell 0 into cell 74.
        trail(wear, 6, 55, 5, 50, 5, 48, 1, 48, -5, 49, -10, 48, -15, 48, -16, 46, -16, 42);
        trail(wear, 29, 32, 26, 31, 26, 25, 26, 19, 27, 15, 28, 12, 29, 10);
        for (var prop : props) {
            int edge = prop.x() < DEPTH ? SIZE - 1 : prop.x() >= SIZE - DEPTH ? 0 : -1;
            if (edge >= 0 && prop.z() >= 0 && prop.z() < SIZE)
                across.computeIfAbsent(edge * SIZE + prop.z(), k -> new ArrayList<>()).add(prop);
            var p = prop.pos();
            float x = prop.x() + (p[0] + p[6]) / 2;
            float y = prop.y() + (p[1] + p[7]) / 2;
            float z = prop.z() + (p[2] + p[8]) / 2;
            if (prop.lit()) {
                spot(light, x, z, 7, 0.46F);
                // One east-facing pane per lantern, centred on an odd block coordinate.
                if (prop.normal()[0] > .99F) lamps.add(new Lamp(Math.round(x), y, z));
            } else if (!prop.bothSides() && y > 0 && y <= 0.35F) {
                // Contact shadows at the feet of the modelled trunks, rocks and posts.
                spot(shade, x, z, 2.4F, 0.43F);
            } else if (prop.bothSides() && Math.abs(prop.normal()[1]) < 0.1F && y >= 0.8F && y <= 1.1F) {
                // A tree's two crossed planes share a single footprint.
                spot(shade, x, z, 4.5F, 0.33F);
                spot(shade, x, z, 1.8F, 0.58F);
            }
        }
        // 6/e5 is stationary on its only page, centred on cell (37,54).
        spot(shade, 75, 109, 5.1F, 0.78F);
        for (int z = 0; z <= SIZE; z++) {
            for (int x = 0; x < SIZE; x++) {
                int i = z * STRIDE + x;
                double patches = Math.sin(x * 0.31 + z * 0.23) * Math.sin(z * 0.45 - x * 0.17)
                        + 0.55 * Math.cos(x * 0.62 - z * 0.49);
                double value = (0.72 + patches * 0.075) * (1 - shade[i]);
                double worn = wear[i] * (1 + patches * .17);
                colours[i] = 0xFF000000 | channel(value * (0.87 + worn * .45) + light[i]) << 16
                        | channel(value * (1 + worn * .16) + light[i] * 0.79) << 8
                        | channel(value * (1.08 - worn * .2) + light[i] * 0.53);
            }
            colours[z * STRIDE + SIZE] = colours[z * STRIDE];
        }
    }

    List<VoxMap.Free> across(int edge, int z) {
        return across.getOrDefault(edge * SIZE + z, List.of());
    }

    // Nearest copy in the horizontal loop. Fade before the terrain disappears in mist.
    static float offset(float dx) {
        return dx - SIZE * Math.round(dx / SIZE);
    }

    static float intensity(float distance) {
        return Math.clamp((distance - 2) / 6, 0F, 1F) * Math.clamp((49 - distance) / 20, 0F, 1F);
    }

    static void glow(SubmitCustomGeometryEvent event, MapLayout map) {
        if (!map.vox() || !Bs2ClientConfig.TORCH_GLOW.get()) return;
        var cached = ClientVox.get(map.mapId());
        if (cached == null || cached.ground == null || cached.ground.lamps.isEmpty()) return;
        var pos = event.getLevelRenderState().cameraRenderState.pos;
        float x = (float) (pos.x - map.ox()), y = (float) (pos.y - map.oy()), z = (float) (pos.z - map.oz());
        event.getSubmitNodeCollector().submitCustomGeometry(event.getPoseStack(), RenderTypes.debugQuads(), (pose, out) -> {
            for (var lamp : cached.ground.lamps) {
                float dx = offset(lamp.x - x), dz = lamp.z - z, dy = lamp.y - y;
                float distance = (float) Math.sqrt(dx * dx + dz * dz);
                if (distance < .5F) continue;
                float gain = intensity((float) Math.sqrt(distance * distance + dy * dy));
                if (gain <= 0) continue;
                // Face the viewer. Depth testing hides the glow behind trees and the lantern frame.
                for (int i = 0; i < 12; i++) {
                    for (int ring = 0; ring < 3; ring++) {
                        point(out, pose.pose(), dx, dy, dz, distance, gain, i, ring);
                        point(out, pose.pose(), dx, dy, dz, distance, gain, i, ring + 1);
                        point(out, pose.pose(), dx, dy, dz, distance, gain, i + 1, ring + 1);
                        point(out, pose.pose(), dx, dy, dz, distance, gain, i + 1, ring);
                    }
                }
            }
        });
    }

    private static final float[] WAVE = {0, .5F, .866F, 1, .866F, .5F, 0, -.5F, -.866F, -1, -.866F, -.5F};
    private static final float[] RADIUS = {0, .51F, 1.08F, 1.92F};
    private static final int[] ALPHA = {156, 96, 27, 0};

    private static void point(VertexConsumer out, Matrix4f pose, float x, float y, float z,
                              float distance, float gain, int i, int ring) {
        float side = WAVE[(i + 3) % 12] * RADIUS[ring] / distance;
        float up = WAVE[i % 12] * RADIUS[ring];
        out.addVertex(pose, x - z * side, y + up, z + x * side)
                .setColor(255, 168, 64, Math.round(ALPHA[ring] * gain));
    }

    private static int channel(double v) {
        return Math.clamp((int) (v * 255), 0, 255);
    }

    // Stamp at block intervals into the same wrapped vertex grid as the
    // contact shadows. The far side of the crossing uses these exact colours.
    private static void trail(float[] wear, int... cells) {
        for (int i = 2; i < cells.length; i += 2) {
            int x = 2 * cells[i - 2] + 1, z = 2 * cells[i - 1] + 1;
            int dx = 2 * cells[i] + 1 - x, dz = 2 * cells[i + 1] + 1 - z;
            int steps = Math.max(Math.abs(dx), Math.abs(dz));
            for (int j = 0; j <= steps; j++) {
                float t = (float) j / steps;
                spot(wear, x + dx * t, z + dz * t, 2.7F, 1F);
            }
        }
    }

    private static void spot(float[] field, float x, float z, float radius, float power) {
        for (int b = Math.max(0, (int) (z - radius)); b <= Math.min(SIZE, z + radius); b++) {
            for (int a = (int) (x - radius); a <= x + radius; a++) {
                float distance = (x-a)*(x-a) + (z-b)*(z-b);
                float t = Math.max(0, 1 - distance / (radius * radius));
                int i = b * STRIDE + Math.floorMod(a, SIZE);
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
