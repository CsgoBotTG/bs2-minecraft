package dev.bs2mc.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.bs2mc.entity.FountainKind;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;

/** Lutwidge's octagonal basin. UVs are pixels in the original 96 x 112 character frame. */
final class FountainRenderer {
    private static final float[] X = new float[8], Z = new float[8];
    static {
        for (int i = 0; i < 8; i++) {
            double a = (i + 0.5) * Math.PI / 4;
            X[i] = (float) Math.cos(a);
            Z[i] = (float) Math.sin(a);
        }
    }

    static void submit(MapEventRenderer.State state, PoseStack stack, SubmitNodeCollector collector) {
        int light = state.lightCoords;
        boolean flowing = state.dir == 2;
        float age = state.ageInTicks;
        if (state.fountain == FountainKind.PARK) {
            int frame = ParkFountain.frame(age);
            collector.submitCustomGeometry(stack, RenderTypes.entityCutout(state.texture), (pose, buffer) -> {
                for (var v : ParkFountain.MESH) {
                    buffer.addVertex(pose, v.x(), v.y(), v.z()).setColor(v.color())
                            .setUv((864 + frame * 96 + v.u()) / 1152F, (288 + v.v()) / 768F)
                            .setOverlay(OverlayTexture.NO_OVERLAY).setLight(light)
                            .setNormal(pose, v.nx(), v.ny(), v.nz());
                }
            });
            return;
        }
        stack.pushPose();
        stack.scale(1.8F, 1.8F, 1.8F);
        collector.submitCustomGeometry(stack, RenderTypes.entityCutout(state.texture), (pose, buffer) -> {
            FountainRenderer model = new FountainRenderer(pose, buffer, light);
            model.draw(flowing, age);
        });
        stack.popPose();
    }

    private final PoseStack.Pose pose;
    private final VertexConsumer buffer;
    private final int light;

    private FountainRenderer(PoseStack.Pose pose, VertexConsumer buffer, int light) {
        this.pose = pose;
        this.buffer = buffer;
        this.light = light;
    }

    private void draw(boolean flowing, float age) {
        // Foot, carved panels, projecting rim and recessed water.
        band(1.58F, 0, 1.58F, .16F, 31, 108, 65, 103, 0xD5CEC3);
        band(1.58F, .16F, 1.48F, .23F, 31, 87, 65, 83, 0xFFFFFF);
        band(1.48F, .23F, 1.48F, .75F, 30, 104, 66, 89, 0xFFFFFF);
        band(1.48F, .75F, 1.60F, .80F, 31, 106, 65, 103, 0xAAA294);
        band(1.60F, .80F, 1.60F, .93F, 31, 90, 65, 86, 0xFFFFFF);
        band(1.60F, .93F, 1.28F, .93F, 31, 88, 65, 83, 0xFFFFFF);
        band(1.28F, .93F, 1.28F, .70F, 30, 91, 66, 102, 0xC6C9C4);
        float water = .73F + (flowing ? .012F * (float) Math.sin(age * .14F) : 0);
        band(1.29F, water, .37F, water, 16, 74, 30, 56, flowing ? 0xBFFFFF : 0x91ABB0);
        band(.47F, .70F, .47F, 1.09F, 34, 73, 62, 59, 0xFFFFFF);
        band(.47F, 1.09F, 0, 1.09F, 34, 60, 62, 55, 0xFFFFFF);
        // Keep the wings, shoulders and robe separate from the painted water behind them.
        // Narrower lower slices leave the silhouette visible from oblique angles.
        figure(26, 63, 2, 24, .20F);
        figure(27, 62, 24, 35, .19F);
        figure(34, 58, 35, 44, .16F);
        figure(38, 56, 44, 54, .14F);
        if (!flowing) return;
        for (int i = 0; i < 8; i++) {
            float u = (age / 5 + i) % 3;
            float y = 2.24F - .19F * i, z = .21F + i * .078F;
            float x = .24F + .01F * (float) Math.sin(age * .37F + i);
            float tex = 96 * (int) u;
            quad(x - .046F, y, z, x + .046F, y, z, x + .05F, y - .20F, z + .08F,
                    x - .05F, y - .20F, z + .08F, tex + 54, 45, tex + 58, 57, 0xFFFFFF);
        }
        float r = .11F + (age % 16) * .009F;
        quad(.24F-r,water+.02F,.82F-r, .24F+r,water+.02F,.82F-r, .24F+r,water+.02F,.82F+r,
                .24F-r,water+.02F,.82F+r, 50,69,65,81,0xFFFFFF);
    }

    private void figure(int left, int right, int top, int bottom, float d) {
        float l = (left - 46) * .045F, r = (right - 46) * .045F;
        float h = 1.09F + (54 - top) * .045F, b = 1.09F + (54 - bottom) * .045F;
        quad(l,h,d, r,h,d, r,b,d, l,b,d, left,112+top,right,112+bottom,0xFFFFFF);
        quad(r,h,-d, l,h,-d, l,b,-d, r,b,-d, left,112+top,right,112+bottom,0xCDC7BA);
        for (float x : new float[]{l, r})
            quad(x,h,-d, x,h,d, x,b,d, x,b,-d, 40,112+top,47,112+bottom,0xCAC1AF);
        for (float y : new float[]{h, b})
            quad(l,y,-d, r,y,-d, r,y,d, l,y,d, 37,133,54,139,0xDDD8CD);
    }

    private void band(float a, float y, float b, float h, float u, float v, float endU, float endV, int color) {
        for (int i = 0; i < 8; i++) {
            int j = (i + 1) % 8;
            quad(X[i]*a,y,Z[i]*a, X[j]*a,y,Z[j]*a, X[j]*b,h,Z[j]*b, X[i]*b,h,Z[i]*b, u,v,endU,endV,color);
        }
    }

    private void quad(float ax,float ay,float az, float bx,float by,float bz, float cx,float cy,float cz,
                      float dx,float dy,float dz, float u,float v,float u1,float v1,int color) {
        vertex(ax,ay,az,u,v,color);
        vertex(bx,by,bz,u1,v,color);
        vertex(cx,cy,cz,u1,v1,color);
        vertex(dx,dy,dz,u,v1,color);
    }

    private void vertex(float x, float y, float z, float u, float v, int color) {
        buffer.addVertex(pose, x, y, z).setColor(0xFF000000 | color).setUv(u / 288F, v / 448F)
                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, 0, 1, 0);
    }
}
