package dev.bs2mc.entity;

import dev.bs2mc.data.Bs2Game;
import dev.bs2mc.data.GameFiles;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import javax.imageio.ImageIO;
import net.minecraft.world.phys.Vec3;

/** The sparkle is an animated upright picture. Its six-tick turns must not blink the prompt. */
public final class PickupGlow {
    private PickupGlow() {}

    private static GameFiles source;
    private static Mask[] patterns;

    public static boolean matches(MapEventEntity sprite) {
        return sprite != null && sprite.index() == 6 && sprite.sheet().equals("!Flame")
                && sprite.priority() == 1 && FloorDrawing.mode(sprite) == MapEventEntity.BILLBOARD;
    }

    /** Server thread only. A replacement game directory may supply a different image. */
    public static double hit(MapEventEntity sprite, Vec3 eye, Vec3 look, double reach) {
        if (sprite.opacity() == 0) return -1;
        var files = Bs2Game.files();
        if (files != source) {
            source = files;
            patterns = read(files);
        }
        // Keep the action reachable without a local RTP on a dedicated server.
        Mask mask = patterns == null ? null : patterns[Math.clamp(sprite.pattern(), 0, 2)];
        return mask == null ? Double.NaN : mask.hit(eye, look, sprite.position(), sprite.scale(), reach);
    }

    private static Mask[] read(GameFiles files) {
        String path = files == null ? null : files.find("Graphics/Characters", "!Flame", ".png");
        if (path == null) return null;
        try (var stream = new ByteArrayInputStream(files.read(path))) {
            var image = ImageIO.read(stream);
            return new Mask[] {measure(image, 0), measure(image, 1), measure(image, 2)};
        } catch (IOException ignored) {
            return null;
        }
    }

    // Routes turn through four rows, keeping the column selected by the event page.
    static Mask measure(BufferedImage image, int pattern) {
        if (image == null || image.getWidth() % 12 != 0 || image.getHeight() % 8 != 0) return null;
        int w = image.getWidth() / 12, h = image.getHeight() / 8;
        boolean[] ink = new boolean[w * h];
        boolean any = false;
        int col = 6 + pattern;
        for (int row = 4; row < 8; row++) {
            int foot = -1;
            for (int y = h - 1; y >= 0; y--) for (int x = 0; x < w; x++) {
                if ((image.getRGB(col * w + x, row * h + y) >>> 24) <= 40) continue;
                if (foot < 0) foot = y;
                ink[(foot - y) * w + x] = true;
                any = true;
            }
        }
        return any ? new Mask(w, h, ink) : null;
    }

    record Mask(int width, int height, boolean[] ink) {
        double hit(Vec3 eye, Vec3 look, Vec3 base, float scale, double reach) {
            if (!(scale > 0)) return -1;
            double dx = base.x - eye.x, dz = base.z - eye.z;
            // Directly over the pivot the upright picture is edge-on. Allow looking at its foot.
            if (look.y < -0.95 && dx * dx + dz * dz < 0.09) {
                double floor = (base.y - eye.y) / look.y;
                return floor > 0 && floor <= reach ? floor : -1;
            }
            double horizontal = look.horizontalDistanceSqr();
            if (horizontal < 1e-8) return -1;
            double t = (dx * look.x + dz * look.z) / horizontal;
            if (t <= 0 || t > reach) return -1;
            double unit = SpriteScale.PIXELS / scale;
            double lateral = (dx * look.z - dz * look.x) / Math.sqrt(horizontal);
            int x = (int) Math.floor(width * 0.5 + lateral * unit);
            int y = (int) Math.floor((eye.y + t * look.y - base.y) * unit);
            // Allow two source pixels for the fine rays and slight camera sway.
            for (int v = Math.max(0, y - 2); v <= Math.min(height - 1, y + 2); v++)
                for (int u = Math.max(0, x - 2); u <= Math.min(width - 1, x + 2); u++)
                    if ((v - y) * (v - y) + (u - x) * (u - x) <= 4 && ink[v * width + u]) return t;
            return -1;
        }
    }
}
