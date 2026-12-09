package dev.bs2mc.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import dev.bs2mc.entity.Bs2Enemy;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;

/**
 * Draws an enemy as its battle picture on one upright quad turned to the camera around the vertical axis
 * (a billboard), standing on the ground, like the VR mod's PlaneGeometry enemies. Hit: red flash.
 * Dying: the picture sinks into the ground.
 */
public class Bs2EnemyRenderer extends EntityRenderer<Bs2Enemy, Bs2EnemyRenderState> {
    public Bs2EnemyRenderer(EntityRendererProvider.Context context) {
        super(context);
        this.shadowRadius = 0.5F;
    }

    @Override
    public Bs2EnemyRenderState createRenderState() {
        return new Bs2EnemyRenderState();
    }

    @Override
    public void extractRenderState(Bs2Enemy enemy, Bs2EnemyRenderState state, float partialTicks) {
        super.extractRenderState(enemy, state, partialTicks);
        state.texture = BattlerTextures.get(enemy.battler(), enemy.hue());
        state.width = enemy.pictureWidth();
        state.height = enemy.pictureHeight();
        state.hurt = enemy.hurtTime > 0;
        state.dying = enemy.deathTime > 0 ? Math.min(1.0F, (enemy.deathTime + partialTicks) / 20.0F) : 0.0F;
    }

    @Override
    public void submit(Bs2EnemyRenderState state, PoseStack poseStack, SubmitNodeCollector collector, CameraRenderState camera) {
        poseStack.pushPose();
        // Face the camera: a quad in the XY plane looks along +Z; turned by 180° - camera yaw it looks back at the camera.
        poseStack.mulPose(Axis.YP.rotationDegrees(180.0F - camera.yRot));
        float visible = 1.0F - state.dying;              // dying: shrink downwards into the floor
        poseStack.scale(state.width, state.height * visible, 1.0F);
        int overlay = OverlayTexture.pack(0.0F, state.hurt);
        int light = state.lightCoords;
        float vTop = state.dying;                        // cut the picture from the top as it sinks
        collector.submitCustomGeometry(poseStack, RenderTypes.entityCutout(state.texture), (pose, buffer) -> {
            vertex(buffer, pose, -0.5F, 0.0F, 0.0F, 1.0F, overlay, light);
            vertex(buffer, pose, 0.5F, 0.0F, 1.0F, 1.0F, overlay, light);
            vertex(buffer, pose, 0.5F, 1.0F, 1.0F, vTop, overlay, light);
            vertex(buffer, pose, -0.5F, 1.0F, 0.0F, vTop, overlay, light);
        });
        poseStack.popPose();
        super.submit(state, poseStack, collector, camera);   // name tag
    }

    private static void vertex(VertexConsumer buffer, PoseStack.Pose pose, float x, float y, float u, float v, int overlay, int light) {
        buffer.addVertex(pose, x, y, 0.0F)
                .setColor(-1)
                .setUv(u, v)
                .setOverlay(overlay)
                .setLight(light)
                .setNormal(pose, 0.0F, 1.0F, 0.0F);       // lit like a face looking up: no dark side
    }
}
