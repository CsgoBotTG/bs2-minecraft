package dev.bs2mc.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.bs2mc.map.MapLayout;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;

/**
 * The fog round a boss arena (VR arena.js: a curtain of drifting wisps, thick at the floor, thinning out toward the
 * top; a dense sheet and a thin one just before it). Here: a ring of see-through quads, both sides drawn, whose
 * thickness drifts round the ring.
 */
final class FogWall {
    private FogWall() {}

    /** Blocks high; quads round the ring. */
    private static final float HEIGHT = 6.0F;
    private static final int SEGMENTS = 120;
    private static final int RGB = 0xD8DCE2;

    /**
     * @param ox oy oz the arena's middle (floor), as offsets from where the pose stands (the boss's feet)
     * @param time seconds, for the drift
     */
    static void submit(double x, double y, double z, float ox, float oy, float oz, float radius, float time, PoseStack poseStack, SubmitNodeCollector collector) {
        if (radius <= 0) return;
        var map = ClientMaps.at((int) Math.floor(x), (int) Math.floor(z));
        // (no depth written: the near fog does not hide the far fog behind it in stripes)
        collector.submitCustomGeometry(poseStack, RenderTypes.entityTranslucentEmissive(Telegraph.white()), (pose, buffer) -> {
            sheet(buffer, pose, map, x, y, z, ox, oy - 0.5F, oz, radius, 0.9F, time, 0.0F);
            sheet(buffer, pose, map, x, y, z, ox, oy - 0.5F, oz, radius - (float) dev.bs2mc.entity.Bs2Enemy.FOG_INSET, 0.45F, -time * 1.3F, 2.1F);
        });
    }

    private static void sheet(VertexConsumer b, PoseStack.Pose pose, MapLayout map, double x, double y, double z,
                              float cx, float y0, float cz, float r, float alpha,
                              float time, float phase) {
        float last = y0 + rise(map, x + r, y, z);
        float first = last;
        for (int i = 0; i < SEGMENTS; i++) {
            float a0 = (float) (2 * Math.PI * i / SEGMENTS), a1 = (float) (2 * Math.PI * (i + 1) / SEGMENTS);
            float x0 = cx + (float) Math.cos(a0) * r, z0 = cz + (float) Math.sin(a0) * r;
            float x1 = cx + (float) Math.cos(a1) * r, z1 = cz + (float) Math.sin(a1) * r;
            int bottom0 = argb(alpha * drift(a0, time, phase)), bottom1 = argb(alpha * drift(a1, time, phase));
            int top = argb(0.0F);
            // both faces: seen from inside and from outside
            float next = i + 1 == SEGMENTS ? first : y0 + rise(map, x + (x1 - cx), y, z + (z1 - cz));
            quad(b, pose, x0, z0, x1, z1, last, next, bottom0, bottom1, top);
            quad(b, pose, x1, z1, x0, z0, next, last, bottom1, bottom0, top);
            last = next;
        }
    }

    private static float rise(MapLayout map, double x, double y, double z) {
        if (map == null) return 0;
        int top = map.top(map.cellX((int) Math.floor(x)), map.cellY((int) Math.floor(z)));
        return Telegraph.rise(top, y);
    }

    /** How thick the fog is at this angle now: wisps drifting round the ring. */
    private static float drift(float a, float time, float phase) {
        double w = 0.75 + 0.2 * Math.sin(a * 4 + time * 0.5 + phase) + 0.05 * Math.sin(a * 7 - time * 0.8 + phase * 2);
        return (float) Math.max(0.2, Math.min(1.0, w));
    }

    private static void quad(VertexConsumer b, PoseStack.Pose pose, float x0, float z0, float x1, float z1, float y0, float y1,
                             int c0, int c1, int top) {
        vertex(b, pose, x0, y0, z0, c0);
        vertex(b, pose, x1, y1, z1, c1);
        vertex(b, pose, x1, y1 + HEIGHT, z1, top);
        vertex(b, pose, x0, y0 + HEIGHT, z0, top);
    }

    private static void vertex(VertexConsumer b, PoseStack.Pose pose, float x, float y, float z, int color) {
        b.addVertex(pose, x, y, z).setColor(color).setUv(0.5F, 0.5F).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(pose, 0, 1, 0);
    }

    private static int argb(float alpha) {
        return Math.round(Math.max(0, Math.min(1, alpha)) * 255) << 24 | RGB;
    }
}
