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
    private static final float EDGE = 0.14F, FRONT = 0.10F;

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
        out.progress = t1 <= t0 ? 1F : (float) Math.max(0, Math.min(1, ((gameTime - t0) + partialTicks) / (double) (t1 - t0)));
        out.flash = (t1 - gameTime) - partialTicks <= FLASH_TICKS;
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
        int edge = argb(1F, t.flash ? 0xFFF4E0 : t.color);
        // Full-bright and depth-tested, without the back-face darkening of entityTranslucent.
        collector.submitCustomGeometry(poseStack, RenderTypes.eyes(white()), (pose, buffer) -> {
            float r = (float) t.radius;
            if (t.shape == 3) {
                float c = (float) Math.cos(t.aim), s = (float) Math.sin(t.aim), w = (float) t.width / 2;
                drawBands(t, r, edge, (from, to, start, end) ->
                        rect(buffer, pose, ox, y, oz, c, s, from, to, -w, w, start, end));
                rect(buffer, pose, ox, y + 0.01F, oz, c, s, 0, r, -w, -w + EDGE, edge, edge);
                rect(buffer, pose, ox, y + 0.01F, oz, c, s, 0, r, w - EDGE, w, edge, edge);
            } else if (t.shape == 1 || t.shape == 2) {
                float a0 = t.shape == 1 ? (float) (t.aim - t.half) : 0F;
                float a1 = t.shape == 1 ? (float) (t.aim + t.half) : (float) (2 * Math.PI);
                // Adjacent bands must share vertices, including along the moving front.
                int n = Math.clamp((int) Math.ceil((a1 - a0) * r / 0.4F), 4, 64);
                drawBands(t, r, edge, (from, to, start, end) ->
                        band(buffer, pose, ox, y, oz, from, to, a0, a1, n, start, end));
                if (t.shape == 1) {
                    strip(buffer, pose, ox, y + 0.01F, oz, (float) Math.cos(a0), (float) Math.sin(a0), r, edge);
                    strip(buffer, pose, ox, y + 0.01F, oz, (float) Math.cos(a1), (float) Math.sin(a1), r, edge);
                }
            }
        });
    }

    @FunctionalInterface
    private interface Band {
        void draw(float from, float to, int start, int end);
    }

    /** One continuous surface. A brighter crest travels to the limit of the actual hit area. */
    private static void drawBands(State t, float radius, int edge, Band band) {
        float reach = radius * t.progress;
        float crest = Math.max(0, reach - FRONT);
        float glow = Math.max(0, crest - 0.31F);
        float rim = Math.max(reach, radius - EDGE);
        float inside = Math.max(reach, rim - 0.24F);
        int hot = argb(0.94F, 0xFFF4E0);
        int fill = argb(0.60F, t.color);
        int faint = argb(0.26F, t.color);
        band.draw(0, glow, argb(0.35F, t.color), fill);
        band.draw(glow, crest, fill, argb(0.92F, t.color));
        band.draw(crest, reach, hot, hot);
        band.draw(reach, inside, faint, faint);
        band.draw(inside, rim, faint, argb(0.65F, t.color));
        band.draw(rim, radius, edge, edge);
    }

    /** The ring between radii r0..r1 over angles a0..a1 (world angle: atan2(dz, dx)), around (cx, cz). */
    private static void band(VertexConsumer b, PoseStack.Pose pose, float cx, float y, float cz, float r0, float r1, float a0, float a1, int n, int start, int end) {
        if (r1 <= r0) return;
        for (int i = 0; i < n; i++) {
            float u0 = a0 + (a1 - a0) * i / n, u1 = a0 + (a1 - a0) * (i + 1) / n;
            float c0 = (float) Math.cos(u0), s0 = (float) Math.sin(u0), c1 = (float) Math.cos(u1), s1 = (float) Math.sin(u1);
            vertex(b, pose, cx + c1 * r0, y, cz + s1 * r0, start);
            vertex(b, pose, cx + c1 * r1, y, cz + s1 * r1, end);
            vertex(b, pose, cx + c0 * r1, y, cz + s0 * r1, end);
            vertex(b, pose, cx + c0 * r0, y, cz + s0 * r0, start);
        }
    }

    /** A thin bright strip from (cx, cz) along direction (c, s), {@code len} long: a fan's straight edge. */
    private static void strip(VertexConsumer b, PoseStack.Pose pose, float cx, float y, float cz, float c, float s, float len, int color) {
        rect(b, pose, cx, y, cz, c, s, 0, len, -EDGE / 2, EDGE / 2, color, color);
    }

    /** The rectangle along (c, s) from {@code d0} to {@code d1}, across from {@code w0} to {@code w1}. */
    private static void rect(VertexConsumer b, PoseStack.Pose pose, float cx, float y, float cz, float c, float s,
                             float d0, float d1, float w0, float w1, int start, int end) {
        if (d1 <= d0) return;
        vertex(b, pose, cx + c * d0 - s * w1, y, cz + s * d0 + c * w1, start);
        vertex(b, pose, cx + c * d1 - s * w1, y, cz + s * d1 + c * w1, end);
        vertex(b, pose, cx + c * d1 - s * w0, y, cz + s * d1 + c * w0, end);
        vertex(b, pose, cx + c * d0 - s * w0, y, cz + s * d0 + c * w0, start);
    }

    private static void vertex(VertexConsumer b, PoseStack.Pose pose, float x, float y, float z, int color) {
        b.addVertex(pose, x, y, z).setColor(color).setUv(0.5F, 0.5F).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LIGHT).setNormal(pose, 0, 1, 0);
    }

    private static int argb(float alpha, int rgb) {
        return Math.round(alpha * 255) << 24 | rgb;
    }
}
