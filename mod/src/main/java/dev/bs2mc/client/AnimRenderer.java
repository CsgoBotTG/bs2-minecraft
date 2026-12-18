package dev.bs2mc.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import dev.bs2mc.data.Bs2Game;
import dev.bs2mc.data.RObject;
import dev.bs2mc.data.RTable;
import dev.bs2mc.entity.AnimEntity;
import java.util.List;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;

/**
 * Draws one of the game's animations (VX Ace Data/Animations) as the VR mod's screen.js AnimVisual does: each frame
 * is a set of cells, each a 192 px square of one of the two sheets (5 a row; pattern < 100 the first, else the
 * second), moved, zoomed, turned, mirrored and faded as its cell data says, blended normally or added (light).
 * The cells face the camera. A frame is 4 of 60 a second: 4 Minecraft ticks show 3 frames.
 */
public class AnimRenderer extends EntityRenderer<AnimEntity, AnimRenderer.State> {
    /** VR mod: 1/105 m a pixel; a block is 0.75 m. */
    private static final float PX = 1.0F / 105.0F / 0.75F;
    private static final int CELL = 192;
    private static List<?> animations;

    public static class State extends EntityRenderState {
        RObject anim;
        int frame;
        float size;
        boolean attached;
        Identifier[] sheets = new Identifier[2];
    }

    public AnimRenderer(EntityRendererProvider.Context context) {
        super(context);
        AnimEntity.drawn = AnimRenderer::drawn;
        this.shadowRadius = 0.0F;
    }

    @Override
    public State createRenderState() {
        return new State();
    }

    /** Are its sheets in this player's game or RTP (AnimEntity.drawn)? */
    static boolean drawn(int id) {
        RObject a = animation(id);
        if (a == null) return false;
        return BattlerTextures.size(BattlerTextures.animation(a.s("animation1_name"), a.i("animation1_hue")))[0] >= CELL
                || BattlerTextures.size(BattlerTextures.animation(a.s("animation2_name"), a.i("animation2_hue")))[0] >= CELL;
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
        s.frame = (int) ((e.tickCount + partialTicks) * 0.75F);
        s.size = e.size();
        s.attached = e.targetId() != -1;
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
        poseStack.mulPose(camera.orientation);                 // (facing the camera)
        // Keep the cells just in front of the enemy billboard for each viewer.
        if (s.attached) poseStack.translate(0.0F, 0.0F, 0.12F);
        poseStack.scale(s.size, s.size, s.size);
        for (int i = 0; i < n; i++) {
            int pattern = cd.get(i, 0, 0);
            if (pattern < 0) continue;
            Identifier tex = s.sheets[pattern < 100 ? 0 : 1];
            int[] size = BattlerTextures.size(tex);
            if (size[0] < CELL) continue;
            int p = pattern % 100;
            float u0 = (p % 5) * CELL / (float) size[0], u1 = u0 + CELL / (float) size[0];
            float v0 = (p / 5) * CELL / (float) size[1], v1 = v0 + CELL / (float) size[1];
            if (cd.get(i, 5, 0) == 1) { float t = u0; u0 = u1; u1 = t; }
            float zoom = Math.max(0.01F, cd.get(i, 3, 0) / 100.0F), op = Math.clamp(cd.get(i, 6, 0) / 255.0F, 0.0F, 1.0F);
            int blend = cd.get(i, 7, 0);
            poseStack.pushPose();
            // (turned as the camera: x to the right of the view, y up; RPG Maker's y goes down the screen)
            poseStack.translate(cd.get(i, 1, 0) * PX, -cd.get(i, 2, 0) * PX, -i * 0.004F);
            poseStack.mulPose(Axis.ZP.rotationDegrees(cd.get(i, 4, 0)));
            float half = CELL * PX * zoom / 2.0F;
            poseStack.scale(half, half, 1.0F);
            int color;
            RenderType type;
            if (blend == 1) {                                  // added light: its strength is its opacity
                int c = (int) (op * 255);
                color = 0xFF000000 | c << 16 | c << 8 | c;
                type = RenderTypes.energySwirl(tex, 0.0F, 0.0F);
            } else if (blend == 2) {                           // taken away: drawn dark
                color = (int) (op * 160) << 24;
                type = RenderTypes.eyes(tex);
            } else {
                color = (int) (op * 255) << 24 | 0xFFFFFF;
                type = RenderTypes.eyes(tex);
            }
            final float a0 = u0, a1 = u1;
            final int col = color;
            collector.submitCustomGeometry(poseStack, type, (pose, buffer) -> {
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
