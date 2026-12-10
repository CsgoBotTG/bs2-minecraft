package dev.bs2mc.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import dev.bs2mc.entity.MapEventEntity;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;

/**
 * Draws one of the game's events: a frame of its character sheet (VX Ace: 4 x 2 characters of 3 patterns x 4
 * directions, or one character with a '$' name; a '!' name is a thing, not lifted) on a quad standing on its foot.
 * A billboard turns to the camera and shows the side of the character the camera sees (the VR mod's sprites.js);
 * a plane keeps its own yaw; a lying one lies on the floor.
 */
public class MapEventRenderer extends EntityRenderer<MapEventEntity, MapEventRenderer.State> {
    public static class State extends EntityRenderState {
        Identifier texture;
        float u0, v0, u1, v1, w, h, yaw;
        int mode, dir, index, pattern;
        boolean single;
        int cols, rows;
        boolean shown;
        int balloon, balloonFrame;
    }

    public MapEventRenderer(EntityRendererProvider.Context context) {
        super(context);
        this.shadowRadius = 0.0F;
    }

    @Override
    public State createRenderState() {
        return new State();
    }

    @Override
    public void extractRenderState(MapEventEntity e, State s, float partialTicks) {
        super.extractRenderState(e, s, partialTicks);
        String sheet = e.sheet();
        s.shown = !sheet.isEmpty();
        if (!s.shown) return;
        s.texture = BattlerTextures.character(sheet);
        int[] size = BattlerTextures.size(s.texture);
        String bare = sheet.startsWith("!") ? sheet.substring(1) : sheet;
        s.single = bare.startsWith("$");
        s.cols = s.single ? 3 : 12;
        s.rows = s.single ? 4 : 8;
        float fw = size[0] / (float) s.cols, fh = size[1] / (float) s.rows;
        s.w = fw / 16.0F * e.scale();                 // 32 px = 1 tile = 2 blocks
        s.h = fh / 16.0F * e.scale();
        s.mode = e.mode();
        s.dir = e.dir();
        s.index = e.index();
        s.pattern = e.pattern();
        s.yaw = e.getYRot();
        s.balloon = e.balloonId();
        // the game's balloon: 8 frames of 8 (at 60 a second), the last held
        s.balloonFrame = Math.min(7, (int) ((e.tickCount - e.balloonStart + partialTicks) * 3 / 8));
    }

    @Override
    public void submit(State s, PoseStack poseStack, SubmitNodeCollector collector, CameraRenderState camera) {
        if (!s.shown) return;
        int dir = s.dir;
        poseStack.pushPose();
        if (s.mode == MapEventEntity.BILLBOARD) {
            // the side the camera sees: its facing turned into the camera's frame, where the camera looks from the south
            double dx = camera.pos.x - s.x, dz = camera.pos.z - s.z;
            double th = Math.atan2(dx, dz);
            int[] f = switch (dir) { case 4 -> new int[] {-1, 0}; case 6 -> new int[] {1, 0}; case 8 -> new int[] {0, -1}; default -> new int[] {0, 1}; };
            double ex = f[0] * Math.cos(-th) + f[1] * Math.sin(-th), ez = -f[0] * Math.sin(-th) + f[1] * Math.cos(-th);
            dir = Math.abs(ez) >= Math.abs(ex) ? (ez > 0 ? 2 : 8) : (ex > 0 ? 6 : 4);
            poseStack.mulPose(Axis.YP.rotationDegrees(180.0F - camera.yRot));
        } else if (s.mode == MapEventEntity.PLANE) {
            poseStack.mulPose(Axis.YP.rotationDegrees(-s.yaw));
        } else {
            poseStack.mulPose(Axis.YP.rotationDegrees(-s.yaw));
            poseStack.mulPose(Axis.XP.rotationDegrees(-90.0F));
        }
        int col = (s.single ? 0 : (s.index % 4) * 3) + Math.clamp(s.pattern, 0, 2);
        int row = (s.single ? 0 : (s.index / 4) * 4) + Math.clamp((dir - 2) / 2, 0, 3);
        float u0 = col / (float) s.cols, u1 = (col + 1) / (float) s.cols, v0 = row / (float) s.rows, v1 = (row + 1) / (float) s.rows;
        poseStack.scale(s.w, s.h, 1.0F);
        if (s.mode == MapEventEntity.LYING) poseStack.translate(0.0F, -0.5F, 0.0F);   // (lying: centred on its spot)
        int light = s.lightCoords;
        collector.submitCustomGeometry(poseStack, RenderTypes.entityCutout(s.texture), (pose, buffer) -> {
            vertex(buffer, pose, -0.5F, 0.0F, u0, v1, light);
            vertex(buffer, pose, 0.5F, 0.0F, u1, v1, light);
            vertex(buffer, pose, 0.5F, 1.0F, u1, v0, light);
            vertex(buffer, pose, -0.5F, 1.0F, u0, v0, light);
            // and its back (a plane seen from behind: mirrored, as a picture through glass)
            vertex(buffer, pose, -0.5F, 1.0F, u0, v0, light);
            vertex(buffer, pose, 0.5F, 1.0F, u1, v0, light);
            vertex(buffer, pose, 0.5F, 0.0F, u1, v1, light);
            vertex(buffer, pose, -0.5F, 0.0F, u0, v1, light);
        });
        poseStack.popPose();
        if (s.balloon > 0 && s.mode != MapEventEntity.LYING) {
            Identifier tex = BattlerTextures.system("Balloon");
            int[] size = BattlerTextures.size(tex);
            if (size[0] > 1) {
                float u0b = s.balloonFrame * 32F / size[0], u1b = (s.balloonFrame + 1) * 32F / size[0];
                float v0b = (s.balloon - 1) * 32F / size[1], v1b = s.balloon * 32F / size[1];
                poseStack.pushPose();
                poseStack.translate(0.0F, s.h + 0.1F, 0.0F);
                poseStack.mulPose(Axis.YP.rotationDegrees(180.0F - camera.yRot));
                poseStack.scale(1.2F, 1.2F, 1.0F);
                int bright = 0xF000F0;                       // (a balloon is never in the dark)
                collector.submitCustomGeometry(poseStack, RenderTypes.entityCutout(tex), (pose, buffer) -> {
                    vertex(buffer, pose, -0.5F, 0.0F, u0b, v1b, bright);
                    vertex(buffer, pose, 0.5F, 0.0F, u1b, v1b, bright);
                    vertex(buffer, pose, 0.5F, 1.0F, u1b, v0b, bright);
                    vertex(buffer, pose, -0.5F, 1.0F, u0b, v0b, bright);
                });
                poseStack.popPose();
            }
        }
        super.submit(s, poseStack, collector, camera);      // (its balloon: a roaming monster's "!")
    }

    private static void vertex(VertexConsumer buffer, PoseStack.Pose pose, float x, float y, float u, float v, int light) {
        buffer.addVertex(pose, x, y, 0.0F).setColor(-1).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY)
                .setLight(light).setNormal(pose, 0.0F, 1.0F, 0.0F);
    }
}
