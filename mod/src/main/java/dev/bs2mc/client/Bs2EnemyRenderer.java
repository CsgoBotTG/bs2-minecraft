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
        state.health = enemy.getMaxHealth() > 0 ? Math.max(0F, enemy.getHealth() / enemy.getMaxHealth()) : 0F;
        state.arenaR = enemy.arenaRadius();
        if (state.arenaR > 0) {
            var c = enemy.arenaCenter();
            state.arenaX = c.x;
            state.arenaY = c.y;
            state.arenaZ = c.z;
        }
        state.groggy = enemy.groggyLeft();
        state.boss = enemy.isBoss();
        // a wounded enemy shows its health; one whose groggy gauge has been hit shows that too (a boss: only that)
        boolean wounded = !state.boss && state.health < 1F, dazed = state.groggy >= 0F && state.groggy < 1F;
        state.showBar = (wounded || dazed) && enemy.deathTime == 0;
        state.popups.clear();
        for (Bs2Enemy.DamagePopup p : enemy.popups()) {
            float age = (enemy.tickCount - p.tick() + partialTicks) / Bs2Enemy.POPUP_TICKS;
            if (age < 1F) state.popups.add(new Bs2EnemyRenderState.Popup(Integer.toString(p.amount()), age, p.big() ? 0xFFB030 : 0xFFE0A0));
        }
        Telegraph.read(enemy.isAlive() ? enemy.telegraph() : dev.bs2mc.combat.TelegraphData.NONE, enemy.level().getGameTime(), partialTicks, state.telegraph);
        state.parts.clear();
        if (enemy.isAlive()) for (dev.bs2mc.combat.TelegraphData t : enemy.parts()) {
            Telegraph.State part = new Telegraph.State();
            Telegraph.read(t, enemy.level().getGameTime(), partialTicks, part);
            state.parts.add(part);
        }
        state.time = (enemy.tickCount + partialTicks) / 20.0F;
        state.dying = enemy.deathTime > 0 ? Math.min(1.0F, (enemy.deathTime + partialTicks) / 20.0F) : 0.0F;
    }

    /** An enemy whose body is out of view may still lay its blow across the screen: then it is drawn anyway. */
    @Override
    protected boolean affectedByCulling(Bs2Enemy enemy) {
        return enemy.telegraph().none() && enemy.parts().isEmpty() && enemy.arenaRadius() <= 0;   // (a boss's fog: all round the player)
    }

    @Override
    public void submit(Bs2EnemyRenderState state, PoseStack poseStack, SubmitNodeCollector collector, CameraRenderState camera) {
        Telegraph.submit(state.telegraph, state.x, state.y, state.z, poseStack, collector);
        for (Telegraph.State part : state.parts) Telegraph.submit(part, state.x, state.y, state.z, poseStack, collector);
        if (state.arenaR > 0) FogWall.submit((float) (state.arenaX - state.x), (float) (state.arenaY - state.y),
                (float) (state.arenaZ - state.z), state.arenaR, state.time, poseStack, collector);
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
        if (state.showBar) submitBar(state, poseStack, collector, camera);
        if (!state.popups.isEmpty()) submitPopups(state, poseStack, collector, camera);
        super.submit(state, poseStack, collector, camera);   // name tag
    }

    /**
     * The bars over the picture (VR: e.drawBar): dark back, red health - gold while staggered by a Break - and under it,
     * thin and pale, what is left of the groggy gauge. A boss has its health at the top of the screen: only the gauge.
     */
    private static void submitBar(Bs2EnemyRenderState state, PoseStack poseStack, SubmitNodeCollector collector, CameraRenderState camera) {
        poseStack.pushPose();
        poseStack.translate(0.0F, state.height * (1.0F - state.dying) + 0.35F, 0.0F);
        poseStack.mulPose(Axis.YP.rotationDegrees(180.0F - camera.yRot));
        float w = Math.max(0.8F, Math.min(1.6F, state.width * 0.6F)), h = 0.09F, left = -w / 2;
        int back = 0xC0101010, front = state.phase == Bs2Enemy.Phase.STAGGER ? 0xFFFFC030 : 0xFFD02020;
        boolean hp = !state.boss, grog = state.groggy >= 0F;
        float gh = 0.04F, gy = hp ? -0.03F - gh : 0.0F;   // the gauge: under the health bar, or alone
        collector.submitCustomGeometry(poseStack, RenderTypes.entityTranslucent(Telegraph.white()), (pose, buffer) -> {
            float bottom = grog ? gy - 0.03F : -0.03F, top = hp ? h + 0.03F : gh + 0.03F;
            quad(buffer, pose, left - 0.03F, bottom, w + 0.06F, top - bottom, 0.0F, back);
            if (hp) quad(buffer, pose, left, 0.0F, w * state.health, h, 0.01F, front);
            if (grog) quad(buffer, pose, left, gy, w * state.groggy, gh, 0.01F, 0xFFECE0B4);
        });
        poseStack.popPose();
    }

    private static void quad(VertexConsumer b, PoseStack.Pose pose, float x, float y, float w, float h, float z, int color) {
        for (float[] v : new float[][] {{x, y}, {x + w, y}, {x + w, y + h}, {x, y + h}})
            b.addVertex(pose, v[0], v[1], z).setColor(color).setUv(0.5F, 0.5F).setOverlay(OverlayTexture.NO_OVERLAY)
                    .setLight(0xF000F0).setNormal(pose, 0.0F, 1.0F, 0.0F);
    }

    /** Damage numbers: they jump up from the enemy's middle and fade (VR: popup), in the game's units. */
    private static void submitPopups(Bs2EnemyRenderState state, PoseStack poseStack, SubmitNodeCollector collector, CameraRenderState camera) {
        var font = net.minecraft.client.Minecraft.getInstance().font;
        int i = 0;
        for (Bs2EnemyRenderState.Popup p : state.popups) {
            poseStack.pushPose();
            float rise = 1.0F - (1.0F - p.age()) * (1.0F - p.age());          // fast, then slowing
            poseStack.translate((i % 3 - 1) * 0.25F, state.height * 0.6F + rise * 0.9F, 0.0F);
            poseStack.mulPose(camera.orientation);
            float scale = 0.035F * (p.age() < 0.15F ? 1.0F + (0.15F - p.age()) * 3F : 1.0F);
            poseStack.scale(scale, -scale, scale);
            var text = net.minecraft.network.chat.Component.literal(p.text()).getVisualOrderText();
            int alpha = Math.round(255 * Math.min(1.0F, (1.0F - p.age()) * 3F));
            if (alpha > 8) collector.submitText(poseStack, -font.width(text) / 2.0F, 0.0F, text, true,
                    net.minecraft.client.gui.Font.DisplayMode.NORMAL, 0xF000F0, alpha << 24 | p.color(), 0, 0);
            poseStack.popPose();
            i++;
        }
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
