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
        state.phase = enemy.phase();
        Telegraph.read(enemy.telegraph(), enemy.level().getGameTime(), partialTicks, state.telegraph);
        state.time = (enemy.tickCount + partialTicks) / 20.0F;
        state.dying = enemy.deathTime > 0 ? Math.min(1.0F, (enemy.deathTime + partialTicks) / 20.0F) : 0.0F;
    }

    /** An enemy whose body is out of view may still lay its blow across the screen: then it is drawn anyway. */
    @Override
    protected boolean affectedByCulling(Bs2Enemy enemy) {
        return enemy.telegraph().none();
    }

    @Override
    public void submit(Bs2EnemyRenderState state, PoseStack poseStack, SubmitNodeCollector collector, CameraRenderState camera) {
        Telegraph.submit(state.telegraph, state.x, state.y, state.z, poseStack, collector);
        poseStack.pushPose();
        // Face the camera: a quad in the XY plane looks along +Z; turned by 180° - camera yaw it looks back at the camera.
        poseStack.mulPose(Axis.YP.rotationDegrees(180.0F - camera.yRot));
        // staggered: it reels, leaning to one side and back (the VR mod tilts it as well)
        if (state.phase == Bs2Enemy.Phase.STAGGER) poseStack.mulPose(Axis.ZP.rotationDegrees(8.0F * (float) Math.sin(state.time * 6.0F)));
        float visible = 1.0F - state.dying;              // dying: shrink downwards into the floor
        poseStack.scale(state.width, state.height * visible, 1.0F);
        int overlay = OverlayTexture.pack(0.0F, state.hurt);
        int light = state.lightCoords;
        int color = tint(state);
        float vTop = state.dying;                        // cut the picture from the top as it sinks
        collector.submitCustomGeometry(poseStack, RenderTypes.entityCutout(state.texture), (pose, buffer) -> {
            vertex(buffer, pose, -0.5F, 0.0F, 0.0F, 1.0F, color, overlay, light);
            vertex(buffer, pose, 0.5F, 0.0F, 1.0F, 1.0F, color, overlay, light);
            vertex(buffer, pose, 0.5F, 1.0F, 1.0F, vTop, color, overlay, light);
            vertex(buffer, pose, -0.5F, 1.0F, 0.0F, vTop, color, overlay, light);
        });
        poseStack.popPose();
        super.submit(state, poseStack, collector, camera);   // name tag
    }

    /** The picture's colour (multiplied in, ARGB): a wind-up pulses red, a stagger is gold, a guard blue. */
    static int tint(Bs2EnemyRenderState state) {
        float k = 0.5F + 0.5F * (float) Math.sin(state.time * 12.0F);
        return switch (state.phase) {
            case WINDUP -> rgb(1.0F, 0.75F - 0.25F * k, 0.75F - 0.25F * k);
            case STAGGER -> rgb(1.0F, 0.9F, 0.45F);
            case GUARD -> rgb(0.7F, 0.8F, 1.0F);
            default -> -1;
        };
    }

    private static int rgb(float r, float g, float b) {
        return 0xFF000000 | Math.round(r * 255) << 16 | Math.round(g * 255) << 8 | Math.round(b * 255);
    }

    private static void vertex(VertexConsumer buffer, PoseStack.Pose pose, float x, float y, float u, float v, int color, int overlay, int light) {
        buffer.addVertex(pose, x, y, 0.0F)
                .setColor(color)
                .setUv(u, v)
                .setOverlay(overlay)
                .setLight(light)
                .setNormal(pose, 0.0F, 1.0F, 0.0F);       // lit like a face looking up: no dark side
    }
}
