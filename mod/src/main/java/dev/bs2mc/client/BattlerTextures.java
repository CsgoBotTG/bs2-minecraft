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
            return k >= 0 && k < frameBottom.length ? Math.max(0, frameBottom[k]) : 0;
        }

        boolean canWalk(int c) {
            for (int i = c * 12; i < (c + 1) * 12; i++) if (frameBottom[i] < 0) return false;
            return true;
        }
    }

    /** UV bounds and any artwork above the actor's normal standing height. */
    record Trim(float top, float bottom, float rise) {}
    private static final Trim FULL = new Trim(0, 1, 1);
    record Views(Identifier rear, Identifier profile) {}
    private static final Map<Identifier, Views> VIEWS = new HashMap<>();

    static Views views(Identifier front) { return VIEWS.get(front); }

    private static final Map<Identifier, Float> PIVOTS = new HashMap<>();
    private static final Map<Identifier, Trim> TRIM = new HashMap<>();

    static Trim trim(Identifier id) { return TRIM.getOrDefault(id, FULL); }

    static float pivot(Identifier id) { return PIVOTS.getOrDefault(id, 0.5F); }

    // The spear extends far beyond the rat's feet. Use opaque boot pixels at the base of
    // these upright paintings so turning around does not move the body across its hitbox.
    static float pivot(String name, int w, int[] rgba) {
        int h = rgba.length / w;
        // The giant's raised heel ends just above the bottom ten rows.
        boolean giant = name.equals("8") && w == 192 && h == 256;
        if (!giant && !(w == 125 && h == 200 && (name.equals("10") || name.equals("11")))
                && !(w == 187 && h == 195 && name.equals("15"))) return 0.5F;
        int left = w, right = -1;
        for (int y = h - (giant ? 20 : 10); y < h; y++) for (int x = 0; x < w; x++) {
            if ((rgba[x + y * w] >>> 24) < 160) continue;
            left = Math.min(left, x);
            right = Math.max(right, x);
        }
        return right < left ? 0.5F : (left + right + 1) / (2F * w);
    }

    @FunctionalInterface
    interface RimWriter { void set(int x, int y, int rgb); }

    // Detached floor shadows on the original flat battle screen would stand upright in the world.
    private record Shadow(int width, int height, int row, int alphaHash, boolean airborne) {}

    // These shadows touch the feet. Only the black translucent matte below the listed row
    // can go. The coloured edges of shoes, claws and weapons share the same rows.
    private static Shadow contactShadow(String name) {
        return switch (name) {
            case "4" -> new Shadow(162, 190, 157, 0xCDDB6685, false);
            case "7" -> new Shadow(180, 227, 200, 0xE5702545, false);
            case "8" -> new Shadow(192, 256, 231, 0x7ABEF697, false);
            case "45" -> new Shadow(75, 316, 287, 0x040B3AAD, false);
            case "66" -> new Shadow(234, 260, 240, 0xC534360C, false);
            case "80-1" -> new Shadow(200, 210, 185, 0x97C7FD95, false);
            case "85-1" -> new Shadow(253, 250, 222, 0xE9EE57A3, false);
            case "94" -> new Shadow(228, 280, 260, 0x1370C5EC, false);
            case "96" -> new Shadow(219, 280, 261, 0x971C30A0, false);
            case "97" -> new Shadow(197, 250, 223, 0x8A493591, true);
            case "164" -> new Shadow(273, 268, 228, 0xBCE7B3FD, false);
            case "グリフォン２" -> new Shadow(296, 288, 252, 0x9D0E004B, false);
            case "ハート配下ボス" -> new Shadow(197, 240, 214, 0x4FD3BD23, false);
            case "ハート配下ボス２" -> new Shadow(170, 280, 237, 0xC0B7B5D1, false);
            case "ハート配下ボス３" -> new Shadow(365, 280, 253, 0x9A65DA61, false);
            case "混沌３" -> new Shadow(417, 288, 241, 0x8096FF7B, false);
            case "混沌４" -> new Shadow(417, 288, 241, 0xE7DC8955, false);
            case "混沌９" -> new Shadow(306, 295, 258, 0xBC88AD14, false);
            case "boss18" -> new Shadow(195, 280, 257, 0x1487EACB, true);
            case "boss18 (2)" -> new Shadow(195, 280, 257, 0x158CBFB1, true);
            case "boss (1)" -> new Shadow(211, 230, 205, 0x54C47AE0, false);
            case "boss (2)" -> new Shadow(211, 230, 205, 0xE340A0FD, false);
            default -> null;
        };
    }

    /** For flying enemies keep the old distance to the floor. */
    private static int clearShadow(String name, int width, int[] pixels, RimWriter output) {
        Shadow shadow = switch (name) {
            case "9" -> new Shadow(168, 190, 164, 0x4C23256E, false);
            case "93" -> new Shadow(191, 260, 241, 0x75BF7532, false);
            case "97-1" -> new Shadow(79, 150, 133, 0x8B92B15A, false);
            case "101" -> new Shadow(111, 191, 176, 0x8C356167, false);
            case "148" -> new Shadow(150, 150, 135, 0xE29D525E, false);
            case "12" -> new Shadow(206, 241, 221, 0x42798A8A, true);
            case "52" -> new Shadow(172, 213, 187, 0x98C9D896, true);
            case "117" -> new Shadow(152, 240, 210, 0xF8C69C4F, true);
            case "123-4" -> new Shadow(161, 217, 197, 0xFEFFE7FB, true);
            case "170" -> new Shadow(201, 238, 212, 0x2A6E20FE, true);
            case "BOSS13" -> new Shadow(169, 233, 206, 0x62758AE2, true);
            case "ブラックウェル" -> new Shadow(196, 280, 243, 0xA9A4235F, true);
            case "シビメット ", "シビメット２ " -> new Shadow(349, 288, 274, 0xBFFEF147, true);
            default -> null;
        };
        boolean contact = shadow == null;
        if (contact) shadow = contactShadow(name);
        if (shadow == null || width != shadow.width || pixels.length != width * shadow.height) return 0;
        // Include the preceding row. A different silhouette in a replacement PNG stays intact.
        int start = shadow.row * width, hash = 1;
        for (int i = start - width; i < pixels.length; i++) hash = 31 * hash + (pixels[i] >>> 24);
        if (hash != shadow.alphaHash) return 0;
        int end = 0;
        for (int i = start; i < pixels.length; i++) {
            int alpha = pixels[i] >>> 24;
            if (alpha == 0 || contact && (alpha >= 194 || (pixels[i] & 0xFFFFFF) != 0)) continue;
            if (alpha >= 26) end = i / width + 1;
            pixels[i] = 0;
            output.set(i % width, i / width, 0);
        }
        return shadow.airborne ? end : 0;
    }

    /** Only the battle paintings use linear sampling. Leave the pixel-art sheets untouched. */
    static Trim prepare(String name, int width, int[] pixels, RimWriter rim) {
        int flightEnd = clearShadow(name, width, pixels, rim);
        int height = pixels.length / width, top = height, end = 0;
        for (int y = 0; y < height; y++) for (int x = 0; x < width; x++) {
            int pixel = pixels[y * width + x];
            int alpha = pixel >>> 24;
            if (alpha >= 26) { // entityTranslucent discards samples below 0.1
                top = Math.min(top, y);
                end = y + 1;
            } else if (alpha == 0) {
                int rgb = edgeColour(pixels, width, height, x, y);
                if (rgb >= 0 && rgb != pixel) rim.set(x, y, rgb);
            }
        }
        if (end <= top) return FULL;
        // Include the full linear filter footprint at both ends of the visible rows.
        top = Math.max(0, top - 1);
        end = Math.min(height, Math.max(end, flightEnd) + 1);
        // Paintings 10 and 11 share hat and foot rows (24..198). Only the umbrella rises above.
        float rise = name.equals("11") && width == 125 && height == 200 && top == 1 && end == 200
                ? (end - top) / 177F : 1F;
        return new Trim((float) top / height, (float) end / height, rise);
    }

    // Bilinear interpolation otherwise pulls black or white from invisible PNG texels into the edge.
    // Fill only their RGB. Weight by alpha so faint shadows do not dominate opaque neighbours.
    private static int edgeColour(int[] pixels, int width, int height, int x, int y) {
        int weight = 0, hi = 0, mid = 0, lo = 0;
        for (int row = Math.max(0, y - 1); row <= Math.min(height - 1, y + 1); row++) {
            for (int col = Math.max(0, x - 1); col <= Math.min(width - 1, x + 1); col++) {
                int pixel = pixels[row * width + col], a = pixel >>> 24;
                weight += a;
                hi += a * ((pixel >>> 16) & 255);
                mid += a * ((pixel >>> 8) & 255);
                lo += a * (pixel & 255);
            }
        }
        return weight == 0 ? -1 : (hi / weight << 16) | (mid / weight << 8) | (lo / weight);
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
                    frameBottom[c * 12 + r * 3 + pt] = last >= 0 ? fh - 1 - last : -1;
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

    /** A frustum check must not load off-screen images. */
    static int[] characterSizeIfLoaded(String name) {
        return SIZES.get(LOADED.get("char:" + name));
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
            if (prefix.equals("battler/")) {
                var pixels = image.getPixelsABGR();
                PIVOTS.put(id, pivot(battler, image.getWidth(), pixels));
                TRIM.put(id, prepare(battler, image.getWidth(), pixels, image::setPixelABGR));
                if (PatrolBack.supported(battler, image.getWidth(), image.getHeight(), hue)
                        && PatrolBack.matches(battler, image::getPixel)) {
                    var reverse = new NativeImage(image.getWidth(), image.getHeight(), false);
                    for (int y = 0; y < image.getHeight(); y++) for (int x = 0; x < image.getWidth(); x++)
                        reverse.setPixel(x, y, PatrolBack.shade(battler, x, y, image.getPixel(x, y)));
                    var back = id.withSuffix("_back");
                    Minecraft.getInstance().getTextureManager().register(back, new SmoothTexture("bs2mc back " + battler, reverse));
                    var profile = profile(battler, id, image.getWidth(), pixels);
                    VIEWS.put(id, new Views(back, profile));
                }
            }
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

    private static Identifier profile(String name, Identifier front, int width, int[] pixels) {
        int[] side = PatrolProfile.paint(name, width, pixels);
        if (side == null) return null;
        prepare(name, width, side, (x, y, rgb) -> side[y * width + x] = rgb);
        var image = new NativeImage(width, side.length / width, false);
        for (int i = 0; i < side.length; i++) image.setPixelABGR(i % width, i / width, side[i]);
        var id = front.withSuffix("_profile");
        Minecraft.getInstance().getTextureManager().register(id, new SmoothTexture("bs2mc profile " + name, image));
        return id;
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
        HeldIcon.clear();
        TRIM.clear();
        PIVOTS.clear();
        for (Views views : VIEWS.values()) {
            textures.release(views.rear());
            if (views.profile() != null) textures.release(views.profile());
        }
        VIEWS.clear();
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
