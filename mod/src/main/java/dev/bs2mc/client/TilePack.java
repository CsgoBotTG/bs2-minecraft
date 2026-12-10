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
     * The texture atlases of the maps voxelized on this computer (tools/voxelize-map.mjs writes MapNNN_vox0.png, the
     * VR mod's tiles, _vox1.png the first frame of its animated ones, _vox2.png the events' pictures, _vox3.png a parallax
     * floor, beside MapNNN.vox): as
     * {@code bs2mc:block/vox/mapNNN_k}, which {@link TileModel} draws the blocks of those maps with.
     */
    private static int voxAtlases(Path root) throws IOException {
        Path dir = root.resolve("assets").resolve(Bs2Mc.MODID).resolve("textures").resolve("block").resolve("vox");
        Files.createDirectories(dir);
        Path maps = dev.bs2mc.map.MapBuilder.mapsDir();
        if (!Files.isDirectory(maps)) return 0;
        int n = 0;
        try (var list = Files.list(maps)) {
            for (Path vox : (Iterable<Path>) list::iterator) {
                String name = vox.getFileName().toString();
                if (!name.matches("Map\\d{3}\\.vox")) continue;
                int id = Integer.parseInt(name.substring(3, 6));
                for (int k = 0; k < 4; k++) {          // tiles, animated tiles' frame 0, events' pictures, parallax floor
                    Path png = dev.bs2mc.map.VoxMap.atlasOf(maps, id, k);
                    if (!Files.exists(png)) continue;
                    Path to = dir.resolve(voxSpriteName(id, k) + ".png");
                    if (!Files.exists(to) || Files.size(to) != Files.size(png) || Files.getLastModifiedTime(to).compareTo(Files.getLastModifiedTime(png)) < 0)
                        Files.copy(png, to, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                    n++;
                }
            }
        }
        return n;
    }

    static String voxSpriteName(int mapId, int atlas) {
        return String.format("map%03d_%d", mapId, atlas);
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
            for (TilesetData ts : Bs2Game.tilesets()) {
                if (ts == null) continue;
                for (String sheet : ts.sheets()) {
                    if (sheet.isEmpty() || !done.add(sheet)) continue;
                    String path = files.find("Graphics/Tilesets", sheet, ".png");
                    if (path == null) continue;                 // an RTP sheet without the RTP
                    Path png = dir.resolve(TilesetData.sheetKey(sheet) + ".png");
                    byte[] bytes = files.read(path);
                    if (!Files.exists(png) || Files.size(png) != bytes.length) Files.write(png, bytes);
                    n++;
                }
            }
            n += voxAtlases(root);
            LOGGER.info("BS2 tiles pack: {} sheets in {}", n, root);
            return root;
        } catch (IOException | RuntimeException e) {
            LOGGER.error("Could not write the BS2 tiles pack", e);
            return null;
        }
    }
}
