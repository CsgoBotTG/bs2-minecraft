package dev.bs2mc.map;

import dev.bs2mc.story.EventMotion;
import dev.bs2mc.story.StoryRunner;
import dev.bs2mc.story.StoryState;
import java.util.Arrays;
import java.util.HashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/** Real event pages and region calls, with several movement packets condensed into one server tick. */
public final class CellPathGameTest {
    @SuppressWarnings("removal")
    public static void run(GameTestHelper h) {
        var p = h.makeMockServerPlayerInLevel();
        var state = StoryState.get(h.getLevel().getServer());
        boolean seen = state.sw(225), open = state.sw(84);
        var old = new HashMap<BlockPos, BlockState>();
        try {
            for (var b : BlockPos.betweenClosed(new BlockPos(1, 2, 0), new BlockPos(4, 5, 7))) {
                old.put(b.immutable(), h.getBlockState(b));
                h.setBlock(b, b.getY() == 2 ? Blocks.STONE : Blocks.AIR);
            }
            state.setSw(225, false);
            Vec3 start = h.absoluteVec(new Vec3(3, 3, 6));
            var ward = layout(66, 57, 12, start);
            var finish = start.add(0, 0, -4.69);
            state.setSw(84, false);
            begin(p, ward, start);
            p.snapTo(finish, 180, 0);
            MapWorld.advance(p, ward);
            h.assertFalse(StoryRunner.busy(), "ignored e46's switch condition");

            state.setSw(84, true);
            begin(p, ward, start);
            p.snapTo(finish, 180, 0);
            MapWorld.advance(p, ward);
            h.assertTrue(StoryRunner.busy() && ward.cellY(p.getBlockZ()) == 11, "skipped the laugh at 66/e46");

            begin(p, ward, start);
            MapWorld.discontinuity(p);
            p.snapTo(finish, 180, 0);
            MapWorld.advance(p, ward);
            h.assertFalse(StoryRunner.busy(), "invented a touch during a short command teleport");

            begin(p, ward, start);
            h.setBlock(new BlockPos(3, 3, 4), Blocks.STONE);
            p.snapTo(finish, 180, 0);
            MapWorld.advance(p, ward);
            h.assertFalse(StoryRunner.busy(), "saw a floor switch through a wall");

            for (int z = 3; z <= 7; z++) {
                for (int x = 1; x <= 4; x++) {
                    h.setBlock(new BlockPos(x, 2, z), Blocks.AIR);
                    h.setBlock(new BlockPos(x, 3, z), Blocks.AIR);
                }
            }
            var edge = h.absoluteVec(new Vec3(3, 3, 2));
            var sewer = layout(56, 23, 72, edge);
            Arrays.fill(sewer.tops(), 73 * sewer.width(), sewer.tops().length, MapLayout.NO_TOP);
            for (double drop : new double[]{0.54, 13.0}) {
                begin(p, sewer, edge);
                p.snapTo(edge.add(0, -drop, 4.69), 0, 0);
                p.setDeltaMovement(0, -1, 0);
                MapWorld.advance(p, sewer);
                h.assertTrue(StoryRunner.busy() && sewer.cellY(p.getBlockZ()) == 73 && p.getY() == edge.y,
                        "rescue or momentum bypassed R8 at drop " + drop);
            }
            begin(p, sewer, edge.add(0, 0, 2));
            MapWorld.advance(p, sewer);
            h.assertFalse(StoryRunner.busy(), "arrival fired the drop a second time");
        } finally {
            StoryRunner.reset();
            EventMotion.unlockAll();
            state.setSw(225, seen);
            state.setSw(84, open);
            MapWorld.leave(p);
            h.getLevel().getServer().getPlayerList().remove(p);
            old.forEach(h::setBlock);
        }
        h.succeed();
    }

    private static void begin(ServerPlayer p, MapLayout m, Vec3 pos) {
        StoryRunner.reset();
        EventMotion.unlockAll();
        p.snapTo(pos, 0, 0);
        p.setDeltaMovement(Vec3.ZERO);
        p.setOnGround(false);
        MapWorld.arrived(p, m, m.cellX(p.getBlockX()), m.cellY(p.getBlockZ()));
    }

    private static MapLayout layout(int map, int x, int y, Vec3 at) {
        int w = x + 5, h = y + 5;
        int[] tops = new int[w * h];
        Arrays.fill(tops, (int) at.y - 1);
        return new MapLayout(map, 1, (int) at.x - 2 * x - 1, (int) at.y, (int) at.z - 2 * y - 1,
                w, h, new int[0], tops, new int[0], true);
    }
}
