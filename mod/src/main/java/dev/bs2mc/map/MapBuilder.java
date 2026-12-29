package dev.bs2mc.map;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.bs2mc.Bs2Config;
import dev.bs2mc.Bs2Mc;
import dev.bs2mc.net.MapLayoutPayload;
import dev.bs2mc.story.StoryData;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Builds a map of the game in the world from the extractor's JSON (tools/export-map.mjs: per cell its floor height,
 * solid columns with base and top, pits, and its three tiles): 1 tile = 2×2 blocks, heights in tiles × 2. Every block
 * is {@code bs2mc:tile}; the client paints it with its cell's tiles.
 */
public final class MapBuilder {
    /** Under the lowest floor this many more blocks of ground. */
    public static final int GROUND = 2;
    /** Above every column this many blocks are cleared (grass, the last build). */
    public static final int CLEAR = 4;
    /**
     * Over a cell the game does not let the player into (walls, furniture, a tree's trunk, rocks, region 50) this many
     * blocks are shut by an invisible wall, so that one cannot step or jump onto them: RPG Maker's passability, which
     * the 3D shapes alone do not keep (a low table, a rock drawn flat on the floor).
     */
    public static final int SHUT = 5;
    /**
     * How maps are built now; a map from .vox built by an older mod (kept in {@link MapLayout#tilesetId}, unused for those)
     * is built again when the party next comes (2: invisible walls over cells one may not enter; 3: over things that
     * stand in the way, bonfires lit or not).
     */
    public static final int BUILD = 3;

    // Rebuild only the affected maps. Dungeon revision 4 removes the old gate walls.
    private static int revision(int mapId) {
        return switch (mapId) {
            case 5, 6 -> 10;
            case 2 -> 9;
            case 12 -> 8;
            case 20, 51, 66, 67, 108, 157 -> 7;
            case 1, 9, 19, 21, 22, 23, 31, 33, 37, 41, 44, 56, 60, 61, 64, 65, 68, 81, 82, 85, 86, 95, 96, 101, 103, 109,
                    130, 155, 160, 162, 169, 172, 220, 408 -> 6;
            case 4, 11, 13, 14, 15, 17, 18, 26, 28, 30, 32, 34, 35, 36, 38, 39, 40, 42, 43, 45, 47, 49, 50, 53, 57, 62,
                    63, 69, 71, 72, 76, 77, 78, 83, 84, 87, 88, 89, 90, 91, 92, 93, 102, 107, 115, 116, 126, 127, 128,
                    129, 131, 133, 135, 137, 139, 145, 148, 149, 151, 152, 153, 154, 156, 159, 161, 166, 170, 174, 177,
                    180, 182, 203, 207, 208, 209, 210, 211, 212, 213, 214, 216, 217, 218, 219, 221, 222, 223, 224, 225,
                    226, 227, 228, 229, 230, 231, 232, 233, 234, 235, 236, 238, 239, 240, 241, 242, 243, 244, 245, 246,
                    247, 249, 250, 251, 253, 254, 255, 256, 257, 258, 259, 263, 264, 265, 266, 267, 268, 269, 270, 271,
                    272, 274, 275, 276, 278, 282, 283, 284, 285, 286, 287, 288, 289, 290, 294, 295, 296, 297, 298, 299,
                    300, 301, 302, 303, 304, 305, 307, 308, 309, 310, 311, 312, 313, 315, 328, 335, 336, 340, 353, 356,
                    397, 402, 403, 404, 405, 406 -> 5;
            case 3, 8, 10, 16, 24, 25, 27, 46, 48, 52, 54, 55, 58, 59, 70, 73, 74, 75, 79, 80, 94, 100, 104, 105, 106,
                    112, 113, 114, 117, 118, 119, 120, 122, 123, 124, 125, 132, 134, 136, 138, 140, 141, 142, 143, 144,
                    147, 150, 158, 163, 164, 165, 167, 168, 173, 175, 176, 178, 179, 181, 184, 193, 194, 196, 197, 198,
                    199, 200, 201, 202, 215, 260, 273, 277, 279, 291, 292, 314, 316, 317, 318, 319, 320, 321, 322, 323,
                    324, 325, 326, 327, 329, 330, 331, 332, 333, 334, 337, 338, 339, 341, 342, 343, 344, 345, 346, 347,
                    348, 349, 350, 351, 352, 354, 355, 357, 358, 359, 360, 361, 362, 363, 364, 365, 366, 367, 368, 369,
                    370, 371, 372, 373, 374, 375, 376, 377, 389, 392, 393, 394, 395, 396, 398, 399, 400, 401, 409, 410 -> 4;
            default -> BUILD;
        };
    }

    /** Whether map layout {@code m} was built the way maps are built now. */
    public static boolean current(MapLayout m) {
        if (DreamMeadow.isMeadow(m.mapId()))
            return !m.vox() && m.tilesetId() == DreamMeadow.TILESET && m.standees().length == 0;
        return !m.vox() || m.tilesetId() >= revision(m.mapId());
    }

    private MapBuilder() {}

    /**
     * Where the extractor's JSON is: {@code -Dbs2mc.mapsDir} (dev runs), the config's mapsDir, out/maps beside the
     * game folder (the repository: gamedata and out side by side), {@code <game folder>/bs2mc-maps}, or
     * {@code bs2mc/maps} in Minecraft's folder.
     */
    public static Path mapsDir() {
        String dir = System.getProperty("bs2mc.mapsDir", "");
        if (!dir.isBlank()) return Path.of(dir);
        if (Bs2Config.mapsDir() != null) return Bs2Config.mapsDir();
        // the game is the repository's gamedata: the extractor wrote the maps to out/maps beside it
        Path repo = Bs2Config.gameDir().toAbsolutePath().normalize().resolveSibling("out").resolve("maps");
        if (Files.isDirectory(repo)) return repo;
        Path inGame = Bs2Config.gameDir().resolve("bs2mc-maps");
        return Files.isDirectory(inGame) ? inGame : FMLPaths.GAMEDIR.get().resolve("bs2mc").resolve("maps");
    }

    /** Maps to build in the background, the next ones first (see {@link #tick}). */
    private static final java.util.Deque<Integer> QUEUE = new java.util.ArrayDeque<>();
    private static final java.util.Set<Integer> QUEUED = new java.util.HashSet<>();
    private static List<Integer> nearby = List.of();
    /** The map a new game starts on (the prologue). */
    private static final int START_MAP = 7;

    /**
     * The server started: the whole game has hundreds of maps (~0.2 s each), so none is built now. The new game's
     * first map and the maps next to it, and then the maps next to wherever the party is, are built in the
     * background one at a time ({@link #tick}); a map the party goes to before that is built then ({@link MapWorld#ensure}).
     */
    public static void prebuild(net.minecraft.server.MinecraftServer server) {
        reset();
        near(START_MAP);
    }

    public static void reset() {
        loading = 0;
        placement = null;
        pending = null;
        loadingChunks.clear();
        QUEUE.clear();
        QUEUED.clear();
        nearby = List.of();
        MapExits.clear();
    }

    /** Map {@code mapId} and the maps its exits lead to, to be built soon (before the ones queued so far). */
    public static void near(int mapId) {
        java.util.List<Integer> next = new java.util.ArrayList<>();
        next.add(mapId);
        for (MapExits.Exit e : MapExits.of(mapId)) if (!next.contains(e.toMap())) next.add(e.toMap());
        prioritize(next);
    }

    private static void prioritize(List<Integer> next) {
        if (nearby.equals(next)) return;
        nearby = List.copyOf(next);
        for (int i = next.size() - 1; i >= 0; i--) {
            int id = next.get(i);
            if (id == loading || !Files.isRegularFile(voxOf(id))) continue;
            if (QUEUED.remove(id)) QUEUE.remove(id);
            QUEUE.addFirst(id);
            QUEUED.add(id);
        }
    }

    /** Discover neighbouring maps periodically. Once one is ready, place some of its blocks every tick. */
    public static void tick(net.minecraft.server.MinecraftServer server) {
        if (placement == null && server.getTickCount() % 10 != 0) return;
        ServerLevel level = server.getLevel(MapWorld.WONDERLAND);
        if (level == null) return;
        if (server.getTickCount() % 40 == 0) {
            var distance = new java.util.LinkedHashMap<Integer, Integer>();
            var layouts = MapPlacements.get(level).maps();
            for (var p : level.players()) {
                if (p.isSpectator()) continue;
                for (MapLayout m : layouts) {
                    if (!m.covers(p.getBlockX(), p.getBlockZ())) continue;
                    MapExits.nearby(distance, dev.bs2mc.story.StoryState.get(server), m.mapId(),
                            m.cellX(p.getBlockX()), m.cellY(p.getBlockZ()));
                    break;
                }
            }
            if (!distance.isEmpty()) prioritize(distance.keySet().stream()
                    .sorted(java.util.Comparator.comparingInt(distance::get)).toList());
        }
        // Building the next street can stall this one for the entire 2/e87 flyover.
        var bird = dev.bs2mc.story.MapEvents.live(2, 87);
        if (bird != null && bird.priority() == 2 && !bird.sheet().isEmpty() && bird.tickCount < 240) return;
        // A ticket makes hasChunk true before terrain generation is finished. Waiting for the
        // actual LevelChunks avoids blocking the server thread in getChunk on the next map.
        if (loading != 0) {
            var source = level.getChunkSource();
            boolean done = built(level, loading);
            if (!done && placement == null) {
                if (pending != null && !pending.isDone()) return;
                if (server.getTickCount() - loadingSince < 600)
                    for (var c : loadingChunks) if (source.getChunkNow(c.x(), c.z()) == null) return;
            }
            try {
                if (!done) {
                    if (pending != null) {
                        if (placement == null) placement = pending.join().start(level,MapWorld.corner(loading));
                        if (!placement.advance(level,false)) return;
                    }
                    // If somebody travels here early, ensure() uses the same placement and
                    // completes it synchronously. A partial layout is never sent to players.
                    MapWorld.ensure(level, loading);
                    done = true;
                }
            } catch (IOException | RuntimeException e) {
                done = true;
                com.mojang.logging.LogUtils.getLogger().warn("BS2: could not build map {}: {}", loading, e.toString());
            } finally {
                if (done) {
                    loading = 0;
                    pending = null;
                    placement = null;
                    for (var c : loadingChunks)
                        source.removeTicketWithRadius(net.minecraft.server.level.TicketType.PLAYER_LOADING, c, 0);
                    loadingChunks.clear();
                }
            }
            return;
        }
        while (!QUEUE.isEmpty()) {
            int id = QUEUE.pollFirst();
            QUEUED.remove(id);
            if (built(level, id)) continue;
            int[] size = size(id);
            BlockPos c = MapWorld.corner(id);
            for (int cz = (c.getZ() - 2) >> 4; cz <= (c.getZ() + size[1] * MapLayout.BLOCKS + 2) >> 4; cz++)
                for (int cx = (c.getX() - 2) >> 4; cx <= (c.getX() + size[0] * MapLayout.BLOCKS + 2) >> 4; cx++) {
                    var pos = new net.minecraft.world.level.ChunkPos(cx, cz);
                    level.getChunkSource().addTicketWithRadius(net.minecraft.server.level.TicketType.PLAYER_LOADING, pos, 0);
                    loadingChunks.add(pos);
                }
            loading = id;
            loadingSince = server.getTickCount();
            if (!DreamMeadow.isMeadow(id)) {
                Path file = voxOf(id), json = jsonOf(id);
                List<StoryData.Event> events = StoryData.events(id);
                pending = CompletableFuture.supplyAsync(() -> {
                    try {
                        return Terrain.read(file,json,id,events);
                    } catch (IOException e) {
                        throw new CompletionException(e);
                    }
                },net.minecraft.util.Util.nonCriticalIoPool());
            }
            return;
        }
    }

    // Only the two local files and immutable event descriptions are touched off the server thread.
    private record Terrain(VoxMap map, BuildData data) {
        static Terrain read(Path file, Path json, int mapId, List<StoryData.Event> events) throws IOException {
            VoxMap map = VoxMap.loadForBuild(file);
            return new Terrain(map,buildData(json,mapId,map.width,map.height,events));
        }

        VoxPlacement start(ServerLevel level, BlockPos corner) {
            return new VoxPlacement(level,corner,map,data);
        }
    }

    private static CompletableFuture<Terrain> pending;
    private static VoxPlacement placement;
    private static int loading;
    private static long loadingSince;
    private static final java.util.List<net.minecraft.world.level.ChunkPos> loadingChunks = new java.util.ArrayList<>();

    private static boolean built(ServerLevel level, int id) {
        for (MapLayout m : MapPlacements.get(level).maps()) if (m.mapId() == id && current(m)) return true;
        return false;
    }

    /** The queue contains only voxelized maps. */
    private static int[] size(int mapId) {
        try {
            return VoxMap.dimensions(voxOf(mapId));
        } catch (IOException | RuntimeException e) {
            return new int[] {64, 64};
        }
    }

    /**
     * Every voxelized map queued to be built in the background (a check of all of them: one a {@link #tick} - built
     * in one go, the chunks of hundreds of maps stay loaded and the server runs out of memory). Returns how many.
     */
    public static int buildAll() {
        int n = 0;
        for (int id = 1; id <= 999; id++) {
            if (!Files.isRegularFile(voxOf(id)) || !QUEUED.add(id)) continue;
            QUEUE.addLast(id);
            n++;
        }
        return n;
    }

    private static Path voxOf(int mapId) {
        return mapsDir().resolve(String.format("Map%03d.vox", mapId));
    }

    public static Path jsonOf(int mapId) {
        return mapsDir().resolve(String.format("Map%03d.json", mapId));
    }

    /**
     * Builds map {@code mapId} with its north-west corner at {@code corner} (whose y is the floor of height 0: one
     * stands there) and tells everyone in the level.
     *
     * @return the layout built
     */
    public static MapLayout build(ServerLevel level, int mapId, BlockPos corner) throws IOException {
        if (DreamMeadow.isMeadow(mapId)) {
            MapLayout layout = DreamMeadow.build(level, mapId, corner);
            MapPlacements.get(level).add(layout);
            for (ServerPlayer pl : level.players()) added(pl, layout);
            return layout;
        }
        Path vox = VoxMap.fileOf(mapsDir(), mapId);
        if (Files.exists(vox)) {
            boolean queued = mapId == loading && pending != null && level.dimension() == MapWorld.WONDERLAND
                    && corner.equals(MapWorld.corner(mapId));
            VoxPlacement work;
            if (queued && placement != null) work = placement;
            else {
                Terrain terrain;
                if (queued) {
                    try {
                        terrain = pending.join();
                    } catch (CompletionException ex) {
                        if (ex.getCause() instanceof IOException io) throw io;
                        throw ex;
                    }
                } else terrain = Terrain.read(vox,jsonOf(mapId),mapId,StoryData.events(mapId));
                work = terrain.start(level,corner);
            }
            if (!work.complete()) work.advance(level,true);
            return finishVox(level,mapId,corner,work);
        }
        JsonObject json = JsonParser.parseString(Files.readString(jsonOf(mapId), StandardCharsets.UTF_8)).getAsJsonObject();
        int w = json.get("width").getAsInt(), h = json.get("height").getAsInt();
        int tilesetId = json.has("tileset") && json.get("tileset").isJsonObject()
                ? json.getAsJsonObject("tileset").get("id").getAsInt() : json.get("tileset").getAsInt();
        int[] tiles = new int[w * h * 3], tops = new int[w * h];
        BlockState tile = Bs2Mc.TILE.get().defaultBlockState(), air = Blocks.AIR.defaultBlockState();
        int ox = corner.getX(), oy = corner.getY(), oz = corner.getZ();
        int lowest = Integer.MAX_VALUE;
        List<int[]> columns = new ArrayList<>();             // x, y (cell), top block y; or no top: a pit / nothing
        for (JsonElement e : json.getAsJsonArray("cells")) {
            JsonObject c = e.getAsJsonObject();
            int x = c.get("x").getAsInt(), y = c.get("y").getAsInt();
            JsonArray t = c.getAsJsonArray("tiles");
            for (int z = 0; z < 3 && z < t.size(); z++) tiles[(x + y * w) * 3 + z] = t.get(z).getAsInt();
            boolean empty = c.has("empty") && c.get("empty").getAsBoolean();
            boolean pit = c.has("pit") && c.get("pit").getAsBoolean();
            boolean solid = c.has("solid") && c.get("solid").getAsBoolean();
            double height = solid && c.has("top") ? c.get("top").getAsDouble() : c.has("floor") ? c.get("floor").getAsDouble() : 0;
            int top = oy - 1 + (int) Math.round(height * MapLayout.BLOCKS);
            boolean none = empty || (pit && !solid);
            columns.add(new int[] {x, y, none ? Integer.MIN_VALUE : top});
            tops[x + y * w] = none ? MapLayout.NO_TOP : top;
            if (!none) lowest = Math.min(lowest, top);
        }
        int bottom = (lowest == Integer.MAX_VALUE ? oy - 1 : Math.min(lowest, oy - 1)) - GROUND;
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int[] col : columns) {
            int top = col[2];
            for (int dx = 0; dx < MapLayout.BLOCKS; dx++) for (int dz = 0; dz < MapLayout.BLOCKS; dz++) {
                int bx = ox + col[0] * MapLayout.BLOCKS + dx, bz = oz + col[1] * MapLayout.BLOCKS + dz;
                int to = top == Integer.MIN_VALUE ? bottom - 1 : top;
                for (int y = bottom; y <= to; y++) level.setBlock(p.set(bx, y, bz), tile, Block.UPDATE_CLIENTS);
                for (int y = Math.max(to + 1, bottom); y <= Math.max(to, oy) + CLEAR; y++) {
                    p.set(bx, y, bz);
                    if (!level.getBlockState(p).isAir()) level.setBlock(p, air, Block.UPDATE_CLIENTS);
                }
            }
        }
        int[] standees = standees(level, json, w, h, ox, oz, tiles, tops);
        // the game's bonfires (the extractor finds them by their events): a bonfire block on the cell
        if (json.has("bonfires")) for (JsonElement e : json.getAsJsonArray("bonfires")) {
            int bx = e.getAsJsonObject().get("x").getAsInt(), by = e.getAsJsonObject().get("y").getAsInt();
            if (bx < 0 || by < 0 || bx >= w || by >= h || tops[bx + by * w] == MapLayout.NO_TOP) continue;
            level.setBlock(p.set(ox + bx * MapLayout.BLOCKS, tops[bx + by * w] + 1, oz + by * MapLayout.BLOCKS),
                    Bs2Mc.BONFIRE.get().defaultBlockState(), Block.UPDATE_CLIENTS);
        }
        MapLayout layout = new MapLayout(mapId, tilesetId, ox, oy, oz, w, h, tiles, tops, standees, false);
        MapPlacements.get(level).add(layout);
        for (ServerPlayer pl : level.players()) added(pl, layout);
        return layout;
    }

    /**
     * Builds map {@code mapId} from its {@link VoxMap} (tools/voxelize-map.mjs: the VR mod's scene cut into blocks):
     * {@code bs2mc:tile} where it is solid - only the shell: a block with solids on all six sides is left out, nobody
     * sees or reaches it -, {@code bs2mc:standee} (no collision) where a free picture stands in the air, the rest of
     * the map's box cleared. The client draws every block from the same file.
     */
    private static MapLayout finishVox(ServerLevel level, int mapId, BlockPos corner, VoxPlacement work) {
        int ox = corner.getX(), oy = corner.getY(), oz = corner.getZ();
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        VoxMap v = work.map;
        BuildData data = work.data;
        int[] tops = new int[v.width * v.height];
        for (int i = 0; i < tops.length; i++) tops[i] = v.tops[i] == VoxMap.NO_TOP ? MapLayout.NO_TOP : oy + v.tops[i];
        // the game's bonfires: a bonfire block where the game's fire is (its event's cell); without the game's events,
        // where the extractor's JSON puts them (the cell one stands on beside it)
        boolean hasFireEvent = false;
        var st = dev.bs2mc.story.StoryState.get(level.getServer());
        for (var event : StoryData.events(mapId)) {
            if (!dev.bs2mc.story.Bonfires.is(event)) continue;
            hasFireEvent = true;
            int x = event.x(), y = event.y();
            if (x < 0 || y < 0 || x >= v.width || y >= v.height) continue;
            int t = v.top(x, y);
            if (t == VoxMap.NO_TOP) continue;
            boolean lit = dev.bs2mc.story.Bonfires.lit(st, mapId, event);
            level.setBlock(p.set(ox + x * MapLayout.BLOCKS, oy + t + 1, oz + y * MapLayout.BLOCKS),
                    Bs2Mc.BONFIRE.get().defaultBlockState().setValue(dev.bs2mc.block.BonfireBlock.LIT, lit), Block.UPDATE_CLIENTS);
        }
        if (!hasFireEvent) for (JsonElement e : data.bonfires()) {
            int bx = e.getAsJsonObject().get("x").getAsInt(), by = e.getAsJsonObject().get("y").getAsInt();
            if (bx < 0 || by < 0 || bx >= v.width || by >= v.height) continue;
            int t = v.top(bx, by);
            if (t == VoxMap.NO_TOP) continue;
            level.setBlock(p.set(ox + bx * MapLayout.BLOCKS, oy + t + 1, oz + by * MapLayout.BLOCKS),
                    Bs2Mc.BONFIRE.get().defaultBlockState(), Block.UPDATE_CLIENTS);
        }
        work.log(mapId);
        MapLayout layout = new MapLayout(mapId, revision(mapId), ox, oy, oz, v.width, v.height, new int[v.width * v.height * 3], tops, new int[0], true);
        MapPlacements.get(level).add(layout);
        for (ServerPlayer pl : level.players()) added(pl, layout);
        return layout;
    }

    // Drop the full JSON tree before placing blocks. No cross-world or cross-reload cache.
    record BuildData(boolean[] blocked, JsonArray bonfires) {}

    static BuildData buildData(int mapId, int w, int h) {
        return buildData(jsonOf(mapId),mapId,w,h,StoryData.events(mapId));
    }

    private static BuildData buildData(Path json, int mapId, int w, int h, List<StoryData.Event> events) {
        if (Files.exists(json)) {
            try (var reader = Files.newBufferedReader(json, StandardCharsets.UTF_8)) {
                var root = JsonParser.parseReader(reader).getAsJsonObject();
                return buildData(root, mapId, w, h, events);
            } catch (IOException | RuntimeException ex) {
                com.mojang.logging.LogUtils.getLogger().warn("BS2: map {} passability: {}", mapId, ex.toString());
            }
        }
        return new BuildData(new boolean[w * h], new JsonArray());
    }

    static BuildData buildData(JsonObject root, int mapId, int w, int h, List<StoryData.Event> events) {
        boolean[] out = new boolean[w * h];
        var tables = new java.util.BitSet();
        boolean hasCounters = switch (mapId) {
            case 12, 67, 76, 101, 154, 155, 156 -> true;
            default -> false;
        };
        for (JsonElement e : root.getAsJsonArray("cells")) {
            JsonObject c = e.getAsJsonObject();
            int x = c.get("x").getAsInt(), y = c.get("y").getAsInt();
            if (x < 0 || y < 0 || x >= w || y >= h) continue;
            boolean pass = !c.has("pass") || c.get("pass").getAsBoolean();
            boolean pit = c.has("pit") && c.get("pit").getAsBoolean();
            // The south edge of the Dean's desk is walkable in 2D but has four raised
            // chairs in the volume. Keep the aisle at x=14 open for e9 and the way to e3.
            boolean chair = mapId == 149 && y == 20 && x >= 10 && x <= 13
                    && c.has("tiles") && c.getAsJsonArray("tiles").size() >= 3
                    && c.getAsJsonArray("tiles").get(2).getAsInt() == 226 + (x - 10);
            out[x + y * w] = (!pass || chair) && !pit;
            // The changing plate, note or sparkle sits on a fixed counter. Removing the
            // event must not turn a single tile of the counter into a stair.
            if (hasCounters && out[x + y * w] && c.has("kind") && "low".equals(c.get("kind").getAsString()))
                tables.set(x + y * w);
        }
        var exits = new java.util.BitSet();
        if (root.has("exits")) for (JsonElement e : root.getAsJsonArray("exits")) {
            int x = e.getAsJsonObject().get("x").getAsInt(), y = e.getAsJsonObject().get("y").getAsInt();
            if (x < 0 || y < 0 || x >= w || y >= h) continue;
            exits.set(x + y * w);
            out[x + y * w] = false;
        }
        for (var e : events) {
            if (e.x() < 0 || e.y() < 0 || e.x() >= w || e.y() >= h) continue;
            int k = e.x() + e.y() * w;
            if (tables.get(k)) {
                // The book opens the memory room on action. 100/e8 returns to the aisle at (31,36).
                if (mapId == 101 && e.id() == 18 && e.x() == 32 && e.y() == 36 && e.pages().size() == 1
                        && e.pages().getFirst().trigger() == 0) out[k] = true;
                continue;
            }
            // Griffy sits on the bridge rail. Removing e2 must not open the rail to a two-block step.
            if (mapId == 130 && e.id() == 2 && e.x() == 8 && e.y() == 30 && out[k]) continue;
            // a thing that always stands in the way (one page, "same as characters", not walked through: a sword
            // stuck in the ground, a crate) has no entity of its own to shut its cell - the cell is shut here; the
            // rest (doors, people, what the story moves or takes away) shut or open it themselves
            out[k] = !exits.get(k) && staticBlocker(mapId, e);
        }
        return new BuildData(out, root.has("bonfires") ? root.getAsJsonArray("bonfires") : new JsonArray());
    }

    private static final java.util.regex.Pattern FIXED_SHEET = java.util.regex.Pattern.compile("^[!$]*!.*");
    private static final java.util.regex.Pattern DOOR = java.util.regex.Pattern.compile(
            "door|扉|ドア|門|gate", java.util.regex.Pattern.CASE_INSENSITIVE);

    // These touch gates hide and turn through on their own route (205, target 0).
    // Only the live event may block the opening. The adjoining bars stay fixed.
    public static boolean dungeonGate(int mapId, StoryData.Page page) {
        return mapId == 152 && page.trigger() == 1 && page.characterName().equals("!Other3")
                && page.characterIndex() == 6;
    }

    private static boolean staticBlocker(int mapId, StoryData.Event e) {
        if (e.pages().size() != 1) return false;
        var p = e.pages().getFirst();
        if (dungeonGate(mapId, p)) return false;
        // CE40 makes the caller transparent and passable. A permanent SHUT would
        // still block the door after the live fog had completely disappeared.
        if (p.characterName().equals("!Flame") && p.characterIndex() == 7
                && p.list().stream().anyMatch(cmd -> cmd.code() == 117 && cmd.i(0) == 40)) return false;
        var c = p.cond();
        if (dev.bs2mc.entity.BodyFootprint.debris(mapId, e.id(), p.characterName(), p.characterIndex())) return false;
        // (things only: a '!' sheet or a tile - people have their own entity)
        return p.priority() == 1 && !p.through() && p.moveType() == 0 && (p.tileId() > 0 || FIXED_SHEET.matcher(p.characterName()).matches())
                && !p.characterName().contains("篝火")
                && !DOOR.matcher(p.characterName()).find()
                && c != null && !(c.switch1() || c.switch2() || c.variable() || c.selfSwitch() || c.item() || c.actor());
    }

    /**
     * The map's standees (the extractor's {@code stacks}: B-E pictures the VR mod stands up - trees, stumps, posts):
     * {@code bs2mc:standee} blocks over their foot cell, n tiles = 2n blocks tall, and their tiles taken off the flat
     * layers of the cells they were drawn on. Returns them for {@link MapLayout#standees}.
     */
    private static int[] standees(ServerLevel level, JsonObject json, int w, int h, int ox, int oz, int[] tiles, int[] tops) {
        if (!json.has("stacks")) return new int[0];
        JsonArray stacks = json.getAsJsonArray("stacks");
        java.util.Set<Integer> feet = new java.util.HashSet<>();
        for (JsonElement e : stacks) feet.add(e.getAsJsonObject().get("x").getAsInt() + e.getAsJsonObject().get("y").getAsInt() * w);
        BlockState standee = Bs2Mc.STANDEE.get().defaultBlockState();
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        java.util.List<Integer> out = new ArrayList<>();
        java.util.Set<Integer> taken = new java.util.HashSet<>();
        for (JsonElement e : stacks) {
            JsonObject st = e.getAsJsonObject();
            int x = st.get("x").getAsInt(), y = st.get("y").getAsInt();
            if (x < 0 || y < 0 || x >= w || y >= h || !taken.add(x + y * w)) continue;   // one per cell
            int top = tops[x + y * w];
            if (top == MapLayout.NO_TOP) continue;
            JsonArray t = st.getAsJsonArray("tiles");
            int n = t.size();
            if (n == 0) continue;
            int elev = st.has("elev") ? st.get("elev").getAsInt() : 0;
            int base = top + 1 + elev * MapLayout.BLOCKS;
            boolean alone = !feet.contains(x - 1 + y * w) && !feet.contains(x + 1 + y * w);
            out.add(x); out.add(y); out.add(base); out.add(alone ? 1 : 0); out.add(n);
            for (int i = 0; i < n; i++) {
                int id = t.get(i).getAsInt();
                out.add(id);
                int row = y - i;                          // drawn on the map at row y - i: not on the floor any more
                if (id != 0 && row >= 0) for (int z = 0; z < 3; z++) if (tiles[(x + row * w) * 3 + z] == id) tiles[(x + row * w) * 3 + z] = 0;
            }
            for (int dx = 0; dx < MapLayout.BLOCKS; dx++) for (int dz = 0; dz < MapLayout.BLOCKS; dz++)
                for (int k = 0; k < n * MapLayout.BLOCKS; k++) {
                    p.set(ox + x * MapLayout.BLOCKS + dx, base + k, oz + y * MapLayout.BLOCKS + dz);
                    if (level.getBlockState(p).isAir()) level.setBlock(p, standee, Block.UPDATE_CLIENTS);
                }
        }
        return out.stream().mapToInt(Integer::intValue).toArray();
    }

    /** A cell to arrive on when nothing says where: the first place a Transfer Player in the game leads to, or the middle. */
    public static int[] entrance(int mapId) throws IOException {
        if (DreamMeadow.isMeadow(mapId)) return new int[] {15, mapId == 110 ? 12 : 13};
        JsonObject json = JsonParser.parseString(Files.readString(jsonOf(mapId), StandardCharsets.UTF_8)).getAsJsonObject();
        if (json.has("seeds") && !json.getAsJsonArray("seeds").isEmpty()) {
            JsonArray s = json.getAsJsonArray("seeds").get(0).getAsJsonArray();
            return new int[] {s.get(0).getAsInt(), s.get(1).getAsInt()};
        }
        return new int[] {json.get("width").getAsInt() / 2, json.get("height").getAsInt() / 2};
    }

    /** Tells {@code player} every map built in their level (as they come into it). */
    public static void send(ServerPlayer player) {
        if (!player.connection.hasChannel(MapLayoutPayload.TYPE)) return;
        PacketDistributor.sendToPlayer(player, new MapLayoutPayload(MapPlacements.get(player.level()).maps(), true));
    }

    /** Tells {@code player} of one map just built (or built again) in their level. */
    private static void added(ServerPlayer player, MapLayout m) {
        if (!player.connection.hasChannel(MapLayoutPayload.TYPE)) return;
        PacketDistributor.sendToPlayer(player, new MapLayoutPayload(List.of(m), false));
    }
}
