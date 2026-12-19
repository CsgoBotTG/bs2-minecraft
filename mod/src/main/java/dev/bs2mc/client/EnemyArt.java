package dev.bs2mc.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import dev.bs2mc.data.Bs2Game;
import dev.bs2mc.entity.MapEventEntity;
import dev.bs2mc.entity.SpriteScale;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.MissingTextureAtlasSprite;
import net.minecraft.resources.Identifier;

/** One scale, baseline and alpha treatment on both sides of a map encounter. */
record EnemyArt(Identifier texture, float width, float height, float top, float bottom, float pivot) {
    static EnemyArt field(MapEventEntity actor) {
        int id = actor.patrolArt();
        if (id <= 0 || actor.sheet().isEmpty()) return null;
        var enemy = Bs2Game.enemy(id);
        if (enemy == null || enemy.battlerName().isEmpty()) return null;
        var texture = BattlerTextures.get(enemy.battlerName(), enemy.battlerHue());
        if (texture.equals(MissingTextureAtlasSprite.getLocation())) return null;
        float h = SpriteScale.battleHeight(id, SpriteScale.height(actor.sheet(), actor.index()));
        if (h <= 0) return null;
        return frame(texture, h);
    }

    EnemyArt reverse() {
        var back = BattlerTextures.reverse(texture);
        return back == null ? null : new EnemyArt(back, width, height, top, bottom, pivot);
    }

    static EnemyArt frame(Identifier texture, float h) {
        var px = BattlerTextures.size(texture);
        var trim = BattlerTextures.trim(texture);
        float height = h * trim.rise();
        float width = height * px[0] / (px[1] * (trim.bottom() - trim.top()));
        return new EnemyArt(texture, width, height, trim.top(), trim.bottom(), BattlerTextures.pivot(texture));
    }

    // Track the eye position instead of screen yaw. A close actor then keeps its full silhouette
    // at the edge of the screen and cannot swivel into the wall just because the player looks away.
    static float angle(CameraRenderState camera, double x, double z) {
        return (float) Math.atan2(camera.pos.x - x, camera.pos.z - z);
    }

    void draw(PoseStack stack, SubmitNodeCollector collector, float angle, boolean mirror,
              float tilt, float dying, int color, int overlay, int light) {
        stack.pushPose();
        stack.mulPose(Axis.YP.rotation(angle));
        if (tilt != 0) stack.mulPose(Axis.ZP.rotationDegrees(tilt));
        float left = -width * (mirror ? 1 - pivot : pivot);
        float h = height * (1 - dying);
        float v = top + (bottom - top) * dying;
        int u = mirror ? 1 : 0;
        collector.submitCustomGeometry(stack, RenderTypes.entityTranslucent(texture), (pose, buffer) -> {
            vertex(buffer, pose, left, 0, u, bottom, color, overlay, light);
            vertex(buffer, pose, left + width, 0, 1 - u, bottom, color, overlay, light);
            vertex(buffer, pose, left + width, h, 1 - u, v, color, overlay, light);
            vertex(buffer, pose, left, h, u, v, color, overlay, light);
        });
        stack.popPose();
    }

    private static void vertex(VertexConsumer b, PoseStack.Pose pose, float x, float y, float u, float v,
                               int color, int overlay, int light) {
        b.addVertex(pose, x, y, 0).setColor(color).setUv(u, v).setOverlay(overlay)
                .setLight(light).setNormal(pose, 0, 1, 0);
    }
}
