package dev.bs2mc.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import dev.bs2mc.combat.TelegraphData;
import dev.bs2mc.entity.Bs2Enemy;
import java.util.List;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.ARGB;

/**
 * Draws an enemy as its battle picture on an upright plane turned to the camera around the vertical axis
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
        state.texture = BattlerTextures.get(enemy.battler(), enemy.hue());
        state.art = enemy.isBoss() || state.texture.equals(net.minecraft.client.renderer.texture.MissingTextureAtlasSprite.getLocation())
                ? new EnemyArt(state.texture, enemy.pictureWidth(), enemy.pictureHeight(), 0, 1, 0.5F, null)
                : EnemyArt.frame(state.texture, enemy.pictureHeight(), enemy.battler());
        super.extractRenderState(enemy, state, partialTicks);
        state.headYaw = enemy.getViewYRot(partialTicks);
        state.width = state.art.width();
        state.height = state.art.height();
        state.hurt = enemy.hurtTime > 0;
        float hitAge = Math.clamp(10F - enemy.hurtTime + partialTicks, 0F, 10F);
        state.recoil = state.hurt ? (float) Math.sin(Math.PI * hitAge / 10) * (1F - hitAge / 10) : 0F;
        state.phase = enemy.phase();
        int color = tint(state);
        state.headTint = ARGB.multiply(color, SpriteLighting.tint(state.x, state.y + state.height, state.z, true));
        state.footTint = ARGB.multiply(color, SpriteLighting.tint(state.x, state.y, state.z, false));
        state.step = state.passing = 0;
        if (state.phase == Bs2Enemy.Phase.CHASE && enemy.isAlive() && !enemy.isBoss() && !state.hurt) {
            float angle = enemy.walkAnimation.position(partialTicks) * .67F;
            float speed = enemy.walkAnimation.speed(partialTicks);
            state.step = (float) Math.sin(angle) * speed;
            if (state.art.patrol() != null) state.passing = (float) Math.cos(angle) * speed;
        }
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
            if (age < 1F) state.popups.add(new Bs2EnemyRenderState.Popup(Integer.toString(p.amount()), age, p.big() ? 0xFFB030 : 0xFFE0A0, p.left()));
        }
        state.showBar = enemy.isAlive() && showBar(state);
        // A dialogue pauses the server's attack clock. The old deadlines must not advance
        // the pose while waiting for the rescheduled areas, even on a reused render state.
        boolean active = enemy.isAlive() && !enemy.isNoAi();
        warnings(state, active ? enemy.telegraph() : TelegraphData.NONE, active ? enemy.parts() : List.of(),
                enemy.level().getGameTime(), partialTicks);
        state.time = (enemy.tickCount + partialTicks) / 20.0F;
        state.dying = enemy.deathTime > 0 ? Math.min(1.0F, (enemy.deathTime + partialTicks) / 20.0F) : 0.0F;
    }

    static void warnings(Bs2EnemyRenderState state, TelegraphData main, List<TelegraphData> parts, long time, float partial) {
        Telegraph.read(main, time, partial, state.telegraph);
        state.parts.clear();
        for (var area : parts) {
            var part = new Telegraph.State();
            Telegraph.read(area, time, partial, part);
            state.parts.add(part);
        }
    }

    @Override
    protected boolean shouldShowName(Bs2Enemy enemy, double distanceToCameraSq) {
        // The boss bar already carries this name in the arena. Keep distant labels and ordinary targets.
        return (!enemy.isBoss() || distanceToCameraSq >= Bs2Enemy.BOSS_BAR_RANGE * Bs2Enemy.BOSS_BAR_RANGE)
                && super.shouldShowName(enemy, distanceToCameraSq);
    }

    @Override
    protected float getShadowRadius(Bs2EnemyRenderState state) {
        return state.art.shadow();
    }

    @Override
    protected net.minecraft.world.phys.AABB getBoundingBoxForCulling(Bs2Enemy enemy) {
        var body = super.getBoundingBoxForCulling(enemy);
        double radius = enemy.pictureWidth() * 0.7;
        return body.inflate(radius, 0, radius).setMaxY(Math.max(body.maxY, enemy.getY() + enemy.pictureHeight() * 1.2));
    }

    /** An enemy whose body is out of view may still lay its blow across the screen: then it is drawn anyway. */
    @Override
    protected boolean affectedByCulling(Bs2Enemy enemy) {
        return enemy.arenaRadius() <= 0 && (!enemy.isAlive() || enemy.isNoAi()
                || (enemy.telegraph().none() && enemy.parts().isEmpty()));
    }

    @Override
    public void submit(Bs2EnemyRenderState state, PoseStack poseStack, SubmitNodeCollector collector, CameraRenderState camera) {
        Telegraph.submit(state.telegraph, state.x, state.y, state.z, poseStack, collector);
        for (Telegraph.State part : state.parts) Telegraph.submit(part, state.x, state.y, state.z, poseStack, collector);
        if (state.arenaR > 0) FogWall.submit(state.arenaX, state.arenaY, state.arenaZ,
                (float) (state.arenaX - state.x), (float) (state.arenaY - state.y),
                (float) (state.arenaZ - state.z), state.arenaR, state.time, poseStack, collector);
        Telegraph.State warning = nextWarning(state);
        var patrol = state.art.patrol();
        double dx = camera.pos.x - state.x, dz = camera.pos.z - state.z;
        int dir = state.art.views() == null ? 2 : view(state, dx, dz);
        var gait = BattlePatrolGait.moving(patrol, dir, state.step, state.passing);
        float tilt = lean(state) + (gait == null ? 2.8F * state.step : gait.lean());
        if (state.phase == Bs2Enemy.Phase.STAGGER) tilt += 8F * (float) Math.sin(state.time * 6F);
        if (dir == 4) tilt = -tilt;
        if (patrol != null && state.phase == Bs2Enemy.Phase.CHASE && !state.hurt && state.dying == 0)
            tilt += patrol.turn(dir, Math.toRadians(state.headYaw), dx, dz);
        float size = scale(state, warning);
        poseStack.pushPose();
        if (patrol != null && patrol.floats()) {
            // The mushroom and the floating pieces drift up and down as a unit.
            float speed = (float) Math.hypot(state.step, state.passing);
            poseStack.translate(0, .045F * state.height * (speed - state.passing), 0);
            poseStack.scale(size, size, size);
        } else {
            float bob = gait == null ? .035F * Math.abs(state.step) : .014F * Math.abs(gait.lift());
            poseStack.scale(size, size + bob, size);
        }
        state.art.draw(poseStack, collector, EnemyArt.angle(camera, state.x, state.z), dir, gait, tilt, state.dying,
                state.footTint, state.headTint, OverlayTexture.pack(0F, state.hurt), state.lightCoords, rim(state, warning));
        poseStack.popPose();
        if (state.dying > 0 && state.dying < 1) {
            poseStack.pushPose();
            poseStack.mulPose(Axis.YP.rotation(EnemyArt.angle(camera, state.x, state.z)));
            poseStack.translate(0, 0, 0.04F);
            float spread = Math.clamp(state.width * 0.65F, 0.65F, 1.65F);
            poseStack.scale(spread, spread, spread);
            SpellLight.submit(poseStack, collector, SpellLight.Shape.ASH, state.dying, false);
            poseStack.popPose();
        }
        if (state.showBar || warning != null) submitIndicators(state, warning, poseStack, collector, camera);
        if (!state.popups.isEmpty()) submitPopups(state, poseStack, collector, camera);
        // Vanilla names extend down from half a block above the head. Leave room for the warning.
        poseStack.pushPose();
        if (warning != null) poseStack.translate(0F, 0.35F, 0F);
        super.submit(state, poseStack, collector, camera);
        poseStack.popPose();
    }

    /** A little anticipation before release, capped in world units on very tall bosses. */
    static float scale(Bs2EnemyRenderState state, Telegraph.State warning) {
        if (warning == null) return 1F;
        float windup = Math.clamp(warning.progress / 0.8F, 0F, 1F);
        return 1F + Math.min(0.055F, 0.10F / state.height) * windup * windup;
    }

    static int rim(Bs2EnemyRenderState state, Telegraph.State warning) {
        if (state.dying > 0) return 0;
        if (warning != null) {
            if (warning.flash) return 0xF0FFF4E0;
            return Math.round(92F + 137F * warning.progress) << 24 | warning.color;
        }
        if (state.hurt) return Math.round(230F * state.recoil) << 24 | 0xFFAF80;
        return switch (state.phase) {
            case GUARD -> 0xD687CFFF;
            case STAGGER -> 0xD6FFB830;
            default -> 0;
        };
    }

    // A committed strike points along the actual warning, even if the victim has circled behind.
    static int view(Bs2EnemyRenderState state, double dx, double dz) {
        var warning = nextWarning(state);
        if (warning != null && (warning.shape == 1 || warning.shape == 3))
            return EnemyArt.view(Math.cos(warning.aim), Math.sin(warning.aim), dx, dz);
        double yaw = Math.toRadians(state.headYaw);
        return EnemyArt.view(-Math.sin(yaw), Math.cos(yaw), dx, dz);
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
        // A long wind-up holds its pose. The final sweep follows the server's flash window:
        // three ticks through the target, one to settle. Short wind-ups can start it mid-draw.
        float draw = 6F * Math.clamp(warning.progress / .75F, 0F, 1F);
        float release = Math.clamp(warning.release, 0F, 1F);
        if (release <= .75F) return draw - (draw + 4F) * (release / .75F);
        return -4F * (1F - release) / .25F;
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
        stack.translate(0F, state.height * scale(state, warning), 0F);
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

    // A five-digit hit on a low, wide boss used to cover its head and run into the wall.
    static float popupScale(int pixels, float age, float height) {
        float bounce = 1 + Math.max(0, .15F - age) * 2;
        float width = height < 1.5F ? .74F : 1.15F;
        return Math.min(.031F * bounce, width / Math.max(1, pixels));
    }

    /** Damage numbers: they rise beside the shoulders and fade (VR: popup), in the game's units. */
    private static void submitPopups(Bs2EnemyRenderState state, PoseStack poseStack, SubmitNodeCollector collector, CameraRenderState camera) {
        var font = net.minecraft.client.Minecraft.getInstance().font;
        // The original animation editor allows 16 cells per frame. Keep numbers above all of them.
        var textLayer = collector.order(17);
        for (Bs2EnemyRenderState.Popup p : state.popups) {
            poseStack.pushPose();
            float rise = 1.0F - (1.0F - p.age()) * (1.0F - p.age());          // fast, then slowing
            boolean low = state.height < 1.5F;
            float base = low ? state.height + .43F : state.height * .65F;
            poseStack.translate(0, base + rise * Math.clamp(state.height * .28F, .4F, .72F), 0);
            poseStack.mulPose(camera.orientation);
            float side = low ? .47F : Math.clamp(state.width * .4F, .48F, 1F);
            poseStack.translate(p.left() ? -side : side, 0, .12F);
            var text = net.minecraft.network.chat.Component.literal(p.text()).getVisualOrderText();
            int pixels = font.width(text);
            float scale = popupScale(pixels, p.age(), state.height);
            poseStack.scale(scale, -scale, scale);
            int alpha = Math.round(255 * Math.min(1.0F, (1.0F - p.age()) * 3F));
            if (alpha > 8) textLayer.submitText(poseStack, -pixels / 2.0F, 0.0F, text, true,
                    net.minecraft.client.gui.Font.DisplayMode.NORMAL, 0xF000F0, alpha << 24 | p.color(), 0, 0);
            poseStack.popPose();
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
}
