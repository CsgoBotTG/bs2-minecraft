package dev.bs2mc.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;

/** Hanging brass lantern. Take the wick and the metal from the active 32px RTP frame. */
final class WallLantern {
    private static final float[] X = {0, .7071F, 1, .7071F, 0, -.7071F, -1, -.7071F};
    private static final int BRASS = 0xFFE0BE93, IRON = 0xFF51474A;

    private final PoseStack.Pose pose;
    private final VertexConsumer buffer;
    private final int light, column;

    private WallLantern(PoseStack.Pose pose, VertexConsumer buffer, int light, int column) {
        this.pose = pose;
        this.buffer = buffer;
        this.light = light;
        this.column = column;
    }

    static boolean matches(String sheet, int index, int dir, int w, int h) {
        return sheet.equals("!Flame") && index == 1 && dir == 4 && w == 384 && h == 256;
    }

    static void submit(PoseStack stack, SubmitNodeCollector collector, MapEventRenderer.State s, int column) {
        if (Bs2ClientConfig.TORCH_GLOW.get()) {
            stack.pushPose();
            stack.translate(0, -.81F, .04F);
            stack.scale(.52F, .52F, .52F);
            LibraryLight.glow(stack, collector);
            stack.popPose();
        }
        int light = s.lightCoords;
        collector.submitCustomGeometry(stack, RenderTypes.entityCutout(s.texture), (pose, buffer) ->
                new WallLantern(pose, buffer, light, column).draw());
    }

    private void draw() {
        // y, radius, projection from the wall. The final three rings return into the masonry.
        band(.43F, 0, .40F, .52F, .20F, .40F, IRON);
        band(.52F, .20F, .40F, .61F, .29F, .40F, BRASS);
        band(.61F, .29F, .40F, .68F, .24F, .40F, IRON);
        band(.68F, .24F, .40F, 1.06F, .27F, .40F, 0xFFFFDBA0);
        band(1.06F, .27F, .40F, 1.10F, .35F, .40F, IRON);
        band(1.10F, .35F, .40F, 1.17F, .35F, .40F, BRASS);
        band(1.17F, .35F, .40F, 1.36F, .11F, .40F, 0xFF988573);
        band(1.36F, .11F, .40F, 1.45F, .075F, .40F, BRASS);
        band(1.45F, .075F, .40F, 1.57F, .048F, .40F, IRON);
        band(1.57F, .048F, .40F, 1.65F, .055F, .29F, IRON);
        band(1.65F, .055F, .29F, 1.74F, .09F, -.13F, IRON);
        for (int i = 1; i < 8; i += 2) {
            vertex(i, .68F, .26F, .40F, -.022F, IRON);
            vertex(i, .68F, .26F, .40F, .022F, IRON);
            vertex(i, 1.08F, .29F, .40F, .022F, IRON);
            vertex(i, 1.08F, .29F, .40F, -.022F, IRON);
        }
    }

    private void band(float y, float r, float z, float top, float radius, float end, int color) {
        for (int i = 0; i < 8; i++) {
            vertex(i, y, r, z, 0, color);
            vertex(i + 1, y, r, z, 0, color);
            vertex(i + 1, top, radius, end, 0, color);
            vertex(i, top, radius, end, 0, color);
        }
    }

    private void vertex(int i, float y, float r, float z, float offset, int color) {
        float x = X[i & 7], normal = X[(i + 2) & 7];
        boolean glass = color == 0xFFFFDBA0;
        float u = column * 32 + 15.5F + 3 * x;
        float v = glass ? y < 1 ? 19.5F : 15.5F : 12.5F;
        buffer.addVertex(pose, r * x + offset * normal, y, z + r * normal - offset * x)
                .setColor(color).setUv(u / 384, (32 + v) / 256)
                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(glass ? 0xF000F0 : light)
                .setNormal(pose, x, .2F, normal);
    }
}
