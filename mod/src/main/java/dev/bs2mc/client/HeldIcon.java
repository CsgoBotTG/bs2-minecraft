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
record HeldIcon(int left, int top, int width, int height, int rotation, float gripX, float gripY,
                float centerX, float centerY, int span, List<Edge> edges) {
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
        int count = 0, minX = SIZE, maxX = 0, minY = SIZE, maxY = 0;
        for (int y = 0; y < SIZE; y++) for (int x = 0; x < SIZE; x++) {
            if ((pixel.applyAsInt(left + x, top + y) >>> 24) <= 100) continue;
            mask[y + 1][x + 1] = true;
            minX = Math.min(minX, x);
            maxX = Math.max(maxX, x + 1);
            minY = Math.min(minY, y);
            maxY = Math.max(maxY, y + 1);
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
            case 668, 669, 813, 719, 761 -> 225; // icons drawn with the tip down
            case 426 -> -45;
            case 687 -> 30; // shank of the anchor
            // Lay bows and firearms with the arrow or barrel pointing left, butt down.
            case 427, 428, 779, 633 -> 45;
            case 153, 634, 706, 707 -> -45;
            case 655 -> 180;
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
        double target = low - Math.min(3.2, (low - high) * .18);
        float gx = 0, gy = 0;
        int samples = 0;
        for (int y = 0; y < SIZE; y++) for (int x = 0; x < SIZE; x++) {
            if (mask[y + 1][x + 1] && Math.abs(y * cos - x * sin - target) < 1.5) {
                gx += x + .5F;
                gy += y + .5F;
                samples++;
            }
        }
        float cx = (minX + maxX) * .5F, cy = (minY + maxY) * .5F;
        // The extremity of a bow is the string, not its riser. Likewise the barrel of a pistol,
        // the axe blade and the ball of the flail can extend past the actual handhold.
        var pivot = switch (index) {
            case 285 -> new Pivot(19.5F, 17.5F);
            case 427, 428 -> new Pivot(6, 6);
            case 779 -> new Pivot(9, 9);
            case 426 -> new Pivot(18, 16);
            case 687 -> new Pivot(6, 20);
            case 633 -> new Pivot(14, 15);
            case 153, 634 -> new Pivot(17, 8);
            case 706, 707 -> new Pivot(15, 13);
            case 655 -> new Pivot(9, 14);
            default -> samples > 0 ? new Pivot(gx / samples, gy / samples) : new Pivot(cx, cy);
        };
        // Averaging disjoint runs (e.g. a hooked blade) can put the wrist in transparent air.
        if (!mask[(int) pivot.y + 1][(int) pivot.x + 1]) pivot = pivot.onInk(mask);
        return new HeldIcon(left, top, width, height, rotation, pivot.x, pivot.y, cx, cy,
                Math.max(maxX - minX, maxY - minY), List.copyOf(edges));
    }

    private record Pivot(float x, float y) {
        Pivot onInk(boolean[][] mask) {
            float best = Float.POSITIVE_INFINITY;
            int px = 0, py = 0;
            for (int j = 0; j < SIZE; j++) for (int i = 0; i < SIZE; i++) {
                if (!mask[j + 1][i + 1]) continue;
                float dx = i + .5F - x, dy = j + .5F - y;
                if (dx * dx + dy * dy < best) {
                    best = dx * dx + dy * dy;
                    px = i;
                    py = j;
                }
            }
            return new Pivot(px + .5F, py + .5F);
        }
    }

    void submit(Identifier atlas, PoseStack stack, SubmitNodeCollector collector, int light, boolean byHandle) {
        if (byHandle) stack.mulPose(Axis.ZP.rotationDegrees(rotation));
        stack.translate(byHandle ? -gripX : -centerX, byHandle ? gripY : centerY, 0);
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
