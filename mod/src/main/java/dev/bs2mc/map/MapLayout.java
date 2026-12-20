package dev.bs2mc.map;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.stream.IntStream;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

/**
 * A map of the game built in the world: which map, its tileset, where its north-west corner is (block x, the floor's
 * y, block z), its size in tiles and the three tile layers of every cell ({@code tiles[(x + y·w)·3 + z]}). The server
 * keeps these ({@link MapPlacements}) and tells clients, whose tile model ({@code client.TileModel}) finds by a
 * block's position which quarter of which tiles it shows. 1 tile = {@link #BLOCKS} × {@link #BLOCKS} blocks.
 * With {@code vox}: the map was built from {@link VoxMap} (the VR mod's scene cut into blocks); then {@code tiles} are
 * unused and the client draws each block from the map's .vox file instead.
 */
public record MapLayout(int mapId, int tilesetId, int ox, int oy, int oz, int width, int height, int[] tiles, int[] tops, int[] standees,
                        boolean vox) {
    public static final int BLOCKS = 2;
    /** In {@link #tops}: the cell has no column (a pit, nothing drawn). */
    public static final int NO_TOP = Integer.MIN_VALUE;

    public static final Codec<MapLayout> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.INT.fieldOf("map").forGetter(MapLayout::mapId),
            Codec.INT.fieldOf("tileset").forGetter(MapLayout::tilesetId),
            Codec.INT.fieldOf("x").forGetter(MapLayout::ox),
            Codec.INT.fieldOf("y").forGetter(MapLayout::oy),
            Codec.INT.fieldOf("z").forGetter(MapLayout::oz),
            Codec.INT.fieldOf("width").forGetter(MapLayout::width),
            Codec.INT.fieldOf("height").forGetter(MapLayout::height),
            Codec.INT_STREAM.xmap(IntStream::toArray, IntStream::of).fieldOf("tiles").forGetter(MapLayout::tiles),
            Codec.INT_STREAM.xmap(IntStream::toArray, IntStream::of).optionalFieldOf("tops", new int[0]).forGetter(MapLayout::tops),
            Codec.INT_STREAM.xmap(IntStream::toArray, IntStream::of).optionalFieldOf("standees", new int[0]).forGetter(MapLayout::standees),
            Codec.BOOL.optionalFieldOf("vox", false).forGetter(MapLayout::vox)
    ).apply(i, MapLayout::new));

    /**
     * To a client (MapLayoutPayload). A map built from its .vox needs no tiles there (its blocks know their looks), and
     * its column tops go as small numbers (height above the map's floor + 1, 0 for none): the whole game is hundreds
     * of maps, all sent to a player as they join.
     */
    public static final StreamCodec<RegistryFriendlyByteBuf, MapLayout> STREAM_CODEC = StreamCodec.of(
            (buf, m) -> {
                buf.writeVarInt(m.mapId); buf.writeVarInt(m.tilesetId);
                buf.writeInt(m.ox); buf.writeInt(m.oy); buf.writeInt(m.oz);
                buf.writeVarInt(m.width); buf.writeVarInt(m.height);
                buf.writeBoolean(m.vox);
                if (!m.vox) for (int t : m.tiles) buf.writeVarInt(t);
                buf.writeVarInt(m.tops.length);
                for (int t : m.tops) buf.writeVarInt(t == NO_TOP ? 0 : Math.max(0, t - m.oy + 1 + 1024));
                buf.writeVarInt(m.standees.length);
                for (int t : m.standees) buf.writeInt(t);
            },
            buf -> {
                int map = buf.readVarInt(), ts = buf.readVarInt();
                int x = buf.readInt(), y = buf.readInt(), z = buf.readInt();
                int w = buf.readVarInt(), h = buf.readVarInt();
                if (w <= 0 || h <= 0 || w > 1000 || h > 1000) throw new IllegalArgumentException("bad map size " + w + "x" + h);
                boolean vox = buf.readBoolean();
                int[] t = new int[vox ? 0 : w * h * 3];
                for (int k = 0; k < t.length; k++) t[k] = buf.readVarInt();
                int n = buf.readVarInt();
                if (n != 0 && n != w * h) throw new IllegalArgumentException("bad map tops " + n);
                int[] tops = new int[n];
                for (int k = 0; k < tops.length; k++) {
                    int v = buf.readVarInt();
                    tops[k] = v == 0 ? NO_TOP : v - 1 - 1024 + y;
                }
                int ns = buf.readVarInt();
                if (ns < 0 || ns > 1 << 20) throw new IllegalArgumentException("bad map standees " + ns);
                int[] st = new int[ns];
                for (int k = 0; k < ns; k++) st[k] = buf.readInt();
                return new MapLayout(map, ts, x, y, z, w, h, t, tops, st, vox);
            });

    /** Does block column (x, z) lie on this map? */
    public boolean covers(int x, int z) {
        return x >= ox && z >= oz && x < ox + width * BLOCKS && z < oz + height * BLOCKS;
    }

    /** Tile of layer {@code layer} (0-2) of the cell under block column (x, z). */
    public int tileAt(int x, int z, int layer) {
        int cx = Math.floorDiv(x - ox, BLOCKS), cy = Math.floorDiv(z - oz, BLOCKS);
        int k = (cx + cy * width) * 3 + layer;
        return k >= 0 && k < tiles.length ? tiles[k] : 0;            // (a client has no tiles of a .vox map)
    }

    /** Cell (column, row) of block column (x, z): {cx, cy}. */
    public int cellX(int x) {
        return Math.floorDiv(x - ox, BLOCKS);
    }

    public int cellY(int z) {
        return Math.floorDiv(z - oz, BLOCKS);
    }

    public boolean inside(int cx, int cy) {
        return cx >= 0 && cy >= 0 && cx < width && cy < height;
    }

    /** Tile of layer {@code layer} of cell (cx, cy), which must be {@link #inside}. */
    public int tile(int cx, int cy, int layer) {
        int k = (cx + cy * width) * 3 + layer;
        return k < tiles.length ? tiles[k] : 0;
    }

    /** The y of the top block of cell (cx, cy)'s column; {@link #NO_TOP} for none or off the map. */
    public int top(int cx, int cy) {
        if (!inside(cx, cy) || tops.length != width * height) return NO_TOP;
        int top = tops[cx + cy * width];
        // Ripon 34/e85-88. The same wall cap spans rows 22-27, but only its north lip
        // has a floor marker in .vox. Restore the landing and the next touch on old saves too.
        if (top == NO_TOP && vox && mapId == 34 && (cx == 38 || cx == 39) && (cy == 26 || cy == 27))
            return tops[cx + 22 * width];
        return top;
    }

    /**
     * The upright picture (a tree, a stump: B-E art stood up, as the VR mod's standees) standing on cell (cx, cy), as an
     * offset into {@link #standees}, or -1. There each is {cx, cy, y of its lowest block, alone (1: no neighbour in its
     * row - it also gets a plane across), n, then its n tiles from the foot up}.
     */
    public int standeeAt(int cx, int cy) {
        for (int k = 0; k + 4 < standees.length; k += 5 + standees[k + 4])
            if (standees[k] == cx && standees[k + 1] == cy) return k;
        return -1;
    }

    /** Which quarter of its cell block column (x, z) is (TilePieces' 0-3). */
    public int quarterAt(int x, int z) {
        return Math.floorMod(z - oz, BLOCKS) * 2 + Math.floorMod(x - ox, BLOCKS);
    }
}
