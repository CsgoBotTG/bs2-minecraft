package dev.bs2mc.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.IntBinaryOperator;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;

/** A thin extrusion of the player's own 24px IconSet cell, with a grip near the handle. */
record HeldIcon(int left, int top, int width, int height, int rotation, float gripX, float gripY, List<Edge> edges) {
    private static final int SIZE = 24;
    private static final Map<Integer, HeldIcon> CACHE = new HashMap<>();

    static void clear() { CACHE.clear(); }

    static HeldIcon get(Identifier atlas, int index) {
        if (index <= 0) return null;
        if (CACHE.containsKey(index)) return CACHE.get(index);
        if (!(Minecraft.getInstance().getTextureManager().getTexture(atlas) instanceof DynamicTexture texture)) return null;
        var image = texture.getPixels();
        if (image == null) return null;
        var icon = read(index, image.getWidth(), image.getHeight(), image::getPixel);
        CACHE.put(index, icon);
        return icon;
    }

    record Edge(int x, int y, int dx, int dy, float u, float v) {}

    static HeldIcon read(int index, int width, int height, IntBinaryOperator pixel) {
        int cols = width / SIZE;
        if (index <= 0 || index >= cols * (height / SIZE)) return null;
        int left = index % cols * SIZE, top = index / cols * SIZE;
        boolean[][] mask = new boolean[SIZE + 2][SIZE + 2];
        double xx = 0, yy = 0, xy = 0, sx = 0, sy = 0;
        int count = 0;
        for (int y = 0; y < SIZE; y++) for (int x = 0; x < SIZE; x++) {
            if ((pixel.applyAsInt(left + x, top + y) >>> 24) <= 100) continue;
            mask[y + 1][x + 1] = true;
            sx += x;
            sy += y;
            xx += x * x;
            yy += y * y;
            xy += x * y;
            count++;
        }
        if (count < 6) return null;
        // VR weapons.js uses the long axis, rounded to the closest eighth turn. Y grows down here.
        double angle = .5 * Math.atan2(2 * (xy - sx * sy / count), xx - yy - (sx * sx - sy * sy) / count);
        int axis = (int) Math.round(angle * 4 / Math.PI) * 45;
        int rotation = switch (index) {
            case 668, 669, 813, 719, 761, 153 -> 225; // icons drawn with the tip down
            case 427, 428, 779, 426 -> -45;
            case 407, 408 -> 0;
            default -> Math.abs(axis) == 45 ? -axis : 0;
        };
        double sin = Math.sin(Math.toRadians(rotation)), cos = Math.cos(Math.toRadians(rotation));
        var edges = new ArrayList<Edge>();
        double low = -40, high = 40;
        for (int y = 0; y < SIZE; y++) for (int x = 0; x < SIZE; x++) {
            if (!mask[y + 1][x + 1]) continue;
            double projection = y * cos - x * sin;
            low = Math.max(low, projection);
            high = Math.min(high, projection);
            float u = (left + x + .5F) / width, v = (top + y + .5F) / height;
            if (!mask[y][x + 1]) edges.add(new Edge(x, y, 1, 0, u, v));
            if (!mask[y + 2][x + 1]) edges.add(new Edge(x + 1, y + 1, -1, 0, u, v));
            if (!mask[y + 1][x]) edges.add(new Edge(x, y + 1, 0, -1, u, v));
            if (!mask[y + 1][x + 2]) edges.add(new Edge(x + 1, y, 0, 1, u, v));
        }
        // Centre the fist on actual painted pixels, including short or off-centre handles.
        double target = low - (low - high) * .16;
        float gx = 0, gy = 0;
        int samples = 0;
        for (int y = 0; y < SIZE; y++) for (int x = 0; x < SIZE; x++) {
            if (mask[y + 1][x + 1] && Math.abs(y * cos - x * sin - target) < 1.5) {
                gx += x + .5F;
                gy += y + .5F;
                samples++;
            }
        }
        return new HeldIcon(left, top, width, height, rotation, samples == 0 ? 12 : gx / samples,
                samples == 0 ? 12 : gy / samples, List.copyOf(edges));
    }

    void submit(Identifier atlas, PoseStack stack, SubmitNodeCollector collector, int light, boolean weapon) {
        if (weapon) stack.mulPose(Axis.ZP.rotationDegrees(rotation));
        stack.translate(weapon ? -gripX : -12, weapon ? gripY : 12, 0);
        collector.submitCustomGeometry(stack, RenderTypes.entityCutout(atlas), (pose, buffer) -> {
            float u = (float) left / width, v = (float) top / height;
            float u1 = (float) (left + SIZE) / width, v1 = (float) (top + SIZE) / height;
            for (int side = 1; side >= -1; side -= 2) {
                int a = side > 0 ? 0 : SIZE, b = SIZE - a;
                float ua = side > 0 ? u : u1, ub = side > 0 ? u1 : u;
                vertex(buffer, pose, a, SIZE, side, ua, v1, light, 0, 0, side);
                vertex(buffer, pose, b, SIZE, side, ub, v1, light, 0, 0, side);
                vertex(buffer, pose, b, 0, side, ub, v, light, 0, 0, side);
                vertex(buffer, pose, a, 0, side, ua, v, light, 0, 0, side);
            }
            for (var edge : edges) {
                int x = edge.x, y = edge.y, dx = edge.dx, dy = edge.dy;
                vertex(buffer, pose, x, y, 1, edge.u, edge.v, light, dy, dx, 0);
                vertex(buffer, pose, x + dx, y + dy, 1, edge.u, edge.v, light, dy, dx, 0);
                vertex(buffer, pose, x + dx, y + dy, -1, edge.u, edge.v, light, dy, dx, 0);
                vertex(buffer, pose, x, y, -1, edge.u, edge.v, light, dy, dx, 0);
            }
        });
    }

    private static void vertex(VertexConsumer buffer, PoseStack.Pose pose, int x, int y, int z,
                               float u, float v, int light, int nx, int ny, int nz) {
        buffer.addVertex(pose, x, -y, z * .7F).setColor(-1).setUv(u, v)
                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, nx, ny, nz);
    }
}
