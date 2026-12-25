package dev.bs2mc.client;

import static dev.bs2mc.client.AnimationCells.CELL;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import dev.bs2mc.data.Bs2Game;
import dev.bs2mc.data.RObject;
import dev.bs2mc.data.RTable;
import dev.bs2mc.entity.AnimEntity;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;

/**
 * Draws one of the game's animations (VX Ace Data/Animations) as the VR mod's screen.js AnimVisual does: each frame
 * is a set of cells, each a 192 px square of one of the two sheets (5 a row; pattern < 100 the first, else the
 * second), moved, zoomed, turned, mirrored and faded as its cell data says, blended normally or added (light).
 * The cells face the camera. Spells and map animations run at 15 fps, weapon arts at 30 fps.
 */
public class AnimRenderer extends EntityRenderer<AnimEntity, AnimRenderer.State> {
    /** VR mod: 1/105 m a pixel; a block is 0.75 m. */
    private static final float PX = 1.0F / 105.0F / 0.75F;
    private static List<?> animations;

    public static class State extends EntityRenderState {
        RObject anim;
        int frame;
        float size, age;
        SpellLight.Shape substitute;
        boolean attached, self, billboard;
        Identifier[] sheets = new Identifier[2];
    }

    public AnimRenderer(EntityRendererProvider.Context context) {
        super(context);
        AnimEntity.drawn = AnimRenderer::drawn;
        AnimEntity.firstPerson = target -> target == Minecraft.getInstance().player
                && target == Minecraft.getInstance().getCameraEntity() && Minecraft.getInstance().options.getCameraType().isFirstPerson();
        this.shadowRadius = 0.0F;
    }

    @Override
    public State createRenderState() {
        return new State();
    }

    private static boolean drawn(AnimEntity effect) {
        RObject a = animation(effect.animation());
        if (a == null) return false;
        if (effect.targetId() != -1 && SpellLight.shape(effect.animation()) != null) return true;
        return !AnimationCells.needsParticles(a, effect.frame(0),
                BattlerTextures.size(BattlerTextures.animation(a.s("animation1_name"), a.i("animation1_hue"))),
                BattlerTextures.size(BattlerTextures.animation(a.s("animation2_name"), a.i("animation2_hue"))));
    }

    static RObject animation(int id) {
        if (animations == null) {
            animations = List.of();
            try {
                var f = Bs2Game.files();
                if (f != null && f.loadData("Animations") instanceof List<?> l) animations = l;
            } catch (Exception ignored) {
                // no game: no animations
            }
        }
        return id > 0 && id < animations.size() && animations.get(id) instanceof RObject a ? a : null;
    }

    @Override
    protected net.minecraft.world.phys.AABB getBoundingBoxForCulling(AnimEntity effect) {
        // The small tracking entity may be outside the frustum while a cell or its target is in view.
        return super.getBoundingBoxForCulling(effect).inflate(2 * effect.size());
    }

    @Override
    public void extractRenderState(AnimEntity e, State s, float partialTicks) {
        super.extractRenderState(e, s, partialTicks);
        s.size = e.size();
        s.attached = e.targetId() != -1;
        s.self = false;
        s.billboard = false;
        s.substitute = null;
        if (s.attached) {
            var target = e.level().getEntity(e.targetId());
            if (target == null || target.isRemoved()) {
                s.anim = null;
                return;
            }
            s.self = AnimEntity.firstPerson.test(target);
            s.billboard = target instanceof dev.bs2mc.entity.Bs2Enemy;
            // Match the target renderer even if the effect ticked before the target.
            s.x = Mth.lerp((double) partialTicks, target.xOld, target.getX());
            s.y = Mth.lerp((double) partialTicks, target.yOld, target.getY()) + e.offset(target);
            s.z = Mth.lerp((double) partialTicks, target.zOld, target.getZ());
        }
        if (e.clash()) {
            s.anim = null;
            s.age = (e.tickCount + partialTicks) / AnimEntity.CLASH_TICKS;
            if (s.age < 1F) s.substitute = switch (e.animation()) {
                case AnimEntity.PARRY -> SpellLight.Shape.PARRY;
                case AnimEntity.STRIKE -> SpellLight.Shape.CUT;
                default -> SpellLight.Shape.BLOCK;
            };
            return;
        }
        s.anim = animation(e.animation());
        if (s.anim == null) return;
        float frame = e.frameTime(partialTicks);
        s.frame = (int) frame;
        s.age = frame / Math.max(1, s.anim.list("frames").size());
        s.sheets[0] = BattlerTextures.animation(s.anim.s("animation1_name"), s.anim.i("animation1_hue"));
        s.sheets[1] = BattlerTextures.animation(s.anim.s("animation2_name"), s.anim.i("animation2_hue"));
        s.substitute = s.attached && AnimationCells.needsParticles(s.anim, s.frame,
                BattlerTextures.size(s.sheets[0]), BattlerTextures.size(s.sheets[1]))
                ? SpellLight.shape(e.animation()) : null;
    }

    @Override
    public void submit(State s, PoseStack poseStack, SubmitNodeCollector collector, CameraRenderState camera) {
        if (s.anim == null && s.substitute == null) return;
        poseStack.pushPose();
        if (s.self) poseStack.translate(camera.pos.x - s.x, camera.pos.y - s.y, camera.pos.z - s.z);
        // At the edge of the screen the camera plane cuts through the inclined painting.
        // Match its actual facing for this viewer, including when a group spell spans the view.
        if (s.billboard) poseStack.mulPose(Axis.YP.rotation(EnemyArt.angle(camera, s.x, s.z)));
        else poseStack.mulPose(camera.orientation);
        float scale = s.size;
        if (s.self) poseStack.translate(0F, -0.33F, -1.7F);
        else if (s.attached) {
            poseStack.translate(0.0F, 0.0F, s.billboard ? 0.04F : 0.34F);
            double distance = camera.pos.distanceTo(new net.minecraft.world.phys.Vec3(s.x, s.y, s.z));
            scale *= Math.clamp(distance * 0.75 / 1.6, 0.45, 1);
        }
        poseStack.scale(scale, scale, scale);
        if (s.substitute != null) SpellLight.submit(poseStack, collector, s.substitute, s.age, s.self);
        else submitCells(s, poseStack, collector);
        poseStack.popPose();
    }

    private static void submitCells(State s, PoseStack poseStack, SubmitNodeCollector collector) {
        List<Object> frames = s.anim.list("frames");
        if (s.frame >= frames.size() || !(frames.get(s.frame) instanceof RObject fr)) return;
        RTable cd = fr.table("cell_data");
        if (cd == null) return;
        int n = Math.min(fr.i("cell_max"), cd.xsize());
        for (int i = 0; i < n; i++) {
            int pattern = cd.get(i, 0, 0);
            if (pattern < 0) continue;
            Identifier tex = s.sheets[pattern < 100 ? 0 : 1];
            int[] size = BattlerTextures.size(tex);
            if (!AnimationCells.fits(pattern, size) || cd.get(i, 6, 0) <= 0) continue;
            int p = pattern % 100;
            // The sheets are linear-filtered. Stop at texel centres to avoid flashes from the next cell.
            float u0 = ((p % 5) * CELL + 0.5F) / size[0], u1 = u0 + (CELL - 1F) / size[0];
            float v0 = ((p / 5) * CELL + 0.5F) / size[1], v1 = v0 + (CELL - 1F) / size[1];
            if (cd.get(i, 5, 0) == 1) { float t = u0; u0 = u1; u1 = t; }
            float zoom = Math.max(0.01F, cd.get(i, 3, 0) / 100.0F);
            int blend = cd.get(i, 7, 0);
            poseStack.pushPose();
            // (turned as the camera: x to the right of the view, y up; RPG Maker's y goes down the screen)
            poseStack.translate(cd.get(i, 1, 0) * PX, -cd.get(i, 2, 0) * PX, i * 0.004F);
            poseStack.mulPose(Axis.ZP.rotationDegrees(cd.get(i, 4, 0)));
            float half = CELL * PX * zoom / 2.0F;
            poseStack.scale(half, half, 1.0F);
            RenderType type = blend == 1 ? CombatLight.animation.apply(tex) : RenderTypes.eyes(tex);
            final float a0 = u0, a1 = u1;
            int col = AnimationCells.color(cd.get(i, 6, 0), blend, s.attached, s.self);
            collector.order(i + 1).submitCustomGeometry(poseStack, type, (pose, buffer) -> {
                vertex(buffer, pose, -1, -1, a0, v1, col);
                vertex(buffer, pose, 1, -1, a1, v1, col);
                vertex(buffer, pose, 1, 1, a1, v0, col);
                vertex(buffer, pose, -1, 1, a0, v0, col);
            });
            poseStack.popPose();
        }
    }

    private static void vertex(VertexConsumer buffer, PoseStack.Pose pose, float x, float y, float u, float v, int color) {
        buffer.addVertex(pose, x, y, 0.0F).setColor(color).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY)
                .setLight(0xF000F0).setNormal(pose, 0.0F, 1.0F, 0.0F);
    }
}
