package dev.bs2mc.client;

import com.mojang.serialization.MapCodec;
import dev.bs2mc.data.Bs2Game;
import dev.bs2mc.data.TilesetData;
import dev.bs2mc.map.DreamMeadow;
import dev.bs2mc.map.MapLayout;
import dev.bs2mc.map.TilePieces;
import dev.bs2mc.map.VoxMap;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BiFunction;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.builders.UVPair;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.renderer.chunk.ChunkSectionLayer;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.ModelBaker;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.client.resources.model.sprite.Material;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.data.AtlasIds;
import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.model.DynamicBlockStateModel;
import net.neoforged.neoforge.client.model.block.CustomUnbakedBlockStateModel;
import net.neoforged.neoforge.client.model.quad.BakedColors;
import net.neoforged.neoforge.client.model.quad.BakedNormals;
import org.joml.Vector3f;

/**
 * The look of {@code bs2mc:tile}: by the block's position, the map built there ({@link ClientMaps}), its cell and the
 * quarter of the cell the block is; each face shows that quarter of the cell's three tile layers, one over the other
 * (pieces cut from the tileset sheets of the generated pack, {@link TilePack}). Off any map, or without the game, it
 * is plain stone.
 */
public final class TileModel implements DynamicBlockStateModel {
    private static final Direction[] DIRECTIONS = Direction.values();
    private final Material.Baked fallback;
    private final Part stone;

    // Bind the model once. Even a cache hit otherwise allocates a capturing lambda per block.
    private final BiFunction<ClientVox, VoxParts.Block<BlockStateModelPart>, BlockStateModelPart> bakePart = this::buildVoxPart;

    /** bs2mc:standee rather than bs2mc:tile. */
    private final boolean standee;

    /** One shared blackstone model per direction for the bare underside and outer walls. */
    private final Part[] bare = new Part[DIRECTIONS.length];

    private TileModel(Material.Baked fallback, Material.Baked dark, boolean standee) {
        this.fallback = fallback;
        this.standee = standee;
        Map<Direction, List<BakedQuad>> q = new EnumMap<>(Direction.class);
        for (Direction d : DIRECTIONS) {
            q.put(d, List.of(quad(d, fallback.sprite(), 0, 0, 1, 1, 0)));
            if (dark != null) bare[d.ordinal()] = new Part(
                    Map.of(d, List.of(quad(d, dark.sprite(), 0, 0, 1, 1, 0))), List.of(), fallback);
        }
        this.stone = new Part(q, List.of(), fallback);
    }

    @Override
    public void collectParts(BlockAndTintGetter level, BlockPos pos, BlockState state, RandomSource random, List<BlockStateModelPart> parts) {
        MapLayout m = ClientMaps.at(pos.getX(), pos.getZ());
        if (m != null && m.vox()) {
            BlockStateModelPart p = voxPart(m, pos);
            if (p != null) parts.add(p);
            return;
        }
        TilesetData ts = m == null ? null : Bs2Game.tileset(m.tilesetId());
        if (standee) {
            if (ts != null) standee(m, ts, pos, parts);
            return;
        }
        if (ts == null) {
            parts.add(stone);
            return;
        }
        int x = pos.getX(), y = pos.getY(), z = pos.getZ();
        if (DreamMeadow.isMeadow(m.mapId()) && y >= m.oy()) {
            int patch = DreamMeadow.treePatch(x - m.ox(), y - m.oy(), z - m.oz());
            if (patch >= 0) {
                TextureAtlasSprite s = sheet(ts.sheets().get(DreamMeadow.TREE_SHEET));
                if (s == null) { parts.add(stone); return; }
                float u = (patch % 16) * 16, v = (patch / 16) * 16;
                float w = s.contents().width(), h = s.contents().height();
                Map<Direction, List<BakedQuad>> faces = new EnumMap<>(Direction.class);
                for (Direction d : DIRECTIONS)
                    faces.put(d, List.of(quad(d, s, u / w, v / h, (u + 16) / w, (v + 16) / h, 0)));
                parts.add(new Part(faces, List.of(), fallback));
                return;
            }
        }
        int cx = m.cellX(x), cy = m.cellY(z);
        int xq = Math.floorMod(x - m.ox(), MapLayout.BLOCKS), zq = Math.floorMod(z - m.oz(), MapLayout.BLOCKS);
        Map<Direction, List<BakedQuad>> quads = new EnumMap<>(Direction.class);
        for (Direction d : DIRECTIONS) {
            int artX = cx, artY = cy, q = zq * 2 + xq;
            if (d.getAxis().isHorizontal()) {
                // A side face: the game draws a wall's face on the rows under its top, so the face hangs the art of
                // the cells above this one: from the floor in front of the face up, row cy, cy-1, cy-2...
                int nx = cx, ny = cy;
                if (d == Direction.SOUTH && zq == 1) ny++;
                else if (d == Direction.NORTH && zq == 0) ny--;
                else if (d == Direction.EAST && xq == 1) nx++;
                else if (d == Direction.WEST && xq == 0) nx--;
                if (nx != cx || ny != cy) {
                    int base = m.top(nx, ny);
                    if (base == MapLayout.NO_TOP) base = m.oy() - 1;
                    int k = Math.max(0, y - base - 1);             // blocks above the floor in front
                    int row = cy - k / MapLayout.BLOCKS;
                    if (row >= 0) artY = row;
                    int across = switch (d) {                      // left/right half, as seen from outside
                        case SOUTH -> xq;
                        case NORTH -> 1 - xq;
                        case EAST -> 1 - zq;
                        default -> zq;
                    };
                    q = (k % 2 == 1 ? 0 : 2) + across;             // the upper or lower half of the tile
                }
            }
            List<BakedQuad> list = layers(m, ts, artX, artY, q, d);
            quads.put(d, list.isEmpty() ? stone.getQuads(d) : list);
        }
        parts.add(new Part(quads, List.of(), fallback));
    }

    /**
     * A block of an upright picture: its level picks the tile and the half of it; the north blocks of the cell hold the
     * picture's plane across the cell's middle (seen from the south as drawn, from the north mirrored), and when it
     * stands alone in its row, the west blocks a second plane north-south (a cross, like a flower).
     */
    private void standee(MapLayout m, TilesetData ts, BlockPos pos, List<BlockStateModelPart> parts) {
        int x = pos.getX(), z = pos.getZ();
        int cx = m.cellX(x), cy = m.cellY(z), k = m.standeeAt(cx, cy);
        if (k < 0) return;
        int[] st = m.standees();
        int level = pos.getY() - st[k + 2], n = st[k + 4];
        if (level < 0 || level >= n * MapLayout.BLOCKS) return;
        int id = st[k + 5 + level / MapLayout.BLOCKS], half = level % 2 == 1 ? 0 : 2;
        int xq = Math.floorMod(x - m.ox(), MapLayout.BLOCKS), zq = Math.floorMod(z - m.oz(), MapLayout.BLOCKS);
        List<BakedQuad> quads = new ArrayList<>(4);
        if (zq == 0) plane(ts, id, half + xq, Direction.SOUTH, Direction.NORTH, quads);
        if (st[k + 3] == 1 && xq == 0) plane(ts, id, half + 1 - zq, Direction.EAST, Direction.WEST, quads);
        if (!quads.isEmpty()) parts.add(new Part(Map.of(), quads, fallback));
    }

    /** Quarter q of tile {@code id} on the block's {@code front} face, and mirrored facing back from the same plane. */
    private static void plane(TilesetData ts, int id, int q, Direction front, Direction back, List<BakedQuad> out) {
        int[] at = new int[2];
        int sheet = TilePieces.piece(id, q, at);
        if (sheet < 0 || sheet >= ts.sheets().size() || ts.sheets().get(sheet).isEmpty()) return;
        TextureAtlasSprite s = sheet(ts.sheets().get(sheet));
        if (s == null) return;
        float w = s.contents().width(), h = s.contents().height();
        if (at[0] + 16 > w || at[1] + 16 > h) return;
        float u0 = at[0] / w, v0 = at[1] / h, u1 = (at[0] + 16) / w, v1 = (at[1] + 16) / h;
        out.add(quad(front, s, u0, v0, u1, v1, 0));
        out.add(quad(back, s, u1, v0, u0, v1, -1));          // the far face moved onto the front one's plane
    }

    /** The quads of one face: quarter {@code q} of the three tile layers of cell (cx, cy), lowest first. */
    private static List<BakedQuad> layers(MapLayout m, TilesetData ts, int cx, int cy, int q, Direction d) {
        int[] at = new int[2];
        List<BakedQuad> list = new ArrayList<>(3);
        for (int layer = 0; layer < 3; layer++) {
            int sheet = TilePieces.piece(m.tile(cx, cy, layer), q, at);
            if (sheet < 0 || sheet >= ts.sheets().size() || ts.sheets().get(sheet).isEmpty()) continue;
            TextureAtlasSprite s = sheet(ts.sheets().get(sheet));
            if (s == null) continue;
            float w = s.contents().width(), h = s.contents().height();
            if (at[0] + 16 > w || at[1] + 16 > h) continue;
            // each layer a hair off the face, so the upper ones (decor) win over the floor instead of flickering
            list.add(quad(d, s, at[0] / w, at[1] / h, (at[0] + 16) / w, (at[1] + 16) / h, list.size() * 0.002F));
        }
        return list;
    }

    @Override
    public Material.Baked particleMaterial() {
        return fallback;
    }

    @Override
    public int materialFlags() {
        return 0;
    }

    // ---- the sheets in the block atlas ----------------------------------------------------------------------------

    private static volatile Map<String, TextureAtlasSprite> sheets = new ConcurrentHashMap<>();

    static void clearSheets() {
        // An in-flight lookup can finish on the previous map without repopulating this one.
        sheets = new ConcurrentHashMap<>();
    }

    /** A sheet's sprite in the block atlas, or null when the pack has no such picture. */
    private static TextureAtlasSprite sheet(String name) {
        TextureAtlas atlas = Minecraft.getInstance().getAtlasManager().getAtlasOrThrow(AtlasIds.BLOCKS);
        TextureAtlasSprite s = sheets.computeIfAbsent(name, n -> atlas.getSprite(
                Identifier.fromNamespaceAndPath(dev.bs2mc.Bs2Mc.MODID, "block/sheet/" + TilesetData.sheetKey(n))));
        return s == atlas.missingSprite() ? null : s;
    }

    // ---- maps cut from the VR mod's scene (VoxMap) ---------------------------------------------------------------

    /**
     * Block {@code pos} of a map built from its .vox: its open faces (each up to three layers of the VR mod's tiles, a
     * hair apart) and the free quads it keeps (pictures, grilles: drawn whichever way one looks, both sides). Made once
     * per block and kept; null when it shows nothing.
     */
    private BlockStateModelPart voxPart(MapLayout m, BlockPos pos) {
        ClientVox cached = ClientVox.get(m.mapId());
        if (cached == null) return standee ? null : stone;
        int x = pos.getX() - m.ox(), y = pos.getY() - m.oy(), z = pos.getZ() - m.oz();
        return cached.parts.part(VoxMap.key(x, y, z), cached, bakePart);
    }

    private Part buildVoxPart(ClientVox cached, VoxParts.Block<BlockStateModelPart> look) {
        var face = look.onlyFace();
        if (face != null && face.layers().length == 0 && look.free().isEmpty()
                && cached.ground == null && bare[face.dir()] != null) return bare[face.dir()];
        VoxMap v = cached.map;
        var sprites = cached.sprites;
        Map<Direction, List<BakedQuad>> quads = new EnumMap<>(Direction.class);
        for (Direction d : DIRECTIONS) {
            VoxMap.Face f = look.face(d.ordinal());
            if (f == null) continue;
            List<BakedQuad> list = new ArrayList<>(f.layers().length);
            int shade = cached.occluders == null || f.layers().length == 0 ? 0
                    : SHADE[d.ordinal()].mask(cached.occluders, f.x(), f.y(), f.z());
            for (int l = 0; l < f.layers().length; l++) {
                VoxMap.Layer layer = f.layers()[l];
                ClientVox.Region s = layer.sprite() < sprites.length ? sprites[layer.sprite()] : null;
                if (s == null) continue;
                Vector3f[] vs = l == 0 ? BASE[d.ordinal()] : corners(d, l * 0.002F);
                var tint = cached.ground != null && d == Direction.UP && l == 0
                        ? cached.ground.surface(f.x(), f.y(), f.z())
                        : cached.regionLight != null ? cached.regionLight.surface(f.x(), f.y(), f.z(), vs)
                        : cached.ward != null ? cached.ward.surface(f.x(), f.z(), vs, false) : BakedColors.DEFAULT;
                tint = CornerShade.shade(tint, shade);
                if (cached.lanterns != null) tint = cached.lanterns.surface(f.x(),f.y(),f.z(),vs,tint);
                list.add(pixelQuad(vs, layer.uv(), s, v.spriteSize[layer.sprite()], d, false, tint,
                        v.mapId == 101 ? LibraryLight.landing(f) : 0));
            }
            // a face no quad of the VR mod's scene lies on (the ground under the map, its outer edge): plain dark, as the
            // VR mod backs its walls
            if (list.isEmpty() && bare[d.ordinal()] != null) list = bare[d.ordinal()].getQuads(d);
            quads.put(d, list);
        }
        List<BakedQuad> inside = cached.ground == null && look.free().isEmpty() ? List.of() : new ArrayList<>();
        if (cached.ground != null) parkEdge(cached, look.face(Direction.UP.ordinal()), inside);
        for (VoxMap.Free q : look.free()) addProp(cached, q, 0, 0, inside);
        if (quads.isEmpty() && inside.isEmpty()) return null;
        return new Part(quads, inside, fallback);
    }

    private static void addProp(ClientVox cached, VoxMap.Free q, int dx, int dy, List<BakedQuad> inside) {
        ClientVox.Region s = q.sprite() < cached.sprites.length ? cached.sprites[q.sprite()] : null;
        if (s == null) return;
        Vector3f[] vs = new Vector3f[4];
        for (int i = 0; i < 4; i++) vs[i] = new Vector3f(q.pos()[i * 3] + dx, q.pos()[i * 3 + 1] + dy, q.pos()[i * 3 + 2]);
        float[] n = q.normal();
        Direction d = Direction.getApproximateNearest(n[0], n[1], n[2]);
        var shade = cached.ward != null && !q.diffuser() ? cached.ward.surface(q.x(), q.z(), vs, false) : BakedColors.DEFAULT;
        boolean regional = cached.regionLight != null && cached.regionLight.lightsProps() && !q.lit();
        if (regional) shade = cached.regionLight.surface(q.x(),q.y(),q.z(),vs);
        if (cached.lanterns != null && !q.lit()) shade = cached.lanterns.surface(q.x(),q.y(),q.z(),vs,shade);
        inside.add(pixelQuad(vs, q.uv(), s, cached.map.spriteSize[q.sprite()], d, false, shade,
                q.lit() || q.diffuser() && cached.ward != null ? 14 : cached.map.mapId == 101 && LibraryLight.flight(q) ? 9 : 0));
        if (q.bothSides()) inside.add(pixelQuad(vs, q.uv(), s, cached.map.spriteSize[q.sprite()], d.getOpposite(), true,
                regional || cached.lanterns != null ? BakedColors.of(shade.color(3),shade.color(2),shade.color(1),shade.color(0))
                : cached.ward != null ? cached.ward.surface(q.x(), q.z(), vs, true) : BakedColors.DEFAULT, 0));
    }

    /** Continue the opposite lawn, lamps and trees beyond each crossing. No duplicate entities or walkable blocks. */
    private static void parkEdge(ClientVox cached, VoxMap.Face edge, List<BakedQuad> out) {
        if (edge == null || edge.y() != -1) return;
        int span = cached.map.sx;
        int sign = edge.x() == 0 ? -1 : edge.x() == span - 1 ? 1 : 0;
        if (sign == 0) return;
        int up = Direction.UP.ordinal();
        for (int step = 1; step <= ParkGround.DEPTH; step++) {
            int offset = sign * step;
            int x = edge.x() + offset - sign * span;
            // Use grass underneath raised scenery where there is no face at lawn height.
            var floor = cached.parts.face(VoxMap.key(x, edge.y(), edge.z()), up);
            if (floor == null || floor.layers().length == 0) floor = edge;
            if (floor.layers().length == 0) continue;
            var layer = floor.layers()[0];
            var sprite = cached.sprites[layer.sprite()];
            if (sprite == null) continue;
            Vector3f[] vs = new Vector3f[4];
            for (int i = 0; i < 4; i++) vs[i] = new Vector3f(offset + CUBE[up][i][0], 1, CUBE[up][i][2]);
            out.add(pixelQuad(vs, layer.uv(), sprite, cached.map.spriteSize[layer.sprite()], Direction.UP,
                    false, cached.ground.surface(x, edge.y(), edge.z()), 0));
        }
        for (var q : cached.ground.across(edge.x(), edge.z()))
            addProp(cached, q, q.x() + sign * span - edge.x(), q.y() - edge.y(), out);
    }

    /** The corners of a unit block's face per direction, in Minecraft's order (as {@link #quad}). */
    private static final float[][][] CUBE = {
            {{0, 0, 1}, {0, 0, 0}, {1, 0, 0}, {1, 0, 1}},
            {{0, 1, 0}, {0, 1, 1}, {1, 1, 1}, {1, 1, 0}},
            {{1, 1, 0}, {1, 0, 0}, {0, 0, 0}, {0, 1, 0}},
            {{0, 1, 1}, {0, 0, 1}, {1, 0, 1}, {1, 1, 1}},
            {{0, 1, 0}, {0, 0, 0}, {0, 0, 1}, {0, 1, 1}},
            {{1, 1, 1}, {1, 0, 1}, {1, 0, 0}, {1, 1, 0}},
    };

    // Lighting reads the coordinates. BakedQuad exposes them as read-only Vector3fc.
    private static final CornerShade[] SHADE = new CornerShade[DIRECTIONS.length];
    private static final Vector3f[][] BASE = new Vector3f[DIRECTIONS.length][];
    static {
        for (Direction d : DIRECTIONS) {
            BASE[d.ordinal()] = corners(d, 0);
            SHADE[d.ordinal()] = new CornerShade(CUBE[d.ordinal()]);
        }
    }

    private static Vector3f[] corners(Direction d, float lift) {
        float[][] c = CUBE[d.ordinal()];
        Vector3f[] v = new Vector3f[4];
        for (int i = 0; i < 4; i++)
            v[i] = new Vector3f(c[i][0] + d.getStepX() * lift, c[i][1] + d.getStepY() * lift, c[i][2] + d.getStepZ() * lift);
        return v;
    }

    /** A quad with corners {@code v} showing pixels {@code uv} (u, v per corner) of a VR atlas of size {@code size}; back: the same, seen from behind. */
    private static BakedQuad pixelQuad(Vector3f[] v, float[] uv, ClientVox.Region region, int[] size, Direction d, boolean back, BakedColors tint, int emission) {
        long uv0 = pixelUV(uv, 0, region, size), uv1 = pixelUV(uv, 2, region, size);
        long uv2 = pixelUV(uv, 4, region, size), uv3 = pixelUV(uv, 6, region, size);
        BakedQuad.MaterialInfo info = new BakedQuad.MaterialInfo(region.sprite(), ChunkSectionLayer.CUTOUT, Sheets.cutoutBlockItemSheet(), -1, emission < 14, emission, true);
        return back
                ? new BakedQuad(v[3], v[2], v[1], v[0], uv3, uv2, uv1, uv0, d, info, BakedNormals.UNSPECIFIED, tint)
                : new BakedQuad(v[0], v[1], v[2], v[3], uv0, uv1, uv2, uv3, d, info, BakedNormals.UNSPECIFIED, tint);
    }

    private static long pixelUV(float[] uv, int offset, ClientVox.Region region, int[] size) {
        return UVPair.pack(region.u(uv[offset] / size[0]), region.v(uv[offset + 1] / size[1]));
    }

    // ---- quads ----------------------------------------------------------------------------------------------------

    /** One face of the unit cube showing (u0, v0)-(u1, v1) of {@code sprite} (0-1 of it): up is north, as on the map. */
    private static BakedQuad quad(Direction d, TextureAtlasSprite sprite, float u0, float v0, float u1, float v1, float lift) {
        // corners in Minecraft's own order (FaceInfo): top left, bottom left, bottom right, top right of the picture
        float[][] uv = {{u0, v0}, {u0, v1}, {u1, v1}, {u1, v0}};
        long[] packed = new long[4];
        for (int i = 0; i < 4; i++) packed[i] = UVPair.pack(sprite.getU(uv[i][0]), sprite.getV(uv[i][1]));
        BakedQuad.MaterialInfo info = new BakedQuad.MaterialInfo(sprite, ChunkSectionLayer.CUTOUT, Sheets.cutoutBlockItemSheet(), -1, true, 0);
        Vector3f[] v = lift == 0 ? BASE[d.ordinal()] : corners(d, lift);
        return new BakedQuad(v[0], v[1], v[2], v[3],
                packed[0], packed[1], packed[2], packed[3], d, info);
    }

    /** The quads of one block, by the face they lie on (Minecraft hides a face against a full neighbour). */
    private record Part(Map<Direction, List<BakedQuad>> quads, List<BakedQuad> inside, Material.Baked particle) implements BlockStateModelPart {
        @Override
        public List<BakedQuad> getQuads(Direction direction) {
            return direction == null ? inside : quads.getOrDefault(direction, List.of());
        }

        @Override
        public boolean useAmbientOcclusion() {
            return true;
        }

        @Override
        public Material.Baked particleMaterial() {
            return particle;
        }

        @Override
        public int materialFlags() {
            return 0;
        }
    }

    /** {@code "type": "bs2mc:tile"} in the block state file. */
    public record Unbaked(boolean standee) implements CustomUnbakedBlockStateModel {
        public static final MapCodec<Unbaked> MAP_CODEC = MapCodec.unit(new Unbaked(false));
        /** {@code "type": "bs2mc:standee"}. */
        public static final MapCodec<Unbaked> STANDEE_CODEC = MapCodec.unit(new Unbaked(true));

        @Override
        public BlockStateModel bake(ModelBaker baker) {
            return new TileModel(baker.materials().get(new Material(Identifier.withDefaultNamespace(standee ? "block/oak_leaves" : "block/stone")),
                    () -> "bs2mc:tile"), baker.materials().get(new Material(Identifier.withDefaultNamespace("block/blackstone")), () -> "bs2mc:tile"), standee);
        }

        @Override
        public void resolveDependencies(Resolver resolver) {}

        @Override
        public MapCodec<? extends CustomUnbakedBlockStateModel> codec() {
            return standee ? STANDEE_CODEC : MAP_CODEC;
        }
    }
}
