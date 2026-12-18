package dev.bs2mc.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.bs2mc.map.MapLayout;
import dev.bs2mc.story.MapEvents;
import dev.bs2mc.map.VoxMap;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import org.joml.Matrix4f;

/** Library 101. Light the two stair flights independently of the ten progress torches. */
final class LibraryLight {
    private LibraryLight() {}

    // The server already selects the event page from V11. Only its lit row casts a glow.
    static boolean torch(MapLayout map, double x, double y, double z, int dir) {
        if (map == null || map.mapId() != 101 || dir != 6) return false;
        int local = (int) Math.round(x - map.ox());
        return local >= 35 && local <= 53 && (local & 1) == 1
                && Math.abs(y - map.oy() - MapEvents.TORCH_Y) < 0.1 && Math.abs(z - map.oz() - MapEvents.TORCH_Z) < 0.1;
    }

    static int landing(VoxMap.Face face) {
        int x = face.x(), z = face.z();
        if (face.dir() != 1) return 0;
        if (face.y() == 3 && z >= 24 && z < 30 && x >= 22 && x < 66) return 7;
        if (face.y() != -1) return 0;
        if (z >= 36 && z < 40 && x >= 22 && x < 66) return 7;
        if (z >= 72 && z < 82 && x >= 30 && x < 32) return 7;
        if (z >= 72 && z < 76 && x >= 59 && x < 64) return 7;
        return 0;
    }

    static boolean flight(VoxMap.Free q) {
        if (q.normal()[1] < 0.7F) return false;
        float[] p = q.pos();
        float x = q.x() + (p[0] + p[6]) / 2;
        float z = q.z() + (p[2] + p[8]) / 2;
        return z >= 30 && z < 36 && ((x >= 26 && x < 32) || (x >= 56 && x < 62))
                && Math.abs(p[1]-p[4]) > 1;
    }

    // Behind the flame, on the south-facing wall at z = 24. Depth testing hides it behind the shelves.
    static void glow(PoseStack stack, SubmitNodeCollector collector) {
        collector.submitCustomGeometry(stack, RenderTypes.debugQuads(), (pose, buffer) -> {
            for (int i = 0; i < 16; i++) {
                double a = i * Math.PI / 8, b = (i + 1) * Math.PI / 8;
                for (int ring = 0; ring < 3; ring++) {
                    point(buffer, pose.pose(), a, ring);
                    point(buffer, pose.pose(), a, ring + 1);
                    point(buffer, pose.pose(), b, ring + 1);
                    point(buffer, pose.pose(), b, ring);
                }
            }
        });
    }

    private static void point(VertexConsumer out, Matrix4f pose, double angle, int ring) {
        int alpha = switch (ring) { case 0 -> 118; case 1 -> 64; case 2 -> 16; default -> 0; };
        float x = (float) Math.cos(angle) * ring * 0.67F;
        float y = 3.35F + (float) Math.sin(angle) * ring * 0.8F;
        out.addVertex(pose, x, y, -0.05F).setColor(255, 153, 45, alpha);
    }
}
