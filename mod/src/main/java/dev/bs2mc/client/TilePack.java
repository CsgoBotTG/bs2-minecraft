package dev.bs2mc.client;

import dev.bs2mc.Bs2Mc;
import dev.bs2mc.data.Bs2Game;
import dev.bs2mc.data.GameFiles;
import dev.bs2mc.data.TilesetData;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Optional;
import java.util.Set;
import java.util.function.Consumer;
import net.minecraft.network.chat.Component;
import net.minecraft.server.packs.PackLocationInfo;
import net.minecraft.server.packs.PackSelectionConfig;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.PathPackResources;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.PackSource;
import net.neoforged.fml.loading.FMLPaths;
import org.slf4j.Logger;

/**
 * A resource pack the mod writes on the player's computer from their copy of the game: every tileset sheet of
 * Graphics/Tilesets (and the RTP's) as a block texture {@code bs2mc:block/sheet/<key>}, so Minecraft stitches them
 * into its block atlas and the tile model can cut its pieces out of them. Nothing of the game is in the mod's jar.
 */
public final class TilePack {
    private static final Logger LOGGER = com.mojang.logging.LogUtils.getLogger();
    /** Resource pack format of Minecraft 26.1.2. */
    private static final int FORMAT = 84;

    private TilePack() {}

    public static Path root() {
        return FMLPaths.GAMEDIR.get().resolve("bs2mc").resolve("generated").resolve("tiles-pack");
    }

    /** The pack finder: called each time Minecraft looks for packs (start-up, F3+T). */
    public static void load(Consumer<Pack> out) {
        ClientVox.clear();                              // (F3+T: maps voxelized again are read again)
        Path root = write();
        if (root == null) return;
        Pack pack = Pack.readMetaAndCreate(
                new PackLocationInfo("bs2mc_game_tiles", Component.literal("BLACK SOULS II tiles"), PackSource.BUILT_IN, Optional.empty()),
                new PathPackResources.PathResourcesSupplier(root), PackType.CLIENT_RESOURCES,
                new PackSelectionConfig(true, Pack.Position.TOP, false));
        if (pack != null) out.accept(pack);
    }

    /**
     * The pictures of the maps voxelized on this computer (tools/voxelize-map.mjs, beside the MapNNN.vox files): the
     * tiles of all of them in {@code tiles/} (one picture a tile, named by its pixels, so maps share them; an animated
     * one as a strip of frames with its .mcmeta) and each map's own {@code MapNNN_vox2.png} (the events' pictures) and
     * {@code _vox3.png} (a parallax floor): as {@code bs2mc:block/vox/t/<hash>} and {@code bs2mc:block/vox/mapNNN_k},
     * which {@link TileModel} draws the blocks of those maps with.
     */
    private static int voxPictures(Path root) throws IOException {
        Path dir = root.resolve("assets").resolve(Bs2Mc.MODID).resolve("textures").resolve("block").resolve("vox");
        Files.createDirectories(dir.resolve("t"));
        Path maps = dev.bs2mc.map.MapBuilder.mapsDir();
        // All installed .vox files contribute, including maps left over from earlier exports.
        int found = 0, readable = 0;
        java.util.Set<String> want = new java.util.HashSet<>();
        if (Files.isDirectory(maps)) try (var list = Files.list(maps)) {
            for (Path vox : (Iterable<Path>) list::iterator) {
                if (!vox.getFileName().toString().matches("Map\\d{3}\\.vox")) continue;
                found++;
                try {
                    java.util.Collections.addAll(want, dev.bs2mc.map.VoxMap.spriteNames(vox));
                    readable++;
                } catch (IOException e) {
                    LOGGER.warn("BS2: could not read {}: {}", vox.getFileName(), e.getMessage());
                }
            }
        }
        // Auto uses source pixels, before atlas padding and packing. The final atlas can be much larger.
        long source = 0;
        for (String name : want) {
            Path from = source(maps, name);
            if (Files.exists(from)) source += pictureSize(from);
        }
        String detail = Bs2ClientConfig.SPEC.isLoaded() ? Bs2ClientConfig.TILE_DETAIL.get() : "auto";
        boolean half = detail.equalsIgnoreCase("half") || (!detail.equalsIgnoreCase("full") && source > 40_000_000L);
        LOGGER.info("BS2: voxel maps {}/{} headers read, {} source pixels, tileDetail={} -> {}",
                readable, found, source, detail, half ? "half" : "full");
        Path mark = dir.resolve("detail.txt");
        String was = Files.exists(mark) ? Files.readString(mark).trim() : "full";
        if (!was.equals(half ? "half" : "full")) {                // (another detail: every picture again)
            try (var old = Files.walk(dir)) {
                for (Path f : (Iterable<Path>) old::iterator) if (Files.isRegularFile(f)) Files.delete(f);
            }
        }
        Files.writeString(mark, half ? "half" : "full");
        long pixels = 0;
        int n = 0;
        for (String name : want) {
            Path from = source(maps, name);
            if (!Files.exists(from)) continue;
            Path to = dir.resolve(name + ".png");
            if (half) copyHalf(from, to);
            else copyIfNewer(from, to);
            Path meta = from.resolveSibling(from.getFileName() + ".mcmeta");
            if (Files.exists(meta)) copyIfNewer(meta, to.resolveSibling(to.getFileName() + ".mcmeta"));
            pixels += Files.size(from) > 0 ? pictureSize(to) : 0;
            n++;
        }
        // and nothing else (a map voxelized again, or taken away: its pictures leave the atlas)
        try (var old = Files.walk(dir)) {
            for (Path f : (Iterable<Path>) old::iterator) {
                if (!Files.isRegularFile(f)) continue;
                String rel = dir.relativize(f).toString().replace('\\', '/').replaceAll("\\.png(\\.mcmeta)?$", "");
                if (!want.contains(rel) && !rel.equals("detail.txt")) Files.delete(f);
            }
        }
        LOGGER.info("BS2: {} pictures of voxelized maps in the pack ({} Mpx{})", n, pixels / 1_000_000, half ? ", half detail: tileDetail in bs2mc-client.toml" : "");
        if (n < want.size())
            LOGGER.warn("BS2: {} missing map pictures. Check the maps directory and export those maps again.", want.size() - n);
        if (pixels > 64_000_000L)
            LOGGER.warn("BS2: the maps' pictures are {} Mpx: the block atlas may not fit the graphics card - voxelize only the maps you play", pixels / 1_000_000);
        return n;
    }

    /**
     * A sheet as a PNG whose sides are whole 16 pixels (transparent past the picture): one sheet 272 x 351 took the
     * block atlas's mipmaps away (Minecraft keeps them only as far as every sprite's size halves evenly), and far
     * tiles shimmered. The tiles' pixels stay where they were (TileModel reads the sprite's size).
     */
    private static void writePadded(byte[] bytes, Path png) throws IOException {
        try (com.mojang.blaze3d.platform.NativeImage img = com.mojang.blaze3d.platform.NativeImage.read(bytes)) {
            int w = img.getWidth(), h = img.getHeight(), pw = (w + 15) / 16 * 16, ph = (h + 15) / 16 * 16;
            if (pw == w && ph == h) { Files.write(png, bytes); return; }
            try (com.mojang.blaze3d.platform.NativeImage out = new com.mojang.blaze3d.platform.NativeImage(pw, ph, true)) {
                for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) out.setPixel(x, y, img.getPixel(x, y));
                out.writeToFile(png);
            }
        }
    }

    /**
     * The tilesets of the maps that are built by cells (exported, MapNNN.json, but not voxelized): only their sheets go
     * in the block atlas - a voxelized map draws with its own pictures, and all 234 sheets made it 16384 x 8192.
     */
    private static Set<Integer> cellTilesets() throws IOException {
        Set<Integer> ids = new HashSet<>();
        Path maps = dev.bs2mc.map.MapBuilder.mapsDir();
        if (!Files.isDirectory(maps)) return ids;
        java.util.regex.Pattern tileset = java.util.regex.Pattern.compile("\"tileset\":\\{\"id\":(\\d+)");
        try (var list = Files.list(maps)) {
            for (Path json : (Iterable<Path>) list::iterator) {
                String name = json.getFileName().toString();
                if (!name.matches("Map\\d{3}\\.json") || Files.exists(json.resolveSibling(name.replace(".json", ".vox")))) continue;
                byte[] head;
                try (var in = Files.newInputStream(json)) { head = in.readNBytes(4096); }
                var m = tileset.matcher(new String(head, StandardCharsets.UTF_8));
                if (m.find()) ids.add(Integer.parseInt(m.group(1)));
            }
        }
        return ids;
    }

    /** Width x height of a PNG (its header). */
    private static long pictureSize(Path png) throws IOException {
        try (var in = new java.io.DataInputStream(Files.newInputStream(png))) {
            in.skipNBytes(16);
            return (long) in.readInt() * in.readInt();
        }
    }

    private static Path source(Path maps, String name) {
        return name.startsWith("t/") ? dev.bs2mc.map.VoxMap.tilesOf(maps).resolve(name.substring(2) + ".png")
                : dev.bs2mc.map.VoxMap.pictureOf(maps, Integer.parseInt(name.substring(3, 6)), name.charAt(7) - '0');
    }

    /** The picture at half its size (each 2 x 2 pixels one, their colours weighed by how opaque they are), when newer. */
    private static void copyHalf(Path from, Path to) throws IOException {
        if (Files.exists(to) && Files.getLastModifiedTime(to).compareTo(Files.getLastModifiedTime(from)) >= 0) return;
        Files.createDirectories(to.getParent());
        try (var img = com.mojang.blaze3d.platform.NativeImage.read(Files.readAllBytes(from))) {
            int w = Math.max(1, img.getWidth() / 2), h = Math.max(1, img.getHeight() / 2);
            try (var out = new com.mojang.blaze3d.platform.NativeImage(w, h, true)) {
                for (int y = 0; y < h; y++)
                    for (int x = 0; x < w; x++) {
                        long a = 0, r = 0, g = 0, b = 0;
                        for (int k = 0; k < 4; k++) {
                            int c = img.getPixel(Math.min(img.getWidth() - 1, x * 2 + (k & 1)), Math.min(img.getHeight() - 1, y * 2 + (k >> 1)));
                            int ca = c >>> 24;
                            a += ca;
                            r += (long) ((c >> 16) & 0xFF) * ca;
                            g += (long) ((c >> 8) & 0xFF) * ca;
                            b += (long) (c & 0xFF) * ca;
                        }
                        int pa = (int) (a / 4);
                        int c = a == 0 ? 0 : pa << 24 | (int) (r / a) << 16 | (int) (g / a) << 8 | (int) (b / a);
                        out.setPixel(x, y, c);
                    }
                out.writeToFile(to);
            }
        }
    }

    private static void copyIfNewer(Path from, Path to) throws IOException {
        if (!Files.exists(to) || Files.size(to) != Files.size(from) || Files.getLastModifiedTime(to).compareTo(Files.getLastModifiedTime(from)) < 0)
            Files.copy(from, to, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
    }

    /** Writes (or brings up to date) the pack; null without the game. */
    static Path write() {
        GameFiles files = Bs2Game.files();
        if (files == null) return null;
        Path root = root();
        try {
            Path dir = root.resolve("assets").resolve(Bs2Mc.MODID).resolve("textures").resolve("block").resolve("sheet");
            Files.createDirectories(dir);
            Files.writeString(root.resolve("pack.mcmeta"), "{\"pack\":{\"description\":\"BLACK SOULS II tiles from your copy of the game\","
                    + "\"min_format\":[" + FORMAT + ",0],\"max_format\":[" + FORMAT + ",0]}}", StandardCharsets.UTF_8);
            Set<String> done = new HashSet<>();
            int n = 0;
            Set<Integer> cellMaps = cellTilesets();
            for (TilesetData ts : Bs2Game.tilesets()) {
                if (ts == null || !cellMaps.contains(ts.id())) continue;
                for (String sheet : ts.sheets()) {
                    if (sheet.isEmpty() || !done.add(sheet)) continue;
                    String path = files.find("Graphics/Tilesets", sheet, ".png");
                    if (path == null) continue;                 // an RTP sheet without the RTP
                    Path png = dir.resolve(TilesetData.sheetKey(sheet) + ".png");
                    byte[] bytes = files.read(path);
                    Path stamp = dir.resolve(TilesetData.sheetKey(sheet) + ".len");
                    String len = String.valueOf(bytes.length);
                    if (!Files.exists(png) || !Files.exists(stamp) || !Files.readString(stamp).equals(len)) {
                        writePadded(bytes, png);
                        Files.writeString(stamp, len);
                    }
                    n++;
                }
            }
            try (var old = Files.list(dir)) {             // (sheets no map built by cells draws with: out of the atlas)
                for (Path f : (Iterable<Path>) old::iterator) {
                    String key = f.getFileName().toString().replaceAll("\\.(png|len)$", "");
                    if (Bs2Game.tilesets().stream().noneMatch(ts -> ts != null && cellMaps.contains(ts.id())
                            && ts.sheets().stream().anyMatch(sh -> !sh.isEmpty() && TilesetData.sheetKey(sh).equals(key)))) Files.delete(f);
                }
            }
            n += voxPictures(root);
            LOGGER.info("BS2 tiles pack: {} sheets in {}", n, root);
            return root;
        } catch (IOException | RuntimeException e) {
            LOGGER.error("Could not write the BS2 tiles pack", e);
            return null;
        }
    }
}
