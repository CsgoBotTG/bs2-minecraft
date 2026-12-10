package dev.bs2mc.client;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.logging.LogUtils;
import dev.bs2mc.Bs2Mc;
import dev.bs2mc.data.Bs2Game;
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

    public static Identifier get(String battler, int hue) {
        if (battler.isEmpty()) return MissingTextureAtlasSprite.getLocation();
        return LOADED.computeIfAbsent(battler + "#" + hue, key -> load("Graphics/Battlers", "battler/", battler, hue));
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
            SIZES.put(id, new int[] {image.getWidth(), image.getHeight()});
            if (prefix.equals("character/")) Minecraft.getInstance().getTextureManager().register(id, new DynamicTexture(() -> "bs2mc character " + battler, image));
            else Minecraft.getInstance().getTextureManager().register(id, new SmoothTexture("bs2mc battler " + battler, image));
            return id;
        } catch (IOException | RuntimeException e) {
            LOGGER.warn("Could not load enemy picture {}", path, e);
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
    }

    /** The battle pictures are painted, not pixel art: smooth (linear) filtering instead of Minecraft's nearest. */
    private static final class SmoothTexture extends DynamicTexture {
        SmoothTexture(String label, NativeImage image) {
            super(() -> label, image);
            this.sampler = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR);
        }
    }
}
