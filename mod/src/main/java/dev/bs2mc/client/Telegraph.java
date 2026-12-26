package dev.bs2mc.client;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import dev.bs2mc.Bs2Mc;
import dev.bs2mc.combat.TelegraphData;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;

/**
 * The area of an enemy's coming blow, drawn flat on the floor as in the VR mod (telegraph.js): the whole area faint,
 * the part the blow has "filled" so far stronger (it fills from the enemy outwards and is full the moment the blow
 * lands). The rim carries the guard/dodge rules even in monochrome and during the final flash.
 */
final class Telegraph {
    /** One white pixel to draw coloured shapes with (the shapes take their colour from the vertices). */
    private static final Identifier WHITE = Identifier.fromNamespaceAndPath(Bs2Mc.MODID, "white");
    private static boolean whiteMade;

    // Values shared with combat_warning.vsh and combat_warning.fsh.
    enum Edge { SOLID, DASHED, DOTTED, DOUBLE }

    static Edge edge(int rgb) {
        return switch (rgb & 0xFFFFFF) {
            case TelegraphData.PINK -> Edge.DASHED;
            case TelegraphData.PURPLE -> Edge.DOTTED;
            case TelegraphData.CRIMSON -> Edge.DOUBLE;
            default -> Edge.SOLID;
        };
    }

    static boolean flashing(TelegraphData area, long now, float partialTick) {
        return !area.none() && area.end() - now - partialTick <= TelegraphData.FLASH_TICKS;
    }

    /** What the renderer copies from the enemy's synched telegraph for one frame (shape 0 = none). */
    static final class State {
        int shape;
        double x, z, y, aim, radius, half, width;
        int color;
        float progress, release;
        /** The last {@link TelegraphData#FLASH_TICKS} before the blow: the edge flashes white (the cue for a perfect guard). */
        boolean flash;
    }

    private Telegraph() {}

    static void read(TelegraphData t, long gameTime, float partialTicks, State out) {
        out.shape = t.shape();
        out.progress = t.progress(gameTime, partialTicks);
        out.release = t.release(gameTime, partialTicks);
        out.flash = flashing(t, gameTime, partialTicks);
        if (out.shape == 0) return;
        out.x = t.x();
        out.z = t.z();
        out.y = t.y();
        out.aim = t.aim();
        out.radius = t.radius();
        out.half = t.half();
        out.width = t.width();
        out.color = t.color() & 0xFFFFFF;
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
     * One quad per attack part. Keep the floor coordinates relative to the committed origin even
     * as the actor moves. The shader measures the true distance to the arc, sides and moving front
     * instead of interpolating across a polygonal fan. A narrow thrust needs only a thin rectangle.
     */
    static void submit(State t, double ex, double ey, double ez, PoseStack stack, SubmitNodeCollector collector) {
        if (t.shape == 0 || t.radius <= 0) return;
        float ox = (float) (t.x - ex), oz = (float) (t.z - ez), y = (float) (t.y - ey) + 0.06F;
        float r = (float) t.radius;
        float start = switch (t.shape) {
            case 3 -> 0;
            case 1 -> Math.min(0, r * (float) Math.cos(t.half));
            default -> -r;
        };
        float side = switch (t.shape) {
            case 3 -> (float) t.width * 0.5F;
            case 1 -> r * (float) Math.sin(Math.min(Math.PI / 2, t.half));
            default -> r;
        };
        // Full-bright: reuse the two signed short pairs normally carrying overlay and light.
        // UV1 = radius and half-width (1/256 block) or half-angle (1/8192 rad).
        // UV2 = signed shape (negative in the flash window) and progress. Alpha selects the edge.
        int radius = Math.round(r * 256), extent = t.shape == 1 ? Math.round((float) t.half * 8192) : Math.round(side * 256);
        int shape = t.flash ? -t.shape : t.shape;
        int progress = Math.round(t.progress * 32767);
        int color = edge(t.color).ordinal() << 24 | t.color;
        stack.pushPose();
        stack.translate(ox, y, oz);
        stack.mulPose(Axis.YP.rotation(-(float) t.aim));
        collector.submitCustomGeometry(stack, CombatLight.warning, (pose, buffer) -> {
            vertex(buffer, pose, start, side, color, radius, extent, shape, progress);
            vertex(buffer, pose, r, side, color, radius, extent, shape, progress);
            vertex(buffer, pose, r, -side, color, radius, extent, shape, progress);
            vertex(buffer, pose, start, -side, color, radius, extent, shape, progress);
        });
        stack.popPose();
    }

    private static void vertex(VertexConsumer b, PoseStack.Pose pose, float x, float z, int color, int radius,
                               int extent, int shape, int progress) {
        b.addVertex(pose, x, 0, z).setColor(color).setUv(x, z).setUv1(radius, extent).setUv2(shape, progress)
                .setNormal(pose, 0, 1, 0);
    }
}
