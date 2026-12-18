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
        var trim = BattlerTextures.trim(state.texture);
        state.vTop = enemy.isBoss() ? 0 : trim.top();
        state.vBottom = enemy.isBoss() ? 1 : trim.bottom();
        state.width /= state.vBottom - state.vTop;
        state.hurt = enemy.hurtTime > 0;
        float hitAge = Math.clamp(10F - enemy.hurtTime + partialTicks, 0F, 10F);
        state.recoil = state.hurt ? (float) Math.sin(Math.PI * hitAge / 10) * (1F - hitAge / 10) : 0F;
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
        state.popups.clear();
        for (Bs2Enemy.DamagePopup p : enemy.popups()) {
            float age = (enemy.tickCount - p.tick() + partialTicks) / Bs2Enemy.POPUP_TICKS;
            if (age < 1F) state.popups.add(new Bs2EnemyRenderState.Popup(Integer.toString(p.amount()), age, p.big() ? 0xFFB030 : 0xFFE0A0));
        }
        state.showBar = enemy.isAlive() && showBar(state);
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
        // Rotate about the feet. Keep the floor marker, hitbox and health bar stationary.
        float lean = lean(state);
        if (lean != 0) poseStack.mulPose(Axis.ZP.rotationDegrees(lean));
        // staggered: it reels, leaning to one side and back (the VR mod tilts it as well)
        if (state.phase == Bs2Enemy.Phase.STAGGER) poseStack.mulPose(Axis.ZP.rotationDegrees(8.0F * (float) Math.sin(state.time * 6.0F)));
        float visible = 1.0F - state.dying;              // dying: shrink downwards into the floor
        poseStack.scale(state.width, state.height * visible, 1.0F);
        int overlay = OverlayTexture.pack(0.0F, state.hurt);
        int light = state.lightCoords;
        int color = tint(state);
        float vBottom = state.vBottom;
        float vTop = state.vTop + (vBottom - state.vTop) * state.dying;                        // cut the picture from the top as it sinks
        collector.submitCustomGeometry(poseStack, RenderTypes.entityCutout(state.texture), (pose, buffer) -> {
            vertex(buffer, pose, -0.5F, 0.0F, 0.0F, vBottom, color, overlay, light);
            vertex(buffer, pose, 0.5F, 0.0F, 1.0F, vBottom, color, overlay, light);
            vertex(buffer, pose, 0.5F, 1.0F, 1.0F, vTop, color, overlay, light);
            vertex(buffer, pose, -0.5F, 1.0F, 0.0F, vTop, color, overlay, light);
        });
        poseStack.popPose();
        Telegraph.State warning = nextWarning(state);
        if (state.showBar || warning != null) submitIndicators(state, warning, poseStack, collector, camera);
        if (!state.popups.isEmpty()) submitPopups(state, poseStack, collector, camera);
        // Vanilla names extend down from half a block above the head. Leave room for the warning.
        poseStack.pushPose();
        if (warning != null) poseStack.translate(0F, 0.35F, 0F);
        super.submit(state, poseStack, collector, camera);
        poseStack.popPose();
    }

    /** A wound alone must not leave a permanent marker on a distant patrol. */
    static boolean showBar(Bs2EnemyRenderState state) {
        if (state.groggy >= 0F && state.groggy < 1F) return true;
        return !state.boss && state.health < 1F && (state.nameTag != null || state.hurt
                || !state.popups.isEmpty() || state.phase != Bs2Enemy.Phase.CHASE);
    }

    static float lean(Bs2EnemyRenderState state) {
        if (state.dying > 0 || state.phase == Bs2Enemy.Phase.STAGGER) return 0;
        if (state.recoil > 0) return 9F * state.recoil;
        if (state.phase == Bs2Enemy.Phase.GUARD) return -3F;
        var warning = nextWarning(state);
        if (warning == null || state.boss) return 0;
        // Draw back gradually, release as the final flash starts, settle at impact.
        float t = Math.clamp(warning.progress, 0F, 1F);
        if (t <= 0.75F) return 6F * t / 0.75F;
        if (t <= 0.95F) return 6F - 10F * (t - 0.75F) / 0.2F;
        return -4F * (1F - t) / 0.05F;
    }

    /** Parts of a boss move share their start tick. Most advanced = next to land, even with crossing areas. */
    static Telegraph.State nextWarning(Bs2EnemyRenderState state) {
        if (state.phase != Bs2Enemy.Phase.WINDUP || state.dying > 0) return null;
        Telegraph.State next = state.telegraph.shape == 0 ? null : state.telegraph;
        for (Telegraph.State part : state.parts)
            if (part.shape != 0 && (next == null || part.progress > next.progress)) next = part;
        return next;
    }

    private static void submitIndicators(Bs2EnemyRenderState state, Telegraph.State warning, PoseStack stack,
                                         SubmitNodeCollector collector, CameraRenderState camera) {
        stack.pushPose();
        stack.translate(0F, state.height, 0F);
        stack.mulPose(Axis.YP.rotationDegrees(180F - camera.yRot));
        // Opaque, depth-tested layers keep a farther enemy's warning from bleeding through a nearer one.
        collector.submitCustomGeometry(stack, RenderTypes.entityCutout(Telegraph.white()), (pose, buffer) -> {
            if (state.showBar) {
                float width = Math.clamp(state.width * 0.48F, 0.64F, 1.12F);
                float left = -width / 2;
                boolean groggy = state.groggy >= 0F && state.groggy < 1F;
                float bottom = groggy ? 0.05F : 0.10F;
                float top = state.boss ? 0.115F : 0.19F;
                quad(buffer, pose, left - 0.018F, bottom, width + 0.036F, top - bottom, 0F, 0xFF100D10);
                if (!state.boss) {
                    boolean broken = state.phase == Bs2Enemy.Phase.STAGGER;
                    float fill = width * Math.min(1F, state.health);
                    quad(buffer, pose, left, 0.117F, width, 0.056F, 0.002F, 0xFF363435);
                    quad(buffer, pose, left, 0.117F, fill, 0.056F, 0.004F, broken ? 0xFFEDAE3D : 0xFFA8A6A3);
                    quad(buffer, pose, left, 0.161F, fill, 0.012F, 0.006F, broken ? 0xFFFFE799 : 0xFFC9C6C1);
                }
                if (groggy) {
                    quad(buffer, pose, left, 0.067F, width, 0.032F, 0.002F, 0xFF363435);
                    quad(buffer, pose, left, 0.067F, width * state.groggy, 0.032F, 0.004F, 0xFFECE0B4);
                }
            }
            if (warning != null) {
                // Keep the tip clear of the health bar even at full progress.
                float h = 0.105F + 0.04F * warning.progress;
                int edge = warning.flash ? 0xFFFFF4E0 : 0xFF000000 | warning.color;
                quad(buffer, pose, -0.042F, 0.325F, 0.084F, h + 0.04F, 0F, 0xFF100D10);
                quad(buffer, pose, -0.022F, 0.345F, 0.044F, h, 0.002F, edge);
                quad(buffer, pose, -0.042F, 0.235F, 0.084F, 0.084F, 0F, 0xFF100D10);
                quad(buffer, pose, -0.022F, 0.255F, 0.044F, 0.044F, 0.002F, edge);
            }
        });
        stack.popPose();
    }

    private static void quad(VertexConsumer b, PoseStack.Pose pose, float x, float y, float w, float h, float z, int color) {
        point(b, pose, x, y, z, color);
        point(b, pose, x + w, y, z, color);
        point(b, pose, x + w, y + h, z, color);
        point(b, pose, x, y + h, z, color);
    }

    private static void point(VertexConsumer b, PoseStack.Pose pose, float x, float y, float z, int color) {
        b.addVertex(pose, x, y, z).setColor(color).setUv(0.5F, 0.5F).setOverlay(OverlayTexture.NO_OVERLAY)
                .setLight(0xF000F0).setNormal(pose, 0.0F, 1.0F, 0.0F);
    }

    /** Damage numbers: they rise beside the shoulders and fade (VR: popup), in the game's units. */
    private static void submitPopups(Bs2EnemyRenderState state, PoseStack poseStack, SubmitNodeCollector collector, CameraRenderState camera) {
        var font = net.minecraft.client.Minecraft.getInstance().font;
        int i = 0;
        for (Bs2EnemyRenderState.Popup p : state.popups) {
            poseStack.pushPose();
            float rise = 1.0F - (1.0F - p.age()) * (1.0F - p.age());          // fast, then slowing
            poseStack.translate(0, state.height * 0.65F + rise * Math.min(0.72F, state.height * 0.28F), 0);
            poseStack.mulPose(camera.orientation);
            poseStack.translate((i % 2 == 0 ? 1 : -1) * Math.clamp(state.width * 0.4F, 0.48F, 1F), 0, 0);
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

    /** The picture's colour (multiplied in, ARGB): a stagger is gold, a guard blue. */
    static int tint(Bs2EnemyRenderState state) {
        return switch (state.phase) {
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
