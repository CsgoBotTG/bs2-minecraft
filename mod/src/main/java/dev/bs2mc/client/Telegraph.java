package dev.bs2mc.client;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.bs2mc.Bs2Mc;
import dev.bs2mc.combat.TelegraphData;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;

/**
 * The area of an enemy's coming blow, drawn flat on the floor as in the VR mod (telegraph.js): the whole area faint,
 * the part the blow has "filled" so far stronger (it fills from the enemy outwards and is full the moment the blow
 * lands), and a bright edge. Colour: red - a guard holds it, pink - it does not, purple - a sure hit.
 */
final class Telegraph {
    /** One white pixel to draw coloured shapes with (the shapes take their colour from the vertices). */
    private static final Identifier WHITE = Identifier.fromNamespaceAndPath(Bs2Mc.MODID, "white");
    private static boolean whiteMade;
    private static final int LIGHT = 0xF000F0;              // full brightness: the warning glows in the dark too
    private static final float EDGE = 0.22F, FRONT = 0.16F;

    /** What the renderer copies from the enemy's synched telegraph for one frame (shape 0 = none). */
    static final class State {
        int shape;
        double x, z, y, aim, radius, half, width;
        int color;
        float progress;
        /** The last {@link #FLASH_TICKS} before the blow: the edge flashes white (the cue for a perfect guard). */
        boolean flash;
    }

    static final int FLASH_TICKS = 4;

    private Telegraph() {}

    static void read(TelegraphData t, long gameTime, float partialTicks, State out) {
        out.shape = t.shape();
        if (out.shape == 0) return;
        out.x = t.x();
        out.z = t.z();
        out.y = t.y();
        out.aim = t.aim();
        out.radius = t.radius();
        out.half = t.half();
        out.width = t.width();
        out.color = t.color() & 0xFFFFFF;
        long t0 = t.start(), t1 = t.end();
        out.progress = t1 <= t0 ? 1F : (float) Math.max(0, Math.min(1, (gameTime + partialTicks - t0) / (double) (t1 - t0)));
        out.flash = t1 - (gameTime + partialTicks) <= FLASH_TICKS;
    }

    static Identifier white() {
        if (!whiteMade) {
            whiteMade = true;
            NativeImage image = new NativeImage(1, 1, false);
            image.setPixel(0, 0, 0xFFFFFFFF);
            Minecraft.getInstance().getTextureManager().register(WHITE, new DynamicTexture(() -> "bs2mc white", image));
        }
        return WHITE;
    }

    /**
     * Draws {@code t} with the pose at the enemy's feet ({@code ex, ey, ez} in the world): the shape's own world
     * coordinates become offsets from there.
     */
    static void submit(State t, double ex, double ey, double ez, PoseStack poseStack, SubmitNodeCollector collector) {
        if (t.shape == 0) return;
        float ox = (float) (t.x - ex), oz = (float) (t.z - ez), y = (float) (t.y - ey) + 0.06F;
        float ye = y + 0.02F;                               // the edge a little above (no flicker where layers meet)
        // (stronger than the VR mod's: on the game's dark red floors - carpets, blood - a faint red area did not show)
        int faint = argb(0.38F, t.color), fill = argb(0.72F, t.color), edge = argb(1.0F, t.flash ? 0xFFF4E0 : t.color);
        int front = argb(0.95F, 0xFFF4E0);                  // the filling's front: how near the blow is, at a glance
        collector.submitCustomGeometry(poseStack, RenderTypes.entityTranslucent(white()), (pose, buffer) -> {
            float r = (float) t.radius, p = t.progress;
            switch (t.shape) {
                case 1 -> {                                         // fan
                    float a0 = (float) (t.aim - t.half), a1 = (float) (t.aim + t.half);
                    band(buffer, pose, ox, y, oz, 0, r * p, a0, a1, fill);
                    band(buffer, pose, ox, y, oz, r * p, r, a0, a1, faint);
                    band(buffer, pose, ox, ye, oz, r - EDGE, r, a0, a1, edge);
                    band(buffer, pose, ox, ye, oz, Math.max(0, r * p - FRONT), r * p, a0, a1, front);
                    float c0 = (float) Math.cos(a0), s0 = (float) Math.sin(a0), c1 = (float) Math.cos(a1), s1 = (float) Math.sin(a1);
                    strip(buffer, pose, ox, ye, oz, c0, s0, r, edge);
                    strip(buffer, pose, ox, ye, oz, c1, s1, r, edge);
                }
                case 2 -> {                                         // circle
                    float full = (float) (2 * Math.PI);
                    band(buffer, pose, ox, y, oz, 0, r * p, 0, full, fill);
                    band(buffer, pose, ox, y, oz, r * p, r, 0, full, faint);
                    band(buffer, pose, ox, ye, oz, r - EDGE, r, 0, full, edge);
                    band(buffer, pose, ox, ye, oz, Math.max(0, r * p - FRONT), r * p, 0, full, front);
                }
                case 3 -> {                                         // line (a shot)
                    float c = (float) Math.cos(t.aim), s = (float) Math.sin(t.aim), w = (float) t.width / 2;
                    rect(buffer, pose, ox, y, oz, c, s, 0, r * p, -w, w, fill);
                    rect(buffer, pose, ox, y, oz, c, s, r * p, r, -w, w, faint);
                    rect(buffer, pose, ox, ye, oz, c, s, 0, r, -w, -w + EDGE, edge);
                    rect(buffer, pose, ox, ye, oz, c, s, 0, r, w - EDGE, w, edge);
                    rect(buffer, pose, ox, ye, oz, c, s, Math.max(0, r * p - FRONT), r * p, -w, w, front);
                }
                default -> { }
            }
        });
    }

    /** The ring between radii r0..r1 over angles a0..a1 (world angle: atan2(dz, dx)), around (cx, cz). */
    private static void band(VertexConsumer b, PoseStack.Pose pose, float cx, float y, float cz, float r0, float r1, float a0, float a1, int color) {
        if (r1 - r0 < 0.01F) return;
        int n = Math.max(4, Math.min(64, (int) Math.ceil((a1 - a0) * r1 / 0.4F)));
        for (int i = 0; i < n; i++) {
            float u0 = a0 + (a1 - a0) * i / n, u1 = a0 + (a1 - a0) * (i + 1) / n;
            float c0 = (float) Math.cos(u0), s0 = (float) Math.sin(u0), c1 = (float) Math.cos(u1), s1 = (float) Math.sin(u1);
            vertex(b, pose, cx + c0 * r0, y, cz + s0 * r0, color);
            vertex(b, pose, cx + c0 * r1, y, cz + s0 * r1, color);
            vertex(b, pose, cx + c1 * r1, y, cz + s1 * r1, color);
            vertex(b, pose, cx + c1 * r0, y, cz + s1 * r0, color);
        }
    }

    /** A thin bright strip from (cx, cz) along direction (c, s), {@code len} long: a fan's straight edge. */
    private static void strip(VertexConsumer b, PoseStack.Pose pose, float cx, float y, float cz, float c, float s, float len, int color) {
        rect(b, pose, cx, y, cz, c, s, 0, len, -EDGE / 2, EDGE / 2, color);
    }

    /** The rectangle along (c, s) from {@code d0} to {@code d1}, across from {@code w0} to {@code w1}. */
    private static void rect(VertexConsumer b, PoseStack.Pose pose, float cx, float y, float cz, float c, float s,
                             float d0, float d1, float w0, float w1, int color) {
        if (d1 - d0 < 0.01F) return;
        vertex(b, pose, cx + c * d0 - s * w0, y, cz + s * d0 + c * w0, color);
        vertex(b, pose, cx + c * d1 - s * w0, y, cz + s * d1 + c * w0, color);
        vertex(b, pose, cx + c * d1 - s * w1, y, cz + s * d1 + c * w1, color);
        vertex(b, pose, cx + c * d0 - s * w1, y, cz + s * d0 + c * w1, color);
    }

    private static void vertex(VertexConsumer b, PoseStack.Pose pose, float x, float y, float z, int color) {
        b.addVertex(pose, x, y, z).setColor(color).setUv(0.5F, 0.5F).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LIGHT).setNormal(pose, 0, 1, 0);
    }

    private static int argb(float alpha, int rgb) {
        return Math.round(alpha * 255) << 24 | rgb;
    }
}
