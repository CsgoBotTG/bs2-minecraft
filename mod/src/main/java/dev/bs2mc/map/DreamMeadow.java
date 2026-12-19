package dev.bs2mc.map;

import dev.bs2mc.Bs2Mc;
import dev.bs2mc.story.StoryData;
import java.io.IOException;
import java.util.Arrays;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/**
 * The same clearing before and during the collapse (110/e9, 97/e2, 98/e2, 99/e2).
 * The two ground layers come straight from the player's RPG Maker maps. The upper layer is a single
 * 8 by 11 tile illustration of a tree, not 88 separate vertical objects. Build it in the round.
 */
public final class DreamMeadow {
    public static final int TILESET = 17;
    public static final int TREE_SHEET = 6;  // C, 川辺
    static final int WIDTH = 30, HEIGHT = 24;
    private static final int STEP = MapLayout.BLOCKS;

    private DreamMeadow() {}

    public static final int SHAFT_X = 15, SHAFT_Z = 9;

    // Close the north gap between the two runs of region 10, including a diagonal jump.
    public static boolean northLip(int id, int x, int z) {
        return id == 97 && z == 9 && x >= 14 && x <= 17;
    }

    public static boolean behindTree(int id, int x, int z) {
        return id == 99 && Math.abs(x - SHAFT_X) <= 1 && Math.abs(z - SHAFT_Z) <= 1;
    }

    // At 99/e2 open a shaft below the last safe cell. Invisible support keeps the party
    // together across a save, disconnect or an interrupted cutscene. Only touch our own floor.
    public static void collapse(ServerLevel level, boolean open) {
        BlockPos center = MapWorld.corner(99).offset(SHAFT_X * STEP + 1, 0, SHAFT_Z * STEP + 1);
        var floor = Bs2Mc.TILE.get();
        var support = Bs2Mc.SHUT.get();
        for (int dx = -4; dx < 4; dx++) for (int dz = -4; dz < 4; dz++) {
            if (Math.hypot(dx + 0.5, dz + 0.5) > 4) continue;
            for (int depth = 1; depth <= MapBuilder.GROUND + 1; depth++) {
                var pos = center.offset(dx, -depth, dz);
                if (level.getBlockState(pos).getBlock() == (open ? floor : support))
                    level.setBlock(pos, (open ? support : floor).defaultBlockState(), Block.UPDATE_CLIENTS);
            }
        }
    }

    public static boolean isMeadow(int id) {
        return id == 110 || id == 97 || id == 98 || id == 99;
    }

    static MapLayout layout(int id, BlockPos corner, StoryData.Passage map) throws IOException {
        if (map == null || map.tileset().id() != TILESET || map.width() != WIDTH || map.height() != HEIGHT)
            throw new IOException("Missing or incompatible meadow in game data: Map" + id);
        int[] tiles = new int[WIDTH * HEIGHT * 3], tops = new int[WIDTH * HEIGHT];
        Arrays.fill(tops, corner.getY() - 1);
        for (int z = 0; z < HEIGHT; z++) for (int x = 0; x < WIDTH; x++) {
            int k = (z * WIDTH + x) * 3;
            tiles[k] = map.data().get(x, z, 0);
            tiles[k + 1] = map.data().get(x, z, 1);
        }
        return new MapLayout(id, TILESET, corner.getX(), corner.getY(), corner.getZ(), WIDTH, HEIGHT,
                tiles, tops, new int[0], false);
    }

    // The hero and Alice start under the tree, inside its original impassable footprint.
    // 110/e8 moves Alice in place, then 110/e9 moves the hero one cell south.
    static boolean blocked(StoryData.Passage map, int x, int z) {
        if (z == 12 && (x == 15 || x == 16)) return false;
        return !map.passable(x, z, 2) && !map.passable(x, z, 4)
                && !map.passable(x, z, 6) && !map.passable(x, z, 8);
    }

    static MapLayout build(ServerLevel level, int id, BlockPos corner) throws IOException {
        StoryData.Passage map = StoryData.passage(id);
        MapLayout layout = layout(id, corner, map);
        BlockState tile = Bs2Mc.TILE.get().defaultBlockState(), barrier = Bs2Mc.SHUT.get().defaultBlockState();
        BlockState air = Blocks.AIR.defaultBlockState();
        var pos = new BlockPos.MutableBlockPos();
        for (int z = 0; z < HEIGHT * STEP; z++) for (int x = 0; x < WIDTH * STEP; x++) {
            boolean closed = blocked(map, x / STEP, z / STEP);
            // Also clear the old imported geometry on the first visit from an earlier save.
            for (int y = -1 - MapBuilder.GROUND; y <= 22; y++) {
                pos.set(corner.getX() + x, corner.getY() + y, corner.getZ() + z);
                BlockState state = y < 0 || treePatch(x, y, z) >= 0 ? tile
                        : closed && y < MapBuilder.SHUT ? barrier : air;
                if (level.getBlockState(pos) != state)
                    level.setBlock(pos, state, Block.UPDATE_CLIENTS | Block.UPDATE_SKIP_ALL_SIDEEFFECTS);
            }
        }
        return layout;
    }

    /** Opaque 16px patches on sheet C (16 columns in the original illustration). Both construction and
     * rendering use these local block coordinates. No transparent edges of the drawing wrap around a cube. */
    public static int treePatch(int x, int y, int z) {
        if (x < 24 || x > 39 || z < 15 || z > 30 || y < 0 || y > 21) return -1;

        // Flared roots, a tapering trunk, a low fork to the west and a bough above Alice.
        boolean wood = (z == 22 || z == 23) && (
                (y <= 1 && x >= 28 && x <= 33)
                || (y <= 4 && x >= 29 && x <= 32)
                || (y <= 11 && x >= 30 && x <= 31)
                || (x >= 26 && x <= 30 && y >= 4 && y <= 9 && x + y >= 33 && x + y <= 35)
                || (x >= 31 && x <= 35 && y >= 5 && y <= 10 && y - x >= -27 && y - x <= -25));
        if (wood || (x == 29 && z == 24 && y <= 1) || (x == 28 && z == 24 && y == 0))
            return (15 + (3 - y % 4)) * 16 + (x <= 30 ? 6 : 7);

        // A pear-shaped crown with overlapping skirts and asymmetric lower tufts.
        if (y < 6 || !(lobe(x, y, z, 31,16,22, 5,6,5)
                || lobe(x, y, z, 31,12,23, 7,5,7)
                || lobe(x, y, z, 27,11,21, 4,4,5)
                || lobe(x, y, z, 36,11,23, 4,4,4)
                || lobe(x, y, z, 32,10,18, 4,3,4)
                || lobe(x, y, z, 29,10,27, 4,3,4)
                || lobe(x, y, z, 26,8,23, 3,3,3)
                || lobe(x, y, z, 35,9,26, 3,3,3))) return -1;

        // Light on the upper left and shade below the crown, as on the original sheet.
        int sun = y * 2 - x + 7;
        if (sun >= 5) return (6 + y % 3) * 16 + 2 + ((x + z) & 1);
        if (sun >= -3) return (6 + y % 4) * 16 + 8 + ((x + z) & 1);
        return (11 + y % 2) * 16 + 3 + (x + z) % 5;
    }

    private static boolean lobe(int x, int y, int z, int cx, int cy, int cz, int rx, int ry, int rz) {
        double dx = (x - cx) / (double) rx, dy = (y - cy) / (double) ry, dz = (z - cz) / (double) rz;
        return dx * dx + dy * dy + dz * dz < 1;
    }
}
