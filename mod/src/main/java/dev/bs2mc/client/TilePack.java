package dev.bs2mc.client;

import com.mojang.blaze3d.platform.NativeImage;
import dev.bs2mc.Bs2Mc;
import dev.bs2mc.diagnostics.PerformanceLog;
import dev.bs2mc.data.Bs2Game;
import dev.bs2mc.data.GameFiles;
import dev.bs2mc.data.TilesetData;
import dev.bs2mc.map.DreamMeadow;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Optional;
import java.util.Set;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.TextureFilteringMethod;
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
        ClientVox.prepare(java.util.Map.of());
        PerformanceLog.record("tile_pack_begin", "");
        Path root = write();
        if (root == null) {
            PerformanceLog.record("tile_pack_end", "available=false");
            return;
        }
        Pack pack = Pack.readMetaAndCreate(
                new PackLocationInfo("bs2mc_game_tiles", Component.translatable("pack.bs2mc.tiles"), PackSource.BUILT_IN, Optional.empty()),
                new PathPackResources.PathResourcesSupplier(root), PackType.CLIENT_RESOURCES,
                new PackSelectionConfig(true, Pack.Position.TOP, false));
        if (pack != null) out.accept(pack);
        PerformanceLog.record("tile_pack_end", "available=%s", pack != null);
    }

    /**
     * The pictures of the maps voxelized on this computer (tools/voxelize-map.mjs, beside the MapNNN.vox files): the
     * tiles of all of them in {@code tiles/} (one picture a tile, named by its pixels, so maps share them; an animated
     * one as a strip of frames with its .mcmeta) and each map's own {@code MapNNN_vox2.png} (the events' pictures) and
     * {@code _vox3.png} (a parallax floor): as sheet regions, individual {@code bs2mc:block/vox/t/<hash>} or {@code bs2mc:block/vox/mapNNN_k},
     * which {@link TileModel} draws the blocks of those maps with.
     */
    private static int voxPictures(Path root) throws IOException {
        long start = System.nanoTime();
        Path dir = root.resolve("assets").resolve(Bs2Mc.MODID).resolve("textures").resolve("block").resolve("vox");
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
        long mapMs = (System.nanoTime() - start) / 1_000_000;
        String detail = Bs2ClientConfig.SPEC.isLoaded() ? Bs2ClientConfig.TILE_DETAIL.get() : "auto";
        TileCache cache = new TileCache(maps, dir, want, detail);
        LOGGER.info("BS2: voxel maps {}/{} headers read, {} source pixels, tileDetail={} -> {}",
                readable, found, cache.sourcePixels, detail, cache.half ? "half" : "full");
        LOGGER.info("BS2: tile pack .vox headers={} ms, file scan={} ms, PNG headers={}/{} in {} ms",
                mapMs, cache.scanMs, cache.headersRead, cache.pictures, cache.headersMs);
        // Anisotropic filtering can sample beyond the mirrored border of a cycle.
        var mc = Minecraft.getInstance();
        boolean loops = mc != null && mc.options != null
                && mc.options.textureFiltering().get() != TextureFilteringMethod.ANISOTROPIC;
        TileCache.Result result = cache.update(TilePack::copyHalf, !Boolean.getBoolean("bs2mc.looseTiles"), loops);
        var layout = cache.layout();
        ClientVox.prepare(layout);
        long animated = layout.values().stream().filter(TileCache.Slot::animated).count();
        LOGGER.info("BS2: grouped {} tiles ({} animated) into {} sheets", layout.size(), animated, layout.size() / TileCache.COUNT);
        LOGGER.info("BS2: tile pack wrote {} files with {} workers in {} ms, removed {}, cleanup/index={} ms, total={} ms",
                result.written(), result.workers(), result.writeMs(), result.removed(), result.cleanupMs(), (System.nanoTime() - start) / 1_000_000);
        PerformanceLog.record("tile_cache",
                "maps=%d/%d source_pixels=%d detail=%s vox_ms=%d scan_ms=%d png_headers=%d/%d png_ms=%d written=%d workers=%d write_ms=%d removed=%d cleanup_ms=%d missing=%d total_ms=%d grouped=%d sheets=%d animated_grouped=%d",
                readable, found, cache.sourcePixels, cache.half ? "half" : "full", mapMs, cache.scanMs, cache.headersRead,
                cache.pictures, cache.headersMs, result.written(), result.workers(), result.writeMs(), result.removed(),
                result.cleanupMs(), Math.max(0, want.size() - cache.pictures), (System.nanoTime() - start) / 1_000_000,
                layout.size(), layout.size() / TileCache.COUNT, animated);
        int n = cache.pictures;
        long pixels = result.pixels();
        LOGGER.info("BS2: {} pictures of voxelized maps in the pack ({} Mpx{})", n, pixels / 1_000_000, cache.half ? ", half detail: tileDetail in bs2mc-client.toml" : "");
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
        try (NativeImage img = NativeImage.read(bytes)) {
            int w = img.getWidth(), h = img.getHeight(), pw = (w + 15) / 16 * 16, ph = (h + 15) / 16 * 16;
            if (pw == w && ph == h) { Files.write(png, bytes); return; }
            try (NativeImage out = new NativeImage(pw, ph, true)) {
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
                if (!name.matches("Map\\d{3}\\.json")) continue;
                if (DreamMeadow.isMeadow(Integer.parseInt(name.substring(3, 6)))
                        || Files.exists(json.resolveSibling(name.replace(".json", ".vox")))) continue;
                byte[] head;
                try (var in = Files.newInputStream(json)) { head = in.readNBytes(4096); }
                var m = tileset.matcher(new String(head, StandardCharsets.UTF_8));
                if (m.find()) ids.add(Integer.parseInt(m.group(1)));
            }
        }
        return ids;
    }

    /** The picture at half its size (each 2 x 2 pixels one, their colours weighed by how opaque they are). */
    private static void copyHalf(Path from, Path to) throws IOException {
        try (var img = NativeImage.read(Files.readAllBytes(from))) {
            int w = Math.max(1, img.getWidth() / 2), h = Math.max(1, img.getHeight() / 2);
            try (var out = new NativeImage(w, h, true)) {
                downsample(img, out, 0, 0, w, h);
                out.writeToFile(to);
            }
        }
    }

    static void downsample(NativeImage img, NativeImage out, int dx, int dy, int w, int h) {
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
                out.setPixel(dx + x, dy + y, c);
            }
    }

    static void writeSheet(Path maps, java.util.List<String> tiles, boolean half, int pad, Path to) throws IOException {
        int edge = TileCache.edge(half);
        int stride = edge + 2 * pad;
        int size = TileCache.SIDE * stride;
        try (var sheet = new NativeImage(size, size, false)) {
            for (int i = 0; i < tiles.size(); i++) {
                Path png = maps.resolve(TileCache.sourceName(tiles.get(i)));
                int dx = i % TileCache.SIDE * stride + pad, dy = i / TileCache.SIDE * stride + pad;
                try (var img = NativeImage.read(Files.readAllBytes(png))) {
                    if (img.getWidth() != 32 || img.getHeight() != 32) throw new IOException("Tile changed: " + png);
                    if (half) downsample(img, sheet, dx, dy, edge, edge);
                    else img.copyRect(sheet, 0, 0, dx, dy, edge, edge, false, false);
                }
                // Extend after downsampling, including alpha. Copy entire rows last for the corners.
                for (int k = 1; k <= pad; k++) {
                    sheet.copyRect(dx, dy, -k, 0, 1, edge, false, false);
                    sheet.copyRect(dx + edge - 1, dy, k, 0, 1, edge, false, false);
                }
                for (int k = 1; k <= pad; k++) {
                    sheet.copyRect(dx - pad, dy, 0, -k, stride, 1, false, false);
                    sheet.copyRect(dx - pad, dy + edge - 1, 0, k, stride, 1, false, false);
                }
            }
            sheet.writeToFile(to);
        }
    }

    /** Writes (or brings up to date) the pack; null without the game. */
    static Path write() {
        GameFiles files = Bs2Game.files();
        if (files == null) return null;
        Path root = root();
        try {
            Path dir = root.resolve("assets").resolve(Bs2Mc.MODID).resolve("textures").resolve("block").resolve("sheet");
            Files.createDirectories(dir);
            Path pack = root.resolve("pack.mcmeta");
            String format = "{\"pack\":{\"description\":\"BLACK SOULS II tiles from your copy of the game\","
                    + "\"min_format\":[" + FORMAT + ",0],\"max_format\":[" + FORMAT + ",0]}}";
            if (!Files.exists(pack) || !Files.readString(pack).equals(format)) Files.writeString(pack, format);
            Set<String> keys = new HashSet<>();
            int n = 0;
            Set<Integer> cellMaps = cellTilesets();
            for (TilesetData ts : Bs2Game.tilesets()) {
                if (ts == null) continue;
                // The handmade meadow needs A1/A2 and C directly, even with no exported Map110.vox.
                var sheets = ts.sheets();
                if (!cellMaps.contains(ts.id())) {
                    if (ts.id() != DreamMeadow.TILESET) continue;
                    sheets = java.util.List.of(sheets.get(0), sheets.get(1), sheets.get(DreamMeadow.TREE_SHEET));
                }
                for (String sheet : sheets) {
                    if (sheet.isEmpty()) continue;
                    String key = TilesetData.sheetKey(sheet);
                    if (!keys.add(key)) continue;
                    String path = files.find("Graphics/Tilesets", sheet, ".png");
                    if (path == null) continue;                 // an RTP sheet without the RTP
                    Path png = dir.resolve(key + ".png");
                    byte[] bytes = files.read(path);
                    Path stamp = dir.resolve(key + ".len");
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
                    if (!keys.contains(key)) Files.delete(f);
                }
            }
            n += voxPictures(root);
            LOGGER.info("BS2 tiles pack: {} sheets in {}", n, root);
            return root;
        } catch (IOException | RuntimeException e) {
            LOGGER.error("Could not write the BS2 tiles pack", e);
            PerformanceLog.record("resource_error", "stage=tile_pack type=%s", e.getClass().getSimpleName());
            return null;
        }
    }
}
