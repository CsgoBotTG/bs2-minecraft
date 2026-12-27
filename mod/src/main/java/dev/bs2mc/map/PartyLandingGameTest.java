package dev.bs2mc.map;

import dev.bs2mc.story.StoryState;
import java.util.Arrays;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/** A second living player joins the first on a narrow landing, without a new transfer. */
final class PartyLandingGameTest {
    static void run(GameTestHelper h, ServerPlayer reader, ServerPlayer guest, Vec3 at, StoryState state) {
        var level = h.getLevel();
        var party = PartyPosition.TYPE.factory().create(level);
        int[] tops = new int[27 * 100];
        Arrays.fill(tops, (int) at.y - 1);
        var lift = new MapLayout(10, 0, (int) at.x - 27, (int) at.y, (int) at.z - 155,
                27, 100, new int[0], tops, new int[0], true);
        party.remember(lift, 13, 96, 0);
        state.setSw(10, true);
        int steps = state.steps();
        try {
            for (var p : List.of(reader, guest)) {
                p.snapTo(at.add(0, 1, -2), 0, 0);
                h.assertTrue(party.restore(p, level, List.of(lift), 0) && lift.cellY(p.getBlockZ()) == 77,
                        "failed to recover a passenger on the lower floor");
            }
            h.assertTrue(reader.position().equals(at) && !reader.getBoundingBox().intersects(guest.getBoundingBox()),
                    "second passenger landed inside the first after a lift restart");

            // One of the four blocks at the center of the ally's tile is part of a wall.
            var wall = BlockPos.containing(at);
            var old = level.getBlockState(wall);
            try {
                var street = new MapLayout(5, 0, (int) at.x - 27, (int) at.y, (int) at.z - 155,
                        27, 100, new int[0], tops, new int[0], true);
                party.remember(street, 13, 78, 0);
                level.setBlock(wall, Blocks.STONE.defaultBlockState(), 2);
                var aside = at.add(-0.5, 0, -0.5);
                reader.snapTo(aside, 0, 0);
                guest.snapTo(at.add(36, 0, 0), 0, 0);
                h.assertTrue(!MapWorld.hasStandingRoom(guest, level, at), "missing wall");
                h.assertTrue(party.restore(guest, level, List.of(street), 0) && reader.position().equals(aside)
                        && street.cellY(guest.getBlockZ()) == 77 && street.cellX(guest.getBlockX()) == 13
                        && !reader.getBoundingBox().intersects(guest.getBoundingBox())
                        && MapWorld.hasStandingRoom(guest, level, guest.position()), "late join inside the wall");
            } finally {
                level.setBlock(wall, old, 2);
            }
            h.assertTrue(state.steps() == steps, "party landing counted as a step");
        } finally {
            state.setSw(10, false);
        }
    }
}
