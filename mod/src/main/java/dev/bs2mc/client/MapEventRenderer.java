package dev.bs2mc.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import dev.bs2mc.entity.FountainKind;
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
        int mode, dir, index, pattern, opacity;
        boolean single, rowsFixed, corpse, note;
        float drop, shift;
        int cols, rows;
        FountainKind fountain = FountainKind.NONE;
        boolean shown, gear, body, libraryTorch;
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
        s.fountain = e.fountain();
        s.opacity = e.opacity();
        s.shown = !sheet.isEmpty() && s.opacity > 0;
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
        s.mode = layMode(e, bare);
        s.gear = s.mode == MapEventEntity.LYING && e.corpse()
                && (sheet.equals("!Map1_a") || sheet.equals("!Other3"));
        s.body = !s.gear && e.corpse() && !e.note() && e.footprint() != null;
        // The sword and helmet occupy only the lower half of a 64-pixel frame.
        if (s.gear && sheet.equals("!Other3")) s.h *= 0.5F;
        if (s.mode == MapEventEntity.PLANE && dev.bs2mc.entity.SpriteScale.shortDoor(sheet))
            s.h = dev.bs2mc.entity.SpriteScale.DOOR_HEIGHT;
        // a picture drawn high in its frame stands on its lowest drawn pixel (a corpse, a sword: not in the air)
        BattlerTextures.CharInfo info = BattlerTextures.charInfo(s.texture);
        int ci = s.single ? 0 : Math.clamp(e.index(), 0, 7);
        s.drop = s.mode == MapEventEntity.BILLBOARD && info != null ? info.bottom()[ci] / 16.0F * e.scale() : 0.0F;
        var door = e.doorFrame();
        s.shift = door == null ? 0 : door.shift(e.scale());
        if (door != null) s.drop = door.drop(e.scale());
        // rows that are not one thing seen from four sides keep the event's own row (sprites.js): things ('!'),
        // corpses (the rows of their sheets are different drawings), rows left empty, things lying, and someone below
        // the player who does not move (a fallen body drawn in 2D)
        s.note = e.note();
        // Keep the entire drawing inside its own two-block cell, even next to a wall.
        if (s.mode == MapEventEntity.LYING && e.corpse() && !e.note()) {
            float factor = Math.min(1F, 1.94F / Math.max(s.w, s.h));
            s.w *= factor;
            s.h *= factor;
        }
        s.corpse = s.mode == MapEventEntity.BILLBOARD && (e.corpse() || CORPSE.matcher(bare).find());
        s.rowsFixed = s.corpse || s.mode != MapEventEntity.BILLBOARD || sheet.matches("^[!$]*!.*") || CORPSE.matcher(bare).find()
                || (info != null && !info.views()[ci]) || (e.priority() == 0 && !e.moving()) || e.posed();
        s.dir = e.dir();
        s.libraryTorch = s.mode == MapEventEntity.PLANE && e.index() == 0 && sheet.equals("!_篝火")
                && LibraryLight.torch(ClientMaps.at(e.getBlockX(), e.getBlockZ()), e.getX(), e.getY(), e.getZ(), s.dir);
        s.index = e.index();
        s.pattern = e.pattern();
        // a picture whose rows are different drawings (a corpse slumped, a sword stuck in the ground): it stands on the
        // lowest pixel of the frame shown - each frame is drawn at its own height in its cell - and sinks a little into
        // the floor, lying low as the 2D drawing does, never hanging in the air
        if (s.mode == MapEventEntity.BILLBOARD && s.rowsFixed && info != null) {
            int row = Math.clamp((s.dir - 2) / 2, 0, 3);
            s.drop = info.frame(ci, row, s.pattern) / 16.0F * e.scale() + (CORPSE.matcher(bare).find() || e.posed() || e.priority() == 0 ? 0.15F : 0.0F);
        }
        s.yaw = e.getYRot();
        s.balloon = e.balloonId();
        // the game's balloon: 8 frames of 8 (at 60 a second), the last held
        s.balloonFrame = Math.min(7, (int) ((e.tickCount - e.balloonStart + partialTicks) * 3 / 8));
    }

    @Override
    public void submit(State s, PoseStack poseStack, SubmitNodeCollector collector, CameraRenderState camera) {
        if (!s.shown) return;
        if (s.fountain != FountainKind.NONE) {
            FountainRenderer.submit(s, poseStack, collector);
            return;
        }
        int dir = s.dir;
        poseStack.pushPose();
        if (s.mode == MapEventEntity.BILLBOARD) {
            poseStack.translate(0.0F, -s.drop, 0.0F);
            poseStack.mulPose(Axis.YP.rotationDegrees(180.0F - camera.yRot));
            // a dead body lies back on the floor (its 2D drawing is a body seen from above): leaning away from the
            // camera, so it reads as lying there from any side, still a picture, not a flat decal
            if (s.corpse) poseStack.mulPose(Axis.XP.rotationDegrees(CORPSE_LEAN));
        }
        if (s.mode == MapEventEntity.BILLBOARD && !s.rowsFixed) {
            // the side the camera sees: its facing turned into the camera's frame, where the camera looks from the south
            double dx = camera.pos.x - s.x, dz = camera.pos.z - s.z;
            double th = Math.atan2(dx, dz);
            int[] f = switch (dir) { case 4 -> new int[] {-1, 0}; case 6 -> new int[] {1, 0}; case 8 -> new int[] {0, -1}; default -> new int[] {0, 1}; };
            double ex = f[0] * Math.cos(-th) + f[1] * Math.sin(-th), ez = -f[0] * Math.sin(-th) + f[1] * Math.cos(-th);
            dir = Math.abs(ez) >= Math.abs(ex) ? (ez > 0 ? 2 : 8) : (ex > 0 ? 6 : 4);
        } else if (s.mode == MapEventEntity.BILLBOARD) {
            // (turned already)
        } else if (s.mode == MapEventEntity.PLANE) {
            poseStack.mulPose(Axis.YP.rotationDegrees(-s.yaw));
            poseStack.translate(s.shift, -s.drop, 0.0F);
        } else {
            poseStack.translate(0.0F, 0.04F, 0.0F);                // (over the floor, not in it)
            poseStack.mulPose(Axis.YP.rotationDegrees(-s.yaw));
            poseStack.mulPose(Axis.XP.rotationDegrees(-90.0F));
        }
        int col = (s.single ? 0 : (s.index % 4) * 3) + Math.clamp(s.pattern, 0, 2);
        int row = (s.single ? 0 : (s.index / 4) * 4) + Math.clamp((dir - 2) / 2, 0, 3);
        float u0 = col / (float) s.cols, u1 = (col + 1) / (float) s.cols, v0 = row / (float) s.rows, v1 = (row + 1) / (float) s.rows;
        float top = s.gear && s.rows == 8 && s.index == 3 && dir == 4 ? v0 + 0.375F / s.rows : v0;
        float bottom = top != v0 ? v1 - 0.125F / s.rows : v1;
        if (s.libraryTorch && Bs2ClientConfig.TORCH_GLOW.get()) LibraryLight.glow(poseStack, collector);
        poseStack.scale(s.w, s.h, 1.0F);
        if (s.mode == MapEventEntity.LYING) poseStack.translate(0.0F, -0.5F, 0.0F);   // (lying: centred on its spot)
        int light = s.note || s.libraryTorch ? 0xF000F0 : s.lightCoords;    // (writing to read: never lost in the dark)
        if (s.note) {
            // its glow: the drawing again, added on, a little larger, slowly pulsing
            float k = 0.55F + 0.45F * (float) Math.sin(s.ageInTicks * 0.12F);
            int c = (s.opacity << 24) | ((int) (255 * k) << 16) | ((int) (60 * k) << 8) | (int) (60 * k);
            poseStack.pushPose();
            poseStack.translate(0.0F, 0.5F, 0.01F);
            poseStack.scale(1.25F, 1.25F, 1.0F);
            poseStack.translate(0.0F, -0.5F, 0.0F);
            collector.submitCustomGeometry(poseStack, RenderTypes.eyes(s.texture), (pose, buffer) -> {
                vertex(buffer, pose, -0.5F, 0.0F, u0, v1, light, c);
                vertex(buffer, pose, 0.5F, 0.0F, u1, v1, light, c);
                vertex(buffer, pose, 0.5F, 1.0F, u1, v0, light, c);
                vertex(buffer, pose, -0.5F, 1.0F, u0, v0, light, c);
            });
            poseStack.popPose();
        }
        int color = (s.opacity << 24) | 0xFFFFFF;
        var layer = s.opacity == 255 ? RenderTypes.entityCutout(s.texture) : RenderTypes.entityTranslucent(s.texture);
        boolean gear = s.gear, body = s.body;
        collector.submitCustomGeometry(poseStack, layer, (pose, buffer) -> {
            // Keep the frame boundary on the paving. Only lift the centre of a low obstacle.
            if (body) {
                for (int j = 0; j < 4; j++) for (int i = 0; i < 4; i++) {
                    bodyVertex(buffer, pose, i, j, u0, u1, bottom, top, light, color);
                    bodyVertex(buffer, pose, i + 1, j, u0, u1, bottom, top, light, color);
                    bodyVertex(buffer, pose, i + 1, j + 1, u0, u1, bottom, top, light, color);
                    bodyVertex(buffer, pose, i, j + 1, u0, u1, bottom, top, light, color);
                }
                return;
            }
            // In the floor plane local Z points up. Darken the rim under each piece of dropped armour.
            int layers = gear ? 16 : 1;
            for (int i = 0; i < layers; i++) {
                float z = i / 80F;
                int tint = i + 1 == layers ? color : (color & 0xFF000000) | 0x696969;
                vertex(buffer, pose, -0.5F, 0, u0, bottom, light, tint, z, gear);
                vertex(buffer, pose, 0.5F, 0, u1, bottom, light, tint, z, gear);
                vertex(buffer, pose, 0.5F, 1, u1, top, light, tint, z, gear);
                vertex(buffer, pose, -0.5F, 1, u0, top, light, tint, z, gear);
            }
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

    /** How far a corpse leans back from upright (degrees). */
    private static final float CORPSE_LEAN = -62.0F;
    private static final java.util.regex.Pattern CORPSE = java.util.regex.Pattern.compile("死体|Damage\\d|骸骨");
    private static final java.util.regex.Pattern FLAT = java.util.regex.Pattern.compile("血|足跡|footprint|魔法陣|hexagram", java.util.regex.Pattern.CASE_INSENSITIVE);

    /**
     * How it stands now, by the page that is on (sprites.js layMode): on a wall or in a doorway as the map placed it;
     * below the player - blood, footprints, magic circles, things ('!') - lying on the floor; someone below the player
     * (a corpse, a fallen body) upright on its lowest pixel; the rest upright, turned to the camera.
     */
    private static int layMode(MapEventEntity e, String bare) {
        if (e.mode() == MapEventEntity.PLANE) return MapEventEntity.PLANE;
        if (e.mode() == MapEventEntity.LYING && e.corpse()) return MapEventEntity.LYING;
        boolean object = e.sheet().matches("^[!$]*!.*");
        if (e.priority() == 0 && (object || FLAT.matcher(bare).find()) && !e.moving()) return MapEventEntity.LYING;
        if (e.through() && object) return MapEventEntity.LYING;
        if (e.priority() == 0 && e.mode() == MapEventEntity.LYING && object) return MapEventEntity.LYING;
        return MapEventEntity.BILLBOARD;
    }

    private static void bodyVertex(VertexConsumer buffer, PoseStack.Pose pose, int i, int j,
                                   float u0, float u1, float bottom, float top, int light, int color) {
        float x = i * 0.25F, y = j * 0.25F;
        float height = 0.32F * (4 * x * (1 - x)) * (4 * y * (1 - y));
        vertex(buffer, pose, x - 0.5F, y, u0 + (u1 - u0) * x, bottom + (top - bottom) * y, light, color, height, true);
    }

    private static void vertex(VertexConsumer buffer, PoseStack.Pose pose, float x, float y, float u, float v, int light) {
        vertex(buffer, pose, x, y, u, v, light, -1);
    }

    private static void vertex(VertexConsumer buffer, PoseStack.Pose pose, float x, float y, float u, float v, int light, int color) {
        vertex(buffer, pose, x, y, u, v, light, color, 0, false);
    }

    private static void vertex(VertexConsumer buffer, PoseStack.Pose pose, float x, float y, float u, float v,
                               int light, int color, float z, boolean floor) {
        buffer.addVertex(pose, x, y, z).setColor(color).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY)
                .setLight(light).setNormal(pose, 0.0F, floor ? 0 : 1, floor ? 1 : 0);
    }
}
