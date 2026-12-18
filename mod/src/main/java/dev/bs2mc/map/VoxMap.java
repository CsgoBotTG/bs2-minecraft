package dev.bs2mc.map;

import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.GZIPInputStream;

/**
 * A map of the game as blocks, cut from the VR mod's own 3D scene by tools/voxelize-map.mjs ({@code MapNNN.vox}, made
 * on the player's computer from their copy of the game). Block coordinates are relative to the map's corner: x east
 * 0..sx, z south 0..sz, y from {@link #y0} up (y 0 is the first block above the floor of height 0).
 * <ul>
 *   <li>which blocks are solid (runs per column);</li>
 *   <li>the faces of the solid blocks open to the air, each with up to three layers of the VR mod's texture atlas
 *       ({@code MapNNN_vox0.png} static, {@code _vox1.png} the animated tiles' first frame): 4 corners' pixels;</li>
 *   <li>free quads (pictures, grilles, wall art off the block grid), each kept by one block;</li>
 *   <li>per cell of the game's map, the y of the block one stands on (arrivals, exits).</li>
 * </ul>
 */
public final class VoxMap {
    public static final int NO_TOP = Integer.MIN_VALUE;
    public static final int VERSION = 2;

    public final int mapId, width, height, sx, sy, sz, y0;
    public final String[] sprites;             // the pictures, as textures/block/vox/<name>.png of the generated pack
    public final int[][] spriteSize;           // [sprite] = {w, h} in pixels (of one frame)
    public final int[] tops;                   // per cell (x + y·width): block y one stands on, or NO_TOP
    private final short[][] runs;              // per column (x + z·sx): from, to, from, to...
    public final List<Face> faces;
    public final List<Free> free;

    /** One layer of a face: sprite, and u, v (its pixels) of the face's 4 corners in Minecraft's order (FaceInfo). */
    public record Layer(int sprite, float[] uv) {}

    /** The face of block (x, y, z) toward direction {@code dir} (Direction ordinal), lowest layer first. */
    public record Face(int x, int y, int z, int dir, Layer[] layers) {}

    /** A free quad kept by block (x, y, z): its corners relative to that block (blocks), their pixels, its normal. */
    public record Free(int x, int y, int z, int sprite, boolean bothSides, boolean lit, boolean diffuser, float[] pos, float[] uv, float[] normal) {}

    private VoxMap(int mapId, int width, int height, int sx, int sy, int sz, int y0, String[] sprites, int[][] spriteSize, int[] tops,
                   short[][] runs, List<Face> faces, List<Free> free) {
        this.mapId = mapId; this.width = width; this.height = height;
        this.sx = sx; this.sy = sy; this.sz = sz; this.y0 = y0;
        this.sprites = sprites; this.spriteSize = spriteSize; this.tops = tops; this.runs = runs; this.faces = faces; this.free = free;
    }

    public static Path fileOf(Path dir, int mapId) {
        return dir.resolve(String.format("Map%03d.vox", mapId));
    }

    /** The map's own picture k (2: the events' pictures, 3: the parallax floor), beside its .vox. */
    public static Path pictureOf(Path dir, int mapId, int k) {
        return dir.resolve(String.format("Map%03d_vox%d.png", mapId, k));
    }

    /** The tiles of every voxelized map, one picture each (named by their pixels: shared by the maps). */
    public static Path tilesOf(Path dir) {
        return dir.resolve("tiles");
    }

    private record Header(int mapId, int width, int height, int sx, int sy, int sz, int y0) {}

    private static Header header(DataInputStream in, Path file) throws IOException {
        if (!"BS2V".equals(new String(in.readNBytes(4), java.nio.charset.StandardCharsets.US_ASCII)))
            throw new IOException("not a .vox file: " + file);
        int version = in.readInt();
        if (version != VERSION) throw new IOException("unknown .vox version " + version + " (voxelize the map again): " + file);
        int mapId = in.readInt(), w = in.readInt(), h = in.readInt();
        int sx = in.readInt(), sy = in.readInt(), sz = in.readInt(), y0 = in.readInt();
        if (w <= 0 || h <= 0 || w > 1000 || h > 1000 || sx != w * 2 || sz != h * 2 || sy <= 0 || sy > 4096)
            throw new IOException("bad .vox size in " + file);
        return new Header(mapId, w, h, sx, sy, sz, y0);
    }

    /** Chunk preloading needs only the bounds, even if a companion JSON is missing. */
    static int[] dimensions(Path file) throws IOException {
        try (InputStream raw = Files.newInputStream(file); var in = new DataInputStream(new GZIPInputStream(raw))) {
            Header h = header(in, file);
            return new int[]{h.width, h.height};
        }
    }

    /** Just the names of the pictures map file {@code file} draws with (its header: quick). */
    public static String[] spriteNames(Path file) throws IOException {
        try (InputStream raw = Files.newInputStream(file); DataInputStream in = new DataInputStream(new GZIPInputStream(raw, 1 << 16))) {
            header(in, file);
            int ns = in.readInt();
            if (ns < 0 || ns > 65535) throw new IOException("bad .vox sprites in " + file);
            String[] names = new String[ns];
            for (int k = 0; k < ns; k++) {
                names[k] = new String(in.readNBytes(in.readUnsignedShort()), java.nio.charset.StandardCharsets.UTF_8);
                in.skipNBytes(8);
            }
            return names;
        }
    }

    public static VoxMap load(Path file) throws IOException {
        try (InputStream raw = Files.newInputStream(file); DataInputStream in = new DataInputStream(new GZIPInputStream(raw, 1 << 16))) {
            Header header = header(in, file);
            int mapId = header.mapId, w = header.width, h = header.height;
            int sx = header.sx, sy = header.sy, sz = header.sz, y0 = header.y0;
            int ns = in.readInt();
            if (ns < 0 || ns > 65535) throw new IOException("bad .vox sprites in " + file);
            String[] sprites = new String[ns];
            int[][] spriteSize = new int[ns][];
            for (int k = 0; k < ns; k++) {
                sprites[k] = new String(in.readNBytes(in.readUnsignedShort()), java.nio.charset.StandardCharsets.UTF_8);
                if (!sprites[k].matches("[a-z0-9_/]+")) throw new IOException("bad .vox sprite name in " + file);
                spriteSize[k] = new int[] {in.readInt(), in.readInt()};
            }
            int[] tops = new int[w * h];
            for (int i = 0; i < tops.length; i++) tops[i] = in.readInt();
            short[][] runs = new short[sx * sz][];
            for (int i = 0; i < runs.length; i++) {
                int n = in.readShort();
                short[] r = new short[n * 2];
                for (int k = 0; k < r.length; k++) r[k] = in.readShort();
                runs[i] = r;
            }
            int nf = in.readInt();
            List<Face> faces = new ArrayList<>(nf);
            for (int i = 0; i < nf; i++) {
                int x = in.readShort(), y = in.readShort(), z = in.readShort(), d = in.readUnsignedByte(), nl = in.readUnsignedByte();
                Layer[] layers = new Layer[nl];
                for (int l = 0; l < nl; l++) {
                    int a = in.readUnsignedShort();
                    float[] uv = new float[8];
                    for (int k = 0; k < 8; k++) uv[k] = in.readFloat();
                    layers[l] = new Layer(a, uv);
                }
                faces.add(new Face(x, y, z, d, layers));
            }
            int nq = in.readInt();
            List<Free> free = new ArrayList<>(nq);
            for (int i = 0; i < nq; i++) {
                int x = in.readShort(), y = in.readShort(), z = in.readShort(), a = in.readUnsignedShort(), flags = in.readUnsignedByte();
                float[] pos = new float[12], uv = new float[8], n = new float[3];
                for (int k = 0; k < 4; k++) {
                    pos[k * 3] = in.readFloat(); pos[k * 3 + 1] = in.readFloat(); pos[k * 3 + 2] = in.readFloat();
                    uv[k * 2] = in.readFloat(); uv[k * 2 + 1] = in.readFloat();
                }
                for (int k = 0; k < 3; k++) n[k] = in.readFloat();
                free.add(new Free(x, y, z, a, (flags & 1) != 0, (flags & 2) != 0, (flags & 4) != 0, pos, uv, n));
            }
            return new VoxMap(mapId, w, h, sx, sy, sz, y0, sprites, spriteSize, tops, runs, faces, free);
        }
    }

    public boolean isSolid(int x, int y, int z) {
        if (x < 0 || z < 0 || x >= sx || z >= sz) return false;
        short[] r = runs[x + z * sx];
        for (int k = 0; k + 1 < r.length; k += 2) if (y >= r[k] && y < r[k + 1]) return true;
        return false;
    }

    /** The solid runs of column (x, z): from, to (exclusive), from, to... */
    public short[] runs(int x, int z) {
        return runs[x + z * sx];
    }

    /** Block y one stands on at cell (cx, cy) (relative), or NO_TOP. */
    public int top(int cx, int cy) {
        return cx < 0 || cy < 0 || cx >= width || cy >= height ? NO_TOP : tops[cx + cy * width];
    }

    /** A block's packed key (relative coordinates). */
    public static long key(int x, int y, int z) {
        return ((long) (x & 0xFFFF) << 32) | ((long) (z & 0xFFFF) << 16) | (y & 0xFFFF);
    }

    /** What block (x, y, z) shows: its open faces and the free quads it keeps. */
    public record Look(Face[] faces, List<Free> free) {}

    private volatile Map<Long, Look> looks;

    /** Every block that shows something, by {@link #key}. Built once, on first use. */
    public Map<Long, Look> looks() {
        Map<Long, Look> l = looks;
        if (l != null) return l;
        synchronized (this) {
            if (looks != null) return looks;
            Map<Long, Look> m = new HashMap<>();
            for (Face f : faces) m.computeIfAbsent(key(f.x(), f.y(), f.z()), k -> new Look(new Face[6], new ArrayList<>())).faces()[f.dir()] = f;
            for (Free q : free) m.computeIfAbsent(key(q.x(), q.y(), q.z()), k -> new Look(new Face[6], new ArrayList<>())).free().add(q);
            looks = m;
            return m;
        }
    }
}
