package dev.bs2mc.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import dev.bs2mc.entity.TeaCat;
import dev.bs2mc.entity.FloorDrawing;
import dev.bs2mc.entity.FountainKind;
import dev.bs2mc.entity.MapEventEntity;
import java.util.WeakHashMap;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.AABB;

/**
 * Draws one of the game's events: a frame of its character sheet (VX Ace: 4 x 2 characters of 3 patterns x 4
 * directions, or one character with a '$' name; a '!' name is a thing, not lifted) on a quad standing on its foot.
 * A billboard turns to the camera and shows the side of the character the camera sees (the VR mod's sprites.js);
 * a plane keeps its own yaw; a lying one lies on the floor.
 */
public class MapEventRenderer extends EntityRenderer<MapEventEntity, MapEventRenderer.State> {
    private final WeakHashMap<MapEventEntity, PatrolWalk> walks = new WeakHashMap<>();

    public static class State extends EntityRenderState {
        Identifier texture;
        boolean patrol, perched;
        EventRelief relief;
        float u0, v0, u1, v1, w, h, yaw;
        int mode, dir, index, pattern, opacity;
        boolean single, rowsFixed, corpse, note;
        float drop, shift;
        int cols, rows;
        FountainKind fountain = FountainKind.NONE;
        boolean shown, gear, body, libraryTorch, lantern, flame;
        int balloon, balloonFrame;
        int headTint, footTint;
    }

    public MapEventRenderer(EntityRendererProvider.Context context) {
        super(context);
        this.shadowRadius = 0.0F;
    }

    @Override
    protected float getShadowRadius(State state) {
        return state.patrol ? Math.clamp(state.boundingBoxWidth * .4F, .28F, .68F) : 0;
    }

    @Override
    public State createRenderState() {
        return new State();
    }

    @Override
    protected AABB getBoundingBoxForCulling(MapEventEntity e) {
        AABB box = super.getBoundingBoxForCulling(e);
        String sheet = e.sheet();
        if (sheet.isEmpty() || e.opacity() == 0 || e.mode() == MapEventEntity.LYING) return box;
        if (e.patrolArt() > 0) box = box.inflate(1, 0, 1).setMaxY(Math.max(box.maxY, e.getY() + 3));
        box = frameBounds(box, sheet, e.scale(), BattlerTextures.characterSizeIfLoaded(sheet));
        var offset = WaterSurface.offset(e);
        return offset == null ? box : box.move(offset);
    }

    // Keep the top of tall artwork in view without changing movement or interaction.
    static AABB frameBounds(AABB box, String sheet, float scale, int[] size) {
        // The first door (1/e6) has a 32 x 64 frame even before its first draw.
        if (size == null && !sheet.equals("!Door3")) return box;
        boolean single = sheet.startsWith("$") || sheet.startsWith("!$");
        double pixels = size == null ? 64 : size[1] / (single ? 4.0 : 8.0);
        double top = box.minY + pixels * scale / dev.bs2mc.entity.SpriteScale.PIXELS;
        return top > box.maxY ? box.setMaxY(top) : box;
    }

    @Override
    public void extractRenderState(MapEventEntity e, State s, float partialTicks) {
        s.patrol = e.mode() == MapEventEntity.BILLBOARD && (e.patrolArt() > 0 || e.isPickable());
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
        s.mode = FloorDrawing.mode(e);
        var offset = WaterSurface.offset(e);
        if (offset != null) {
            s.x += offset.x;
            s.y += offset.y;
            s.z += offset.z;
            s.mode = MapEventEntity.BILLBOARD;
        }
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
        s.flame = sheet.equals("!Flame");
        s.lantern = s.mode == MapEventEntity.PLANE && s.opacity == 255
                && WallLantern.matches(sheet, e.index(), s.dir, size[0], size[1]);
        s.index = ci;
        s.perched = sheet.equals(TeaCat.SHEET) && s.mode == MapEventEntity.BILLBOARD && ci == 0
                && size[0] == 132 && size[1] == 192 && TeaCat.perched(ClientMaps.at(e.getBlockX(), e.getBlockZ()), e.position());
        s.pattern = s.perched ? TeaCat.pattern(e.level().getGameTime()) : e.pattern();
        if (s.patrol && !s.rowsFixed && info != null && info.canWalk(ci)) {
            s.pattern = walks.computeIfAbsent(e, key -> new PatrolWalk())
                    .pattern(s.pattern, e.tickCount, e.getX(), e.getZ());
        }
        // a picture whose rows are different drawings (a corpse slumped, a sword stuck in the ground): it stands on the
        // lowest pixel of the frame shown - each frame is drawn at its own height in its cell - and sinks a little into
        // the floor, lying low as the 2D drawing does, never hanging in the air
        if (s.mode == MapEventEntity.BILLBOARD && s.rowsFixed && info != null) {
            int row = Math.clamp((s.dir - 2) / 2, 0, 3);
            s.drop = info.frame(ci, row, s.pattern) / 16.0F * e.scale() + (CORPSE.matcher(bare).find() || e.posed() || e.priority() == 0 ? 0.15F : 0.0F);
        }
        // Preserve the colours of signals, pickups, motionless props and the cat in the tree.
        s.headTint = s.footTint = -1;
        if (s.mode == MapEventEntity.BILLBOARD && !s.rowsFixed && !s.perched && !s.note && !s.flame) {
            s.headTint = SpriteLighting.tint(s.x, s.y+s.h-s.drop, s.z, true);
            s.footTint = SpriteLighting.tint(s.x, s.y, s.z, false);
        }
        s.yaw = e.getYRot();
        s.relief = !s.patrol && !e.moving() && !s.note && !s.corpse && s.mode != MapEventEntity.LYING
                ? EventRelief.match(sheet, ci, size[0], size[1]) : null;
        // Only the framed wall planes use these four door outlines. The active
        // entity owns the doorway offset and decides if this is a wall plane.
        if (s.relief == EventRelief.FRAMED && (door == null || s.mode != MapEventEntity.PLANE)) s.relief = null;
        if (s.relief == EventRelief.GATE) {
            var map = ClientMaps.at(e.getBlockX(), e.getBlockZ());
            if (s.mode != MapEventEntity.PLANE || map == null || !map.vox()
                    || !s.relief.fitsGate(map.mapId(), s.x-map.ox(), s.z-map.oz())) s.relief = null;
        }
        // Retain the per-frame floor offset of free-standing objects, and the original
        // yaw and anchor of wall-mounted ones. Never rotate a mirror with the observer.
        if (s.relief != null && s.mode == MapEventEntity.BILLBOARD) {
            s.mode = MapEventEntity.PLANE;
            s.yaw = 0;
        }
        if (s.relief == EventRelief.MIRROR) {
            var map = ClientMaps.at(e.getBlockX(), e.getBlockZ());
            if (map != null && map.vox() && s.relief.recessed(map.mapId(), s.x-map.ox(), s.z-map.oz())) {
                // The gallery now has a niche. Only the light sample belongs in the aisle.
                var probe = net.minecraft.core.BlockPos.containing(s.x, s.y + s.h/2, s.z + 1.04);
                s.lightCoords = net.minecraft.util.LightCoordsUtil.pack(getBlockLightLevel(e, probe), getSkyLightLevel(e, probe));
            }
        }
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
        if (s.mode == MapEventEntity.BILLBOARD && !s.rowsFixed)
            dir = view(dir, camera.pos.x - s.x, camera.pos.z - s.z);
        sheet(s, poseStack, collector, camera, dir);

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

    /** Direction in the observer's frame. The rear cone matches the server's backstab check. */
    static int view(int dir, double dx, double dz) {
        return switch (dir) {
            case 4 -> EnemyArt.view(-1, 0, dx, dz);
            case 6 -> EnemyArt.view(1, 0, dx, dz);
            case 8 -> EnemyArt.view(0, -1, dx, dz);
            default -> EnemyArt.view(0, 1, dx, dz);
        };
    }

    private static void sheet(State s, PoseStack poseStack, SubmitNodeCollector collector, CameraRenderState camera, int dir) {
        poseStack.pushPose();
        if (s.mode == MapEventEntity.BILLBOARD) {
            poseStack.translate(0.0F, -s.drop, 0.0F);
            if (s.patrol || s.perched) poseStack.mulPose(Axis.YP.rotation(EnemyArt.angle(camera, s.x, s.z)));
            else poseStack.mulPose(Axis.YP.rotationDegrees(180.0F - camera.yRot));
            // Keep the paws on the branch without sharing its plane at a straight-on angle.
            if (s.perched) poseStack.translate(0, 0, TeaCat.BIAS);
            // a dead body lies back on the floor (its 2D drawing is a body seen from above): leaning away from the
            // camera, so it reads as lying there from any side, still a picture, not a flat decal
            if (s.corpse) poseStack.mulPose(Axis.XP.rotationDegrees(CORPSE_LEAN));
        } else if (s.mode == MapEventEntity.PLANE) {
            poseStack.mulPose(Axis.YP.rotationDegrees(-s.yaw));
            poseStack.translate(s.shift, -s.drop, 0.0F);
        } else {
            poseStack.translate(0.0F, FloorDrawing.LIFT, 0.0F);                // (over the floor, not in it)
            poseStack.mulPose(Axis.YP.rotationDegrees(-s.yaw));
            poseStack.mulPose(Axis.XP.rotationDegrees(-90.0F));
        }
        int col = (s.single ? 0 : (s.index % 4) * 3) + Math.clamp(s.pattern, 0, 2);
        if (s.lantern) {
            WallLantern.submit(poseStack, collector, s, col);
            poseStack.popPose();
            return;
        }
        int row = (s.single ? 0 : (s.index / 4) * 4) + Math.clamp((dir - 2) / 2, 0, 3);
        float u0 = col / (float) s.cols, u1 = (col + 1) / (float) s.cols, v0 = row / (float) s.rows, v1 = (row + 1) / (float) s.rows;
        float top = s.gear && s.rows == 8 && s.index == 3 && dir == 4 ? v0 + 0.375F / s.rows : v0;
        float bottom = top != v0 ? v1 - 0.125F / s.rows : v1;
        if (s.libraryTorch && Bs2ClientConfig.TORCH_GLOW.get()) LibraryLight.glow(poseStack, collector);
        poseStack.scale(s.w, s.h, 1.0F);
        if (s.relief != null && s.opacity == 255 && s.relief.submit(poseStack, collector, s, col, row)) {
            poseStack.popPose();
            return;
        }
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
        // Under the tea tree canopy the pale sprite otherwise receives full skylight.
        int color = (s.opacity << 24) | (s.perched ? 0xD4D4D4 : 0xFFFFFF);
        var layer = s.opacity == 255 && !s.flame ? RenderTypes.entityCutout(s.texture) : RenderTypes.entityTranslucent(s.texture);
        int foot = color & s.footTint, head = color & s.headTint;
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
                int tint = i + 1 == layers ? foot : (color & 0xFF000000) | 0x696969;
                int upper = gear ? tint : head;
                vertex(buffer, pose, -0.5F, 0, u0, bottom, light, tint, z, gear);
                vertex(buffer, pose, 0.5F, 0, u1, bottom, light, tint, z, gear);
                vertex(buffer, pose, 0.5F, 1, u1, top, light, upper, z, gear);
                vertex(buffer, pose, -0.5F, 1, u0, top, light, upper, z, gear);
            }
        });
        poseStack.popPose();
    }

    /** How far a corpse leans back from upright (degrees). */
    private static final float CORPSE_LEAN = -62.0F;
    private static final java.util.regex.Pattern CORPSE = java.util.regex.Pattern.compile("死体|Damage\\d|骸骨");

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
