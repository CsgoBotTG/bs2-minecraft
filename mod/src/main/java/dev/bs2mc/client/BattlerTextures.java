package dev.bs2mc.client;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.logging.LogUtils;
import dev.bs2mc.Bs2Mc;
import dev.bs2mc.data.Bs2Game;
import dev.bs2mc.diagnostics.PerformanceLog;
import dev.bs2mc.data.GameFiles;
import dev.bs2mc.data.Pictures;
import java.io.IOException;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.renderer.texture.MissingTextureAtlasSprite;
import net.minecraft.resources.Identifier;
import org.slf4j.Logger;

/**
 * Enemy pictures as Minecraft textures, loaded from this player's own copy of the game (Graphics/Battlers)
 * the first time an enemy is drawn. A missing picture shows as Minecraft's magenta-black "missing" texture.
 * Runs on the render thread only.
 */
public final class BattlerTextures {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final Map<String, Identifier> LOADED = new HashMap<>();
    private static final Map<Identifier, int[]> SIZES = new HashMap<>();

    /** Width and height of a loaded picture (pixels); 1 x 1 when unknown. */
    public static int[] size(Identifier id) {
        return SIZES.getOrDefault(id, new int[] {1, 1});
    }

    private BattlerTextures() {}

    /**
     * What a character sheet's characters (8, or 1 for a '$' sheet) look like, read from its pixels at load (the VR
     * mod's sprites.js): {@code bottom} - empty rows under the drawing in every frame (a picture drawn high in its frame
     * stands on its lowest drawn pixel, not in the air); {@code views} - its four rows are one thing seen from four
     * sides (a person turning round), false when a row is left empty (the cat drawn facing down only).
     */
    public record CharInfo(int[] bottom, boolean[] views, int[] frameBottom) {
        /** Empty rows under the drawing of one frame (character c, row 0-3, pattern 0-2). */
        public int frame(int c, int row, int pattern) {
            int k = c * 12 + Math.clamp(row, 0, 3) * 3 + Math.clamp(pattern, 0, 2);
            return k >= 0 && k < frameBottom.length ? frameBottom[k] : 0;
        }
    }

    record Trim(float top, float bottom) {}
    private static final Trim FULL = new Trim(0, 1);
    private static final Map<Identifier, Trim> TRIM = new HashMap<>();

    static Trim trim(Identifier id) { return TRIM.getOrDefault(id, FULL); }

    private static Trim measure(NativeImage img) {
        int h = img.getHeight(), top = h, end = 0;
        for (int y = 0; y < h; y++) for (int x = 0; x < img.getWidth(); x++) {
            if ((img.getPixel(x, y) >>> 24) <= 40) continue;
            top = Math.min(top, y);
            end = y + 1;
            break;
        }
        return end > top ? new Trim((float) top / h, (float) end / h) : FULL;
    }

    private static final Map<Identifier, CharInfo> CHAR_INFO = new HashMap<>();

    public static CharInfo charInfo(Identifier id) {
        return CHAR_INFO.get(id);
    }

    private static CharInfo readChars(NativeImage img, String name) {
        String sign = name.replaceAll("^([!$]*).*$", "$1");
        boolean single = sign.contains("$");
        int cols = single ? 3 : 12, rows = single ? 4 : 8, n = single ? 1 : 8;
        int fw = img.getWidth() / cols, fh = img.getHeight() / rows;
        int[] bottom = new int[n];
        int[] frameBottom = new int[n * 12];
        boolean[] views = new boolean[n];
        for (int c = 0; c < n; c++) {
            int bx = single ? 0 : (c % 4) * 3, by = single ? 0 : (c / 4) * 4;
            int m = fh, drawnRows = 0;
            for (int r = 0; r < 4; r++) {
                boolean rowDrawn = false;
                for (int pt = 0; pt < 3; pt++) {
                    int last = lastDrawn(img, (bx + pt) * fw, (by + r) * fh, fw, fh);
                    if (last >= 0) m = Math.min(m, fh - 1 - last);
                    frameBottom[c * 12 + r * 3 + pt] = last >= 0 ? fh - 1 - last : 0;
                    if (pt == 1 && last >= 0) rowDrawn = true;
                }
                if (rowDrawn) drawnRows++;
            }
            bottom[c] = m >= fh ? 0 : m;
            views[c] = drawnRows == 0 || drawnRows == 4;
        }
        return new CharInfo(bottom, views, frameBottom);
    }

    /** The lowest row of a frame with a pixel drawn (alpha over 40), or -1. */
    private static int lastDrawn(NativeImage img, int x0, int y0, int w, int h) {
        for (int y = h - 1; y >= 0; y--)
            for (int x = 0; x < w; x++) {
                int px = x0 + x, py = y0 + y;
                if (px < img.getWidth() && py < img.getHeight() && ((img.getPixel(px, py) >>> 24) & 0xFF) > 40) return y;
            }
        return -1;
    }

    public static Identifier get(String battler, int hue) {
        if (battler.isEmpty()) return MissingTextureAtlasSprite.getLocation();
        return LOADED.computeIfAbsent(battler + "#" + hue, key -> loadBattler(battler, hue));
    }

    private static Identifier loadBattler(String battler, int hue) {
        if (!ClientDiagnostics.ENABLED) return load("Graphics/Battlers", "battler/", battler, hue);
        long started = System.nanoTime();
        ClientDiagnostics.battlerLoadStarted(battler);
        try {
            return load("Graphics/Battlers", "battler/", battler, hue);
        } finally {
            ClientDiagnostics.battlerLoadFinished(battler, started);
        }
    }

    /** A sheet of faces (Graphics/Faces: 4 x 2 faces of 96 x 96) for the story's messages. */
    public static Identifier face(String name) {
        if (name.isEmpty()) return MissingTextureAtlasSprite.getLocation();
        return LOADED.computeIfAbsent("face:" + name, key -> load("Graphics/Faces", "face/", name, 0));
    }

    /** A character sheet (Graphics/Characters: people, monsters, doors, things) - pixel art, drawn sharp. */
    public static Identifier character(String name) {
        if (name.isEmpty()) return MissingTextureAtlasSprite.getLocation();
        return LOADED.computeIfAbsent("char:" + name, key -> load("Graphics/Characters", "character/", name, 0));
    }

    /** A sheet of an animation (Graphics/Animations: cells of 192 x 192, 5 a row), its hue turned as the animation says. */
    public static Identifier animation(String name, int hue) {
        if (name.isEmpty()) return MissingTextureAtlasSprite.getLocation();
        return LOADED.computeIfAbsent("anim:" + name + "#" + hue, key -> load("Graphics/Animations", "anim/", name, hue));
    }

    /** A picture of Graphics/System (balloons...), pixel art. */
    public static Identifier system(String name) {
        return LOADED.computeIfAbsent("sys:" + name, key -> load("Graphics/System", "character/", name, 0));
    }

    /** A picture of Graphics/Pictures (the story's: scenes, CG) - painted, drawn smooth. */
    public static Identifier picture(String name) {
        if (name.isEmpty()) return MissingTextureAtlasSprite.getLocation();
        return LOADED.computeIfAbsent("pic:" + name, key -> load("Graphics/Pictures", "picture/", name, 0));
    }

    private static Identifier load(String folder, String prefix, String battler, int hue) {
        GameFiles files = Bs2Game.files();
        String path = files == null ? null : files.find(folder, battler, ".png");
        if (path == null) {
            LOGGER.warn("Enemy picture {} not found ({})", battler, files == null ? Bs2Game.problem() : files.dir);
            PerformanceLog.resourceIssue("missing_texture", folder, battler);
            return MissingTextureAtlasSprite.getLocation();
        }
        try {
            NativeImage image = NativeImage.read(files.read(path));
            if (hue % 360 != 0) {
                for (int y = 0; y < image.getHeight(); y++)
                    for (int x = 0; x < image.getWidth(); x++)
                        image.setPixel(x, y, Pictures.rotateHue(image.getPixel(x, y), hue));
            }
            Identifier id = Identifier.fromNamespaceAndPath(Bs2Mc.MODID, prefix + safe(battler) + "_" + hue);
            if (prefix.equals("battler/")) TRIM.put(id, measure(image));
            SIZES.put(id, new int[] {image.getWidth(), image.getHeight()});
            if (prefix.equals("character/")) CHAR_INFO.put(id, readChars(image, battler));
            if (prefix.equals("character/")) Minecraft.getInstance().getTextureManager().register(id, new DynamicTexture(() -> "bs2mc character " + battler, image));
            else Minecraft.getInstance().getTextureManager().register(id, new SmoothTexture("bs2mc battler " + battler, image));
            return id;
        } catch (IOException | RuntimeException e) {
            LOGGER.warn("Could not load enemy picture {}", path, e);
            PerformanceLog.resourceIssue("texture_error", folder, battler);
            return MissingTextureAtlasSprite.getLocation();
        }
    }

    /** Texture ids allow only a-z 0-9 / . _ -: other characters become '_', plus a hash to keep names apart. */
    private static String safe(String name) {
        String s = name.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9._-]", "_");
        return s + "_" + Integer.toHexString(name.hashCode());
    }

    /** Forgets loaded pictures (after the game folder changes). */
    public static void clear() {
        var textures = Minecraft.getInstance().getTextureManager();
        for (Identifier id : LOADED.values())
            if (!id.equals(MissingTextureAtlasSprite.getLocation())) textures.release(id);
        LOADED.clear();
        CHAR_INFO.clear();
        TRIM.clear();
        SIZES.clear();
    }

    /** The battle pictures are painted, not pixel art: smooth (linear) filtering instead of Minecraft's nearest. */
    private static final class SmoothTexture extends DynamicTexture {
        SmoothTexture(String label, NativeImage image) {
            super(() -> label, image);
            this.sampler = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR);
        }
    }
}
