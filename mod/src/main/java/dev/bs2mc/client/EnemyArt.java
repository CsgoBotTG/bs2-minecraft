package dev.bs2mc.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;

/** A battle painting anchored at its feet. Map actors use the original VX character sheets. */
record EnemyArt(Identifier texture, float width, float height, float top, float bottom, float pivot,
                BattlerTextures.Views views, BattlePatrol patrol) {
    EnemyArt(Identifier texture, float width, float height, float top, float bottom, float pivot,
             BattlerTextures.Views views) {
        this(texture, width, height, top, bottom, pivot, views, null);
    }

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
        if (views == null) return texture;
        if (dir == 8) return views.rear();
        if (views.profile() == null) return texture;
        // The magus is painted in right profile. His generated view faces the attack head-on.
        if (patrol == BattlePatrol.MAGUS) return dir == 2 ? views.profile() : texture;
        return dir == 4 || dir == 6 ? views.profile() : texture;
    }

    boolean mirror(int dir) {
        return dir == 8 || dir == (patrol == BattlePatrol.MAGUS ? 4 : 6);
    }

    static EnemyArt frame(Identifier texture, float h, String name) {
        var px = BattlerTextures.size(texture);
        var trim = BattlerTextures.trim(texture);
        float height = h * trim.rise();
        float width = height * px[0] / (px[1] * (trim.bottom() - trim.top()));
        var views = BattlerTextures.views(texture);
        var patrol = views != null && views.profile() != null ? BattlePatrol.find(name) : null;
        return new EnemyArt(texture, width, height, trim.top(), trim.bottom(),
                patrol == null ? BattlerTextures.pivot(texture) : patrol.pivot, views, patrol);
    }

    // Track the eye position instead of screen yaw. A close actor then keeps its full silhouette
    // at the edge of the screen and cannot swivel into the wall just because the player looks away.
    static float angle(CameraRenderState camera, double x, double z) {
        return (float) Math.atan2(camera.pos.x - x, camera.pos.z - z);
    }

    void draw(PoseStack stack, SubmitNodeCollector collector, float angle, int dir,
              BattlePatrolGait gait, float tilt, float dying, int footTint, int headTint, int overlay, int light, int rim) {
        stack.pushPose();
        stack.mulPose(Axis.YP.rotation(angle));
        var sprite = picture(dir);
        float high = height * (1 - dying);
        // The feet disappear first as the painting sinks, leaving the face visible until the end.
        float floor = bottom - (bottom - top) * dying;
        // Keep both feet planted. Rotating a wide painting buries one side in the floor.
        float shift = -(float) Math.tan(Math.toRadians(tilt)) * high;
        collector.submitCustomGeometry(stack, RenderTypes.entityTranslucent(sprite), (pose, buffer) ->
                quad(buffer, pose, gait, dir, high, floor, shift, footTint, headTint, overlay, light));
        if (rim != 0) collector.order(1).submitCustomGeometry(stack, CombatLight.rim.apply(sprite), (pose, buffer) ->
                quad(buffer, pose, gait, dir, high, floor, shift, rim, rim, overlay, light));
        stack.popPose();
    }

    private void quad(VertexConsumer buffer, PoseStack.Pose pose, BattlePatrolGait gait, int dir,
                      float high, float floor, float shift,
                      int footTint, int headTint, int overlay, int light) {
        boolean mirror = mirror(dir);
        if (dir == 8 && patrol == BattlePatrol.MAGUS && high > 0) {
            // Complete the hidden wing and collar from the other half of the same back.
            // Set them just behind the staff; use the same clipping plane as the sinking robe.
            float v = Math.min(floor, 114F / patrol.height);
            float t = (floor - v) / (floor - top);
            float wing = pivot * width;
            int base = ARGB.srgbLerp(t, footTint, headTint);
            vertex(buffer, pose, -wing + shift * t, high * t, 0, v, base, overlay, light, -.002F);
            vertex(buffer, pose, shift * t, high * t, pivot, v, base, overlay, light, -.002F);
            vertex(buffer, pose, shift, high, pivot, top, headTint, overlay, light, -.002F);
            vertex(buffer, pose, -wing + shift, high, 0, top, headTint, overlay, light, -.002F);
        }
        float left = -(mirror ? 1 - pivot : pivot) * width;
        float right = left + width;
        float u0 = mirror ? 1 : 0, u1 = 1 - u0;
        float base = 0, hipShift = 0;
        if (gait != null) {
            // The torso is still rigid. Only subdivide below the hips, with identical UVs and
            // offsets for the painting and the rim pass. Reverse winding with the mirrored UVs.
            int first = gait.legs().staff() > 0 ? 0 : 1;
            for (int row = 0; row < 2; row++) for (int col = first; col < 4; col++) {
                int a = mirror ? col + 1 : col, b = mirror ? col : col + 1;
                legVertex(buffer, pose, gait, mirror, a, row, shift, footTint, headTint, overlay, light);
                legVertex(buffer, pose, gait, mirror, b, row, shift, footTint, headTint, overlay, light);
                legVertex(buffer, pose, gait, mirror, b, row + 1, shift, footTint, headTint, overlay, light);
                legVertex(buffer, pose, gait, mirror, a, row + 1, shift, footTint, headTint, overlay, light);
            }
            floor = (float) gait.legs().hip() / patrol.height;
            float t = (bottom - floor) / (bottom - top);
            base = t * height;
            hipShift = shift * t;
            footTint = ARGB.srgbLerp(t, footTint, headTint);
        }
        vertex(buffer, pose, left + hipShift, base, u0, floor, footTint, overlay, light);
        vertex(buffer, pose, right + hipShift, base, u1, floor, footTint, overlay, light);
        vertex(buffer, pose, right + shift, high, u1, top, headTint, overlay, light);
        vertex(buffer, pose, left + shift, high, u0, top, headTint, overlay, light);
    }

    private void legVertex(VertexConsumer buffer, PoseStack.Pose pose, BattlePatrolGait gait, boolean mirror,
                           int column, int row, float shift, int footTint, int headTint, int overlay, int light) {
        var legs = gait.legs();
        float u = switch (column) {
            case 0 -> 0;
            case 1 -> (float) legs.staff() / patrol.width;
            case 2 -> (float) legs.left() / patrol.width;
            case 3 -> (float) legs.right() / patrol.width;
            default -> 1;
        };
        float v = switch (row) {
            case 0 -> bottom;
            case 1 -> (float) legs.knee() / patrol.height;
            default -> (float) legs.hip() / patrol.height;
        };
        float t = (bottom - v) / (bottom - top);
        float x = u - pivot, y = t;
        if (row < 2 && (legs.staff() == 0 || column > 1)) {
            x += gait.reach(column <= 2, row == 1) / patrol.width;
            y += gait.rise(column <= 2, row == 1) / (patrol.height * (bottom - top));
        }
        vertex(buffer, pose, (mirror ? -x : x) * width + shift * t, y * height,
                u, v, ARGB.srgbLerp(t, footTint, headTint), overlay, light);
    }

    private static void vertex(VertexConsumer b, PoseStack.Pose pose, float x, float y, float u, float v,
                               int color, int overlay, int light) {
        vertex(b, pose, x, y, u, v, color, overlay, light, 0);
    }

    private static void vertex(VertexConsumer b, PoseStack.Pose pose, float x, float y, float u, float v,
                               int color, int overlay, int light, float depth) {
        b.addVertex(pose, x, y, depth).setColor(color).setUv(u, v).setOverlay(overlay)
                .setLight(light).setNormal(pose, 0, 1, 0);
    }
}
