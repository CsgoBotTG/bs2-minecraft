package dev.bs2mc.map;

import dev.bs2mc.Bs2Mc;
import java.util.HashMap;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.NbtOps;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/** Rejoin a floorless credits map, then join the same party after 121/e1 returned it to 101. */
final class CreditsLandingGameTest {
    @SuppressWarnings("removal")
    static void run(GameTestHelper h, ServerPlayer reader) {
        var level = h.getLevel();
        var guest = h.makeMockServerPlayerInLevel();
        var old = new HashMap<BlockPos, BlockState>();
        try {
            var feet = h.absolutePos(new BlockPos(3, 3, 4));
            int x = feet.getX(), y = feet.getY(), z = feet.getZ();
            var at = new Vec3(x, y, z);
            for (var b : BlockPos.betweenClosed(feet.offset(-3, -1, -3), feet.offset(2, 1, 2))) {
                old.put(b.immutable(), level.getBlockState(b));
                level.setBlock(b, Blocks.AIR.defaultBlockState(), 2);
            }
            var credits = new MapLayout(121, 0, x - 29, y, z - 27, 30, 24,
                    new int[0], new int[0], new int[0], true);
            var library = new MapLayout(101, 0, x - 1, y, z + 1, 1, 1,
                    new int[0], new int[]{y - 1}, new int[0], true);
            var maps = List.of(credits, library);
            var party = PartyPosition.TYPE.factory().create(level);
            reader.snapTo(at.add(0, -20, 0), 0, 0);
            h.assertTrue(party.restore(reader, level, maps, 0) && reader.position().equals(at),
                    "lost the reader from an old save already falling below 121");
            var floor = level.getBlockState(feet.below());
            h.assertTrue(floor.is(Bs2Mc.SHUT.get()) && floor.getRenderShape() == RenderShape.INVISIBLE
                    && MapWorld.hasStandingRoom(reader, level, at), "credits support is missing or visible");

            var codec = PartyPosition.TYPE.codecFactory().create(level);
            party = codec.parse(NbtOps.INSTANCE, codec.encodeStart(NbtOps.INSTANCE, party).getOrThrow()).getOrThrow();
            guest.snapTo(at.add(36, 0, 0), 0, 0);
            h.assertTrue(party.restore(guest, level, maps, 0) && guest.position().equals(at)
                    && MapWorld.hasStandingRoom(guest, level, at.add(1.5, 0, 1.5)), "guest missed the credits");
            party.remember(library, 0, 0, 0);
            h.assertTrue(party.restore(guest, level, maps, 0) && guest.position().equals(at.add(0, 0, 2)),
                    "the old credits landing overrode the return to 101");
        } finally {
            MapWorld.leave(guest);
            level.getServer().getPlayerList().remove(guest);
            old.forEach((b, state) -> level.setBlock(b, state, 2));
        }
    }
}
