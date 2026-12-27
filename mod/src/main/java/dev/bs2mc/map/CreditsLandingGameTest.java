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
    static void run(GameTestHelper h, ServerPlayer reader) {
        var level = h.getLevel();
        var guest = PartyRejoinGameTest.guest(h);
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
            var pair = List.of(reader, guest);
            var center = guest.position();
            var seats = MapWorld.partySeats(level, library, 0, 0, 0, pair);
            h.assertTrue(seats.size() == 2 && seats.get(reader).x < center.x && seats.get(guest).x > center.x
                    && seats.get(reader).distanceTo(seats.get(guest)) > 2.0 / 3, "overlapping party at a doorway");
            seats = MapWorld.partySeats(level, library, 0, 0, 90, pair);
            h.assertTrue(seats.size() == 2 && seats.get(reader).z < center.z && seats.get(guest).z > center.z,
                    "sideways pair faces into each other");
            for (var pos : seats.values()) h.assertTrue(pos.distanceToSqr(center) < 0.25
                    && library.cellX((int) Math.floor(pos.x)) == 0 && library.cellY((int) Math.floor(pos.z)) == 0,
                    "spawned outside the destination or client landing radius");
            h.assertTrue(MapWorld.partySeats(level, credits, 14, 13, 0, pair).isEmpty(), "split an empty landing");
            var edge = feet.offset(-1, -1, 2);
            level.setBlock(edge, Blocks.AIR.defaultBlockState(), 2);
            level.setBlock(edge.north(), Blocks.AIR.defaultBlockState(), 2);
            h.assertTrue(MapWorld.partySeats(level, library, 0, 0, 0, pair).isEmpty(), "split onto a missing half tile");
            level.setBlock(edge, floor, 2);
            level.setBlock(edge.north(), floor, 2);
            PartyRejoinGameTest.run(h, reader, guest, credits, party);
        } finally {
            MapWorld.leave(guest);
            level.getServer().getPlayerList().remove(guest);
            old.forEach((b, state) -> level.setBlock(b, state, 2));
        }
    }
}
