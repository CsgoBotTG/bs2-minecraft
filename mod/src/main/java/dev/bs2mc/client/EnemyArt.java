package dev.bs2mc.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.resources.Identifier;

/** A battle painting anchored at its feet. Map actors use the original VX character sheets. */
record EnemyArt(Identifier texture, float width, float height, float top, float bottom, float pivot,
                BattlerTextures.Views views) {
    float shadow() {
        return Math.clamp(width * .33F, .28F, .68F);
    }

    /** The same 90-degree rear cone as the quiet approach check. */
    static int view(double fx, double fz, double dx, double dz) {
        double forward = fx * dx + fz * dz;
        double right = fx * dz - fz * dx;
        if (forward < -Math.abs(right)) return 8;
        return forward >= Math.abs(right) ? 2 : right > 0 ? 6 : 4;
    }

    Identifier picture(int dir) {
        if (dir == 8 && views != null) return views.rear();
        if ((dir == 4 || dir == 6) && views != null && views.profile() != null) return views.profile();
        return texture;
    }

    static EnemyArt frame(Identifier texture, float h) {
        var px = BattlerTextures.size(texture);
        var trim = BattlerTextures.trim(texture);
        float height = h * trim.rise();
        float width = height * px[0] / (px[1] * (trim.bottom() - trim.top()));
        return new EnemyArt(texture, width, height, trim.top(), trim.bottom(),
                BattlerTextures.pivot(texture), BattlerTextures.views(texture));
    }

    // Track the eye position instead of screen yaw. A close actor then keeps its full silhouette
    // at the edge of the screen and cannot swivel into the wall just because the player looks away.
    static float angle(CameraRenderState camera, double x, double z) {
        return (float) Math.atan2(camera.pos.x - x, camera.pos.z - z);
    }

    void draw(PoseStack stack, SubmitNodeCollector collector, float angle, int dir,
              float tilt, float dying, int color, int overlay, int light) {
        stack.pushPose();
        stack.mulPose(Axis.YP.rotation(angle));
        if (tilt != 0) stack.mulPose(Axis.ZP.rotationDegrees(tilt));
        boolean mirror = dir == 6 || dir == 8;
        collector.submitCustomGeometry(stack, RenderTypes.entityTranslucent(picture(dir)), (pose, buffer) -> {
            float left = -(mirror ? 1 - pivot : pivot) * width;
            float right = left + width;
            float u0 = mirror ? 1 : 0, u1 = 1 - u0;
            float v = top + (bottom - top) * dying;
            float high = height * (1 - dying);
            vertex(buffer, pose, left, 0, u0, bottom, color, overlay, light);
            vertex(buffer, pose, right, 0, u1, bottom, color, overlay, light);
            vertex(buffer, pose, right, high, u1, v, color, overlay, light);
            vertex(buffer, pose, left, high, u0, v, color, overlay, light);
        });
        stack.popPose();
    }

    private static void vertex(VertexConsumer b, PoseStack.Pose pose, float x, float y, float u, float v,
                               int color, int overlay, int light) {
        b.addVertex(pose, x, y, 0).setColor(color).setUv(u, v).setOverlay(overlay)
                .setLight(light).setNormal(pose, 0, 1, 0);
    }
}
