package dev.bs2mc.entity;

import dev.bs2mc.data.Bs2Game;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.concurrent.ConcurrentHashMap;
import javax.imageio.ImageIO;

/** VX Ace map art uses 32 pixels per two-block tile. Cache dimensions only, never retain the sheets. */
public final class SpriteScale {
    private SpriteScale() {}
    public static final float PIXELS = 16F;
    private static final ConcurrentHashMap<String, float[]> HEIGHTS = new ConcurrentHashMap<>();

    private static final ConcurrentHashMap<Integer, Float> ASPECTS = new ConcurrentHashMap<>();

    public static void clear() {
        HEIGHTS.clear();
        ASPECTS.clear();
    }

    /** The same torso before and after contact. The two-block corridor still needs clearance. */
    static float bodyWidth(float pictureWidth) {
        return Math.clamp(pictureWidth * 0.56F, 0.6F, 1.8F);
    }

    static float patrolWidth(int id, float height) {
        float aspect = ASPECTS.computeIfAbsent(id, key -> {
            var data = Bs2Game.enemy(key);
            if (data == null) return 0F;
            var size = Bs2Enemy.billboardSize(data.battlerName());
            return size[0] / size[1];
        });
        return aspect > 0 ? bodyWidth(height * aspect) : 1.8F;
    }

    public static float height(String sheet, int index) {
        if (sheet.isEmpty() || sheet.startsWith("!")) return 0;
        float[] heights = HEIGHTS.computeIfAbsent(sheet, SpriteScale::read);
        return index >= 0 && index < heights.length ? heights[index] : 0;
    }

    /** A two-block hero needs headroom. The short VX doors include the Library and secret bookcases. */
    public static boolean shortDoor(String sheet) {
        return sheet.equalsIgnoreCase("!door") || sheet.equalsIgnoreCase("!Door1");
    }

    public static final float DOOR_HEIGHT = 3F;

    /** These upright figures keep their stature on the street. Other poses may unfold in battle. */
    public static float fieldScale(String sheet, int index) {
        int enemy = switch (sheet) {
            case "$人攫い" -> 77;
            case "$巨人" -> 12;
            case "紳士" -> index == 4 ? 13 : 0;
            case "首無し" -> index == 0 ? 3 : 0;
            default -> 0;
        };
        if (enemy == 0) return 1F;
        float natural = height(sheet, index);
        return natural > 0 ? battleHeight(enemy, natural) / natural : 1F;
    }

    /** Combat poses in blocks. A crouched map drawing, a prop or a shared disguise is a poor ruler. */
    public static float battleHeight(int enemy, float field) {
        return switch (enemy) {
            case 1 -> 27F / PIXELS;    // crawling hollow stands up, still a head shorter than the hero
            case 8 -> 2F;                 // soldier rises from the ground
            case 9 -> 2.35F;              // Dullahan
            case 3 -> 2.75F;              // armoured knight
            case 4, 10 -> 2.5F;           // executioner and Frederick share Monster1 with Todd
            case 5 -> 2.65F;              // werewolf
            case 13, 14, 130 -> 2.1F;     // gentlemen and barber
            case 12 -> 3.75F;             // giant
            case 15 -> 1.3F;              // same crow in both wing poses
            case 17, 20 -> 31F / PIXELS;  // T24 starts with one rat and two hidden allies, same 獣人_r[6] stature
            case 77 -> 5F;                // towering kidnapper, leave the statue visible
            default -> field;
        };
    }

    private static float[] read(String sheet) {
        var files = Bs2Game.files();
        String path = files == null ? null : files.find("Graphics/Characters", sheet, ".png");
        if (path != null) {
            try (var stream = new ByteArrayInputStream(files.read(path))) {
                var image = ImageIO.read(stream);
                if (image != null) return measure(image, sheet.startsWith("$"));
            } catch (IOException ignored) { /* missing art uses the entity's default dimensions */ }
        }
        return new float[0];
    }

    static float[] measure(BufferedImage image, boolean single) {
        int w = image.getWidth() / (single ? 3 : 12), h = image.getHeight() / (single ? 4 : 8);
        float[] heights = new float[single ? 1 : 8];
        for (int i = 0; i < heights.length; i++) {
            // Skip the largest sample to ignore an outlier (e.g. the crawling hollow).
            int[] frames = new int[12];
            int count = 0;
            for (int frame = 0; frame < 12; frame++) {
                int x0 = (i % 4 * 3 + frame % 3) * w, y0 = (i / 4 * 4 + frame / 3) * h;
                int top = h, end = 0;
                for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) {
                    if ((image.getRGB(x0 + x, y0 + y) >>> 24) <= 40) continue;
                    top = Math.min(top, y);
                    end = y + 1;
                    break;
                }
                if (end > top) frames[count++] = end - top;
            }
            java.util.Arrays.sort(frames, 0, count);
            heights[i] = frames[Math.max(0, count - 2)] / PIXELS;
        }
        return heights;
    }
}
