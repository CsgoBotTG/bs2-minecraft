package dev.bs2mc.map;

import dev.bs2mc.Bs2Mc;
import dev.bs2mc.story.StoryRunner;
import dev.bs2mc.story.StoryState;
import dev.bs2mc.story.Walk2Scene5A;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.gametest.framework.FunctionGameTestInstance;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestData;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;
import net.neoforged.neoforge.registries.RegisterEvent;

@EventBusSubscriber(modid = Bs2Mc.MODID)
public final class Walk2Path5AGameTest {
    private static final Identifier ID = Identifier.fromNamespaceAndPath(Bs2Mc.MODID, "walk2_path_5a");

    @SubscribeEvent
    public static void functions(RegisterEvent event) {
        event.register(Registries.TEST_FUNCTION, ID, () -> Walk2Path5AGameTest::run);
    }

    @SubscribeEvent
    public static void register(RegisterGameTestsEvent event) {
        event.registerTest(ID, new FunctionGameTestInstance(ResourceKey.create(Registries.TEST_FUNCTION, ID),
                new TestData<>(event.registerEnvironment(ID), Identifier.withDefaultNamespace("empty"), 40, 0, true)));
    }

    @SuppressWarnings("removal")
    private static void run(GameTestHelper h) {
        var p = h.makeMockServerPlayerInLevel();
        var story = StoryState.get(h.getLevel().getServer());
        int v8 = story.var(8);
        boolean done = story.sw(505);
        var old = new java.util.HashMap<BlockPos, BlockState>();
        try {
            p.setGameMode(net.minecraft.world.level.GameType.ADVENTURE);
            for (var b : BlockPos.betweenClosed(new BlockPos(2, 2, 1), new BlockPos(6, 6, 6))) {
                old.put(b.immutable(), h.getBlockState(b));
                h.setBlock(b, b.getY() == 2 ? Blocks.STONE : Blocks.AIR);
            }
            var start = h.absoluteVec(new Vec3(3, 3, 6));
            arrival(h, p, start.add(0, 0, -2));
            recoverDuringMessage(h, p, start);
            story.setVar(8, 1);
            story.setSw(505, false);
            cross(h, p, start, 175, 10, 8, .7, 3, true);
            // At z = -1 the first line is still .25 inside the lane. The next touches only its corner.
            cross(h, p, start, 175, 10, 8, 3, 1, true);
            cross(h, p, start, 175, 10, 8, 4, 1, false);
            story.setSw(505, true);
            cross(h, p, start, 175, 10, 8, .7, 3, false);
            for (int x = 81; x <= 83; x++) cross(h, p, start, 313, x, 29, .75, 1.2, true);
        } finally {
            Walk2Scene5A.finish(story);
            story.setVar(8, v8);
            story.setSw(505, done);
            old.forEach(h::setBlock);
            MapWorld.leave(p);
            h.getLevel().getServer().getPlayerList().remove(p);
        }
        h.succeed();
    }

    @SuppressWarnings("removal")
    private static void arrival(GameTestHelper h, ServerPlayer leader, Vec3 centre) {
        var level = h.getLevel();
        var second = h.makeMockServerPlayerInLevel();
        var late = h.makeMockServerPlayerInLevel();
        try {
            var party = java.util.List.of(leader, second, late);
            var doorway = new MapLayout(54, 1, (int) centre.x - 1, (int) centre.y, (int) centre.z - 1,
                    1, 1, new int[0], new int[]{(int) centre.y - 1}, new int[0], true);
            late.snapTo(centre.add(0, -9, 0), 0, 0);
            for (float yaw : new float[]{0, 90, 180}) {
                var seats = MapWorld.partySeats(level, doorway, 0, 0, yaw, party);
                h.assertTrue(seats.size() == 3, "missing returning party member");
                for (var a : party) for (var b : party) if (a != b)
                    h.assertTrue(seats.get(a).distanceTo(seats.get(b)) > 2.0 / 3, "overlapping return");
            }
            var ceiling = new BlockPos(2, 4, 3);
            h.setBlock(ceiling, Blocks.STONE);
            h.assertTrue(MapWorld.partySeats(level, doorway, 0, 0, 0, party).isEmpty(), "low ceiling");
            h.setBlock(ceiling, Blocks.AIR);
        } finally {
            for (var guest : java.util.List.of(second, late)) {
                MapWorld.leave(guest);
                level.getServer().getPlayerList().remove(guest);
            }
        }
    }

    private static void recoverDuringMessage(GameTestHelper h, ServerPlayer player, Vec3 start) {
        // The locked door's message has no right to keep the reader below the map.
        int[] tops = new int[26 * 61];
        java.util.Arrays.fill(tops, MapLayout.NO_TOP);
        tops[59 * 26 + 23] = (int) start.y - 1;
        var map = new MapLayout(51, 1, (int) start.x - 47, (int) start.y, (int) start.z - 119,
                26, 61, new int[0], tops, new int[0], true);
        player.snapTo(start, 180, 0);
        MapWorld.arrived(player, map, 23, 59);
        StoryRunner.touch(player, map, 23, 58);
        StoryRunner.tick(h.getLevel().getServer());
        h.assertTrue(StoryRunner.busy() && !StoryRunner.scriptedFall(player), "ordinary locked-door prompt");
        player.snapTo(start.add(2, -MapWorld.FALL_OFF - 1, 0), 180, 0);
        player.setOnGround(false);
        player.setDeltaMovement(0, -1, 0);
        MapWorld.advance(player, map);
        h.assertTrue(player.position().distanceTo(start) < .15, "missing void rescue during message");
        h.assertTrue(StoryRunner.busy(), "rescue dismissed the reader's scene");
    }

    private static void cross(GameTestHelper h, ServerPlayer p, Vec3 start, int id, int x, int y,
                              double side, double rise, boolean expected) {
        Walk2Scene5A.finish(StoryState.get(h.getLevel().getServer()));
        int width = x + 5, height = y + 5;
        int[] tops = new int[width * height];
        java.util.Arrays.fill(tops, (int) start.y - 1);
        var map = new MapLayout(id, 1, (int) start.x - 2*x - 1, (int) start.y, (int) start.z - 2*y - 1,
                width, height, new int[0], tops, new int[0], true);
        p.snapTo(start, 180, 0);
        p.setOnGround(false);
        MapWorld.arrived(p, map, x, y);
        p.snapTo(start.add(side, rise, -4), 180, 0);
        MapWorld.advance(p, map);
        h.assertTrue(StoryRunner.busy() == expected, "crossing " + id + " x=" + x + " side=" + side + " expected=" + expected);
    }
}
