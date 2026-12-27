package dev.bs2mc.map;

import dev.bs2mc.Bs2Mc;
import dev.bs2mc.block.StandeeBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/** A single in-progress map in Wonderland. No chunks or server objects are held across ticks.
 * Only the server thread writes the world. The layout is published after the last column. */
final class VoxPlacement {
    final VoxMap map;
    final MapBuilder.BuildData data;
    private final VoxColumns columns;
    private final int ox, oy, oz, minX, minZ, stride;
    private final boolean[] occupied;
    private final BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
    private final BlockState tile = Bs2Mc.TILE.get().defaultBlockState();
    private final BlockState standee = Bs2Mc.STANDEE.get().defaultBlockState();
    private final BlockState solidStandee = standee.setValue(StandeeBlock.SOLID, true);
    private final BlockState barrier = Bs2Mc.SHUT.get().defaultBlockState();
    private final BlockState air = Blocks.AIR.defaultBlockState();
    private int placed;
    private final long chunks;
    private long working, longest;
    private int passes;
    private boolean complete;

    boolean complete() { return complete; }

    VoxPlacement(ServerLevel level, BlockPos corner, VoxMap map, MapBuilder.BuildData data) {
        this.map = map;
        this.data = data;
        ox = corner.getX();
        oy = corner.getY();
        oz = corner.getZ();
        long started = System.nanoTime();
        minX = ox>>4;
        minZ = oz>>4;
        int maxX = (ox+map.sx-1)>>4, maxZ = (oz+map.sz-1)>>4;
        stride = maxX-minX+1;
        occupied = new boolean[stride*(maxZ-minZ+1)];
        // Snapshot before any writes. A partially built map reloaded from disk still clears stale blocks.
        for (int z=minZ; z<=maxZ; z++) for (int x=minX; x<=maxX; x++)
            occupied[(z-minZ)*stride+x-minX] = level.getChunk(x,z).getHighestFilledSectionIndex() >= 0;
        chunks = System.nanoTime()-started;
        columns = new VoxColumns(map);
    }

    /** Finish immediately on direct entry, otherwise yield between groups of columns. */
    boolean advance(ServerLevel level, boolean immediate) {
        long start = System.nanoTime();
        VoxColumns.Visitor write = (x,z,base) -> place(level,x,z,base);
        do {
            complete = columns.advance(64, write);
        } while (!complete && (immediate || System.nanoTime()-start < 3_000_000L));
        long elapsed = System.nanoTime()-start;
        passes++;
        working += elapsed;
        longest = Math.max(longest,elapsed);
        return complete;
    }

    private void place(ServerLevel level, int x, int z, int base) {
        int bx=ox+x, bz=oz+z;
        boolean old = occupied[((bz>>4)-minZ)*stride+(bx>>4)-minX];
        boolean shut = data.blocked()[(z/MapLayout.BLOCKS)*map.width+x/MapLayout.BLOCKS];
        long remaining = columns.column(x,z,shut,old);
        while (remaining!=0) {
            int y = base+Long.numberOfTrailingZeros(remaining);
            long bit=Long.lowestOneBit(remaining);
            remaining &= remaining-1;
            BlockState want;
            if ((columns.tiles & bit)!=0) want=tile;
            else {
                boolean closed = (columns.barriers & bit)!=0;
                if ((columns.scenery & bit)!=0) {
                    want = closed ? solidStandee : standee;
                    if (columns.lit(x,y,z)) want = want.setValue(StandeeBlock.LIT, true);
                } else want = closed ? barrier : air;
            }
            pos.set(bx,oy+y,bz);
            if (old) {
                var existing = level.getBlockState(pos);
                if (existing == want || existing == barrier && want == air && columns.creditsSupport(x, y, z)) continue;
            }
            level.setBlock(pos,want,Block.UPDATE_CLIENTS | Block.UPDATE_SKIP_ALL_SIDEEFFECTS);
            if (want!=air) placed++;
        }
    }

    void log(int mapId) {
        com.mojang.logging.LogUtils.getLogger().info(
                "BS2: map {} built from its .vox: {} blocks ({} ms chunks, {} ms blocks), {} passes, longest {} ms",
                mapId, placed, chunks/1_000_000, working/1_000_000, passes, longest/1_000_000);
    }
}
