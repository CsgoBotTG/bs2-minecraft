package dev.bs2mc.map;

/**
 * Where on its sheet a quarter of a tile is (the VR mod's tiles.js TileDrawer, after VX Ace's Tilemap). The mod builds
 * 1 tile = 2×2 blocks, so a block shows one quarter of each tile of its cell: a 16×16 piece. An autotile (water,
 * ground, walls, roofs) is put together from four such pieces chosen by its shape; any other tile is cut in four.
 * Quarters: 0 top left, 1 top right, 2 bottom left, 3 bottom right (as in the picture: up is north).
 */
public final class TilePieces {
    // tile id ranges (tiles.js TILE)
    public static final int B = 0, A5 = 1536, A1 = 2048, A2 = 2816, A3 = 4352, A4 = 5888, MAX = 8192;
    /** The sheets in a tileset's list: A1 A2 A3 A4 A5 B C D E. */
    public static final int SHEET_A1 = 0, SHEET_A2 = 1, SHEET_A3 = 2, SHEET_A4 = 3, SHEET_A5 = 4, SHEET_B = 5;

    private static final int[][][] FLOOR = {
        {{2,4},{1,4},{2,3},{1,3}},{{2,0},{1,4},{2,3},{1,3}},{{2,4},{3,0},{2,3},{1,3}},{{2,0},{3,0},{2,3},{1,3}},
        {{2,4},{1,4},{2,3},{3,1}},{{2,0},{1,4},{2,3},{3,1}},{{2,4},{3,0},{2,3},{3,1}},{{2,0},{3,0},{2,3},{3,1}},
        {{2,4},{1,4},{2,1},{1,3}},{{2,0},{1,4},{2,1},{1,3}},{{2,4},{3,0},{2,1},{1,3}},{{2,0},{3,0},{2,1},{1,3}},
        {{2,4},{1,4},{2,1},{3,1}},{{2,0},{1,4},{2,1},{3,1}},{{2,4},{3,0},{2,1},{3,1}},{{2,0},{3,0},{2,1},{3,1}},
        {{0,4},{1,4},{0,3},{1,3}},{{0,4},{3,0},{0,3},{1,3}},{{0,4},{1,4},{0,3},{3,1}},{{0,4},{3,0},{0,3},{3,1}},
        {{2,2},{1,2},{2,3},{1,3}},{{2,2},{1,2},{2,3},{3,1}},{{2,2},{1,2},{2,1},{1,3}},{{2,2},{1,2},{2,1},{3,1}},
        {{2,4},{3,4},{2,3},{3,3}},{{2,4},{3,4},{2,1},{3,3}},{{2,0},{3,4},{2,3},{3,3}},{{2,0},{3,4},{2,1},{3,3}},
        {{2,4},{1,4},{2,5},{1,5}},{{2,0},{1,4},{2,5},{1,5}},{{2,4},{3,0},{2,5},{1,5}},{{2,0},{3,0},{2,5},{1,5}},
        {{0,4},{3,4},{0,3},{3,3}},{{2,2},{1,2},{2,5},{1,5}},{{0,2},{1,2},{0,3},{1,3}},{{0,2},{1,2},{0,3},{3,1}},
        {{2,2},{3,2},{2,3},{3,3}},{{2,2},{3,2},{2,1},{3,3}},{{2,4},{3,4},{2,5},{3,5}},{{2,0},{3,4},{2,5},{3,5}},
        {{0,4},{1,4},{0,5},{1,5}},{{0,4},{3,0},{0,5},{1,5}},{{0,2},{3,2},{0,3},{3,3}},{{0,2},{1,2},{0,5},{1,5}},
        {{0,4},{3,4},{0,5},{3,5}},{{2,2},{3,2},{2,5},{3,5}},{{0,2},{3,2},{0,5},{3,5}},{{0,0},{1,0},{0,1},{1,1}},
    };
    private static final int[][][] WALL = {
        {{2,2},{1,2},{2,1},{1,1}},{{0,2},{1,2},{0,1},{1,1}},{{2,0},{1,0},{2,1},{1,1}},{{0,0},{1,0},{0,1},{1,1}},
        {{2,2},{3,2},{2,1},{3,1}},{{0,2},{3,2},{0,1},{3,1}},{{2,0},{3,0},{2,1},{3,1}},{{0,0},{3,0},{0,1},{3,1}},
        {{2,2},{1,2},{2,3},{1,3}},{{0,2},{1,2},{0,3},{1,3}},{{2,0},{1,0},{2,3},{1,3}},{{0,0},{1,0},{0,3},{1,3}},
        {{2,2},{3,2},{2,3},{3,3}},{{0,2},{3,2},{0,3},{3,3}},{{2,0},{3,0},{2,3},{3,3}},{{0,0},{3,0},{0,3},{3,3}},
    };
    private static final int[][][] WATERFALL = {
        {{2,0},{1,0},{2,1},{1,1}},{{0,0},{1,0},{0,1},{1,1}},{{2,0},{3,0},{2,1},{3,1}},{{0,0},{3,0},{0,1},{3,1}},
    };

    private TilePieces() {}

    public static boolean visible(int id) {
        return id > 0 && id < MAX;
    }

    /**
     * The piece of quarter {@code q} of tile {@code id}: its sheet (0-8, -1 for none) and, in {@code out}, the piece's
     * left and top on that sheet in pixels; the piece is 16×16. Water shows its first frame.
     */
    public static int piece(int id, int q, int[] out) {
        if (!visible(id)) return -1;
        if (id < A1) {                                   // B-E and A5: a plain tile, cut in four
            int sheet = id >= A5 ? SHEET_A5 : SHEET_B + id / 256;
            int local = id >= A5 ? id - A5 : id;
            int sx = ((local / 128) % 2 * 8 + local % 8) * 32;
            int sy = ((local % 256) / 8 % 16) * 32;
            out[0] = sx + (q % 2) * 16;
            out[1] = sy + (q / 2) * 16;
            return sheet;
        }
        int kind = (id - A1) / 48, shape = (id - A1) % 48;
        int tx = kind % 8, ty = kind / 8;
        int bx = 0, by = 0, sheet;
        int[][][] table = FLOOR;
        if (id < A2) {                                   // A1: water (frame 0)
            sheet = SHEET_A1;
            if (kind == 0) { bx = 0; by = 0; }
            else if (kind == 1) { bx = 0; by = 3; }
            else if (kind == 2) { bx = 6; by = 0; }
            else if (kind == 3) { bx = 6; by = 3; }
            else {
                bx = tx / 4 * 8;
                by = ty * 6 + tx / 2 % 2 * 3;
                if (kind % 2 != 0) { bx += 6; table = WATERFALL; }
            }
        } else if (id < A3) {                            // A2: ground
            sheet = SHEET_A2; bx = tx * 2; by = (ty - 2) * 3;
        } else if (id < A4) {                            // A3: roofs and house walls
            sheet = SHEET_A3; bx = tx * 2; by = (ty - 6) * 2; table = WALL;
        } else {                                         // A4: wall tops and wall sides
            sheet = SHEET_A4; bx = tx * 2; by = (int) Math.floor((ty - 10) * 2.5 + (ty % 2 == 1 ? 0.5 : 0));
            if (ty % 2 == 1) table = WALL;
        }
        if (shape >= table.length) return -1;
        int[] p = table[shape][q];
        out[0] = (bx * 2 + p[0]) * 16;
        out[1] = (by * 2 + p[1]) * 16;
        return sheet;
    }
}
