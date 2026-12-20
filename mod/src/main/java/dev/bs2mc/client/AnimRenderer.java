package dev.bs2mc.client;

import static dev.bs2mc.client.AnimationCells.CELL;

import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.ColorTargetState;
import com.mojang.blaze3d.pipeline.DepthStencilState;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.platform.CompareOp;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import dev.bs2mc.data.Bs2Game;
import dev.bs2mc.data.RObject;
import dev.bs2mc.data.RTable;
import dev.bs2mc.entity.AnimEntity;
import java.util.List;
import java.util.function.Function;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.util.Util;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.RegisterRenderPipelinesEvent;

/**
 * Draws one of the game's animations (VX Ace Data/Animations) as the VR mod's screen.js AnimVisual does: each frame
 * is a set of cells, each a 192 px square of one of the two sheets (5 a row; pattern < 100 the first, else the
 * second), moved, zoomed, turned, mirrored and faded as its cell data says, blended normally or added (light).
 * The cells face the camera. Spells and map animations run at 15 fps, weapon arts at 30 fps.
 */
public class AnimRenderer extends EntityRenderer<AnimEntity, AnimRenderer.State> {
    /** VR mod: 1/105 m a pixel; a block is 0.75 m. */
    private static final float PX = 1.0F / 105.0F / 0.75F;
    // energySwirl adds RGB even for faint texels and writes depth, occluding later cells.
    private static final RenderPipeline LIGHT = RenderPipeline.builder(RenderPipelines.MATRICES_FOG_SNIPPET)
            .withLocation(Identifier.fromNamespaceAndPath("bs2mc", "pipeline/animation_light"))
            .withVertexShader("core/entity").withFragmentShader("core/entity")
            .withShaderDefine("EMISSIVE").withShaderDefine("NO_OVERLAY").withShaderDefine("NO_CARDINAL_LIGHTING")
            .withSampler("Sampler0").withVertexFormat(DefaultVertexFormat.ENTITY, VertexFormat.Mode.QUADS)
            .withColorTargetState(new ColorTargetState(BlendFunction.LIGHTNING))
            .withDepthStencilState(new DepthStencilState(CompareOp.LESS_THAN_OR_EQUAL, false)).withCull(false).build();
    private static final Function<Identifier, RenderType> ADDITIVE = Util.memoize(texture ->
            RenderType.create("bs2mc_animation_light", RenderSetup.builder(LIGHT).withTexture("Sampler0", texture)
                    .sortOnUpload().createRenderSetup()));

    static void register(IEventBus bus) {
        bus.addListener((RegisterRenderPipelinesEvent event) -> event.registerPipeline(LIGHT));
    }

    private static List<?> animations;

    public static class State extends EntityRenderState {
        RObject anim;
        int frame;
        float size;
        boolean attached, self;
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
    public void extractRenderState(AnimEntity e, State s, float partialTicks) {
        super.extractRenderState(e, s, partialTicks);
        s.anim = animation(e.animation());
        if (s.anim == null) return;
        s.frame = e.frame(partialTicks);
        s.size = e.size();
        s.attached = e.targetId() != -1;
        s.self = false;
        if (s.attached) {
            var target = e.level().getEntity(e.targetId());
            if (target == null || target.isRemoved()) {
                s.anim = null;
                return;
            }
            s.self = AnimEntity.firstPerson.test(target);
            // Match the target renderer even if the effect ticked before the target.
            s.x = Mth.lerp((double) partialTicks, target.xOld, target.getX());
            s.y = Mth.lerp((double) partialTicks, target.yOld, target.getY()) + e.offset(target);
            s.z = Mth.lerp((double) partialTicks, target.zOld, target.getZ());
        }
        s.sheets[0] = BattlerTextures.animation(s.anim.s("animation1_name"), s.anim.i("animation1_hue"));
        s.sheets[1] = BattlerTextures.animation(s.anim.s("animation2_name"), s.anim.i("animation2_hue"));
    }

    @Override
    public void submit(State s, PoseStack poseStack, SubmitNodeCollector collector, CameraRenderState camera) {
        if (s.anim == null) return;
        List<Object> frames = s.anim.list("frames");
        if (s.frame >= frames.size() || !(frames.get(s.frame) instanceof RObject fr)) return;
        RTable cd = fr.table("cell_data");
        if (cd == null) return;
        int n = Math.min(fr.i("cell_max"), cd.xsize());
        poseStack.pushPose();
        if (s.self) poseStack.translate(camera.pos.x - s.x, camera.pos.y - s.y, camera.pos.z - s.z);
        poseStack.mulPose(camera.orientation);                 // (facing the camera)
        // Keep the cells just in front of the enemy billboard for each viewer.
        float scale = s.size;
        if (s.self) poseStack.translate(0F, -0.33F, -1.7F);
        else if (s.attached) {
            poseStack.translate(0.0F, 0.0F, 0.12F);
            double distance = camera.pos.distanceTo(new net.minecraft.world.phys.Vec3(s.x, s.y, s.z));
            scale *= Math.clamp(distance * 0.75 / 1.6, 0.45, 1);
        }
        poseStack.scale(scale, scale, scale);
        for (int i = 0; i < n; i++) {
            int pattern = cd.get(i, 0, 0);
            if (pattern < 0) continue;
            Identifier tex = s.sheets[pattern < 100 ? 0 : 1];
            int[] size = BattlerTextures.size(tex);
            if (!AnimationCells.fits(pattern, size) || cd.get(i, 6, 0) <= 0) continue;
            int p = pattern % 100;
            float u0 = (p % 5) * CELL / (float) size[0], u1 = u0 + CELL / (float) size[0];
            float v0 = (p / 5) * CELL / (float) size[1], v1 = v0 + CELL / (float) size[1];
            if (cd.get(i, 5, 0) == 1) { float t = u0; u0 = u1; u1 = t; }
            float zoom = Math.max(0.01F, cd.get(i, 3, 0) / 100.0F);
            int blend = cd.get(i, 7, 0);
            poseStack.pushPose();
            // (turned as the camera: x to the right of the view, y up; RPG Maker's y goes down the screen)
            poseStack.translate(cd.get(i, 1, 0) * PX, -cd.get(i, 2, 0) * PX, i * 0.004F);
            poseStack.mulPose(Axis.ZP.rotationDegrees(cd.get(i, 4, 0)));
            float half = CELL * PX * zoom / 2.0F;
            poseStack.scale(half, half, 1.0F);
            RenderType type = blend == 1 ? ADDITIVE.apply(tex) : RenderTypes.eyes(tex);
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
        poseStack.popPose();
    }

    private static void vertex(VertexConsumer buffer, PoseStack.Pose pose, float x, float y, float u, float v, int color) {
        buffer.addVertex(pose, x, y, 0.0F).setColor(color).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY)
                .setLight(0xF000F0).setNormal(pose, 0.0F, 1.0F, 0.0F);
    }
}
