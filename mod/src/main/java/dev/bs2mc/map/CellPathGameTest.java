package dev.bs2mc.map;

import com.google.gson.JsonParser;
import dev.bs2mc.Bs2Mc;
import dev.bs2mc.story.EventMotion;
import dev.bs2mc.story.StoryData;
import dev.bs2mc.story.StoryRunner;
import dev.bs2mc.story.StoryState;
import java.util.Arrays;
import java.util.HashMap;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.protocol.game.ServerboundAcceptTeleportationPacket;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/** Real event pages and region calls, with several movement packets condensed into one server tick. */
public final class CellPathGameTest {
    @SuppressWarnings("removal")
    public static void run(GameTestHelper h) {
        var p = h.makeMockServerPlayerInLevel();
        var state = StoryState.get(h.getLevel().getServer());
        boolean seen = state.sw(225), open = state.sw(84), defeated = state.sw(85);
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
            // Acknowledge the login teleport. Batch four moves before one connection tick;
            // hold the correction ACK while a stale movement packet arrives.
            p.connection.markClientLoaded();
            p.connection.handleAcceptTeleportPacket(new ServerboundAcceptTeleportationPacket(1));
            state.setSw(84, true);
            begin(p, ward, start);
            for (int i = 1; i <= 4; i++) {
                p.connection.handleMovePlayer(new ServerboundMovePlayerPacket.Pos(start.add(0, 0, -i), true, false));
            }
            h.assertTrue(ward.cellY(p.getBlockZ()) == 10, "the server did not accept the four moves");
            connectionTick(p, ward);
            h.assertTrue(StoryRunner.busy() && ward.cellY(p.getBlockZ()) == 11,
                    "the connection restored the far end of the dash before the client's teleport ACK");
            p.connection.handleMovePlayer(new ServerboundMovePlayerPacket.Pos(finish, true, false));
            connectionTick(p, ward);
            h.assertTrue(ward.cellY(p.getBlockZ()) == 11, "a stale packet undid the correction");
            p.connection.handleAcceptTeleportPacket(new ServerboundAcceptTeleportationPacket(2));
            h.assertTrue(ward.cellY(p.getBlockZ()) == 11, "the late ACK changed the contact cell");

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
            p.move(MoverType.PLAYER, new Vec3(0, 0, -2));
            p.move(MoverType.PLAYER, new Vec3(0, 0, 2));
            connectionTick(p, ward);
            h.assertTrue(StoryRunner.busy() && ward.cellY(p.getBlockZ()) == 11,
                    "missed 66/e46 when both movements arrived before one server tick");

            begin(p, ward, start);
            MapWorld.discontinuity(p);
            p.snapTo(finish, 180, 0);
            MapWorld.advance(p, ward);
            h.assertFalse(StoryRunner.busy(), "invented a touch during a short command teleport");

            // 362 only permits the N/S loop at columns 17,19,21. Put the destination
            // on this template's stone floor. The last packet overshoots the south edge.
            var staircase = layout(362, 17, 0, start, 35, 90);
            var south = start.add(0, 0, 178);
            begin(p, staircase, south);
            int steps = state.steps();
            p.snapTo(south.add(0, 0, 1.2), 0, 0);
            MapWorld.advance(p, staircase);
            h.assertTrue(p.position().equals(start) && state.steps() == steps + 1, "missed the underground stair loop");
            MapWorld.advance(p, staircase);
            h.assertTrue(state.steps() == steps + 1, "double-counted the stair seam");

            thresholds(h, p, state, start.add(-1, 0, 0));
            patrolTurns(h, p, start.add(-1, 0, 0));

            begin(p, ward, start);
            h.setBlock(new BlockPos(3, 3, 4), Blocks.STONE);
            p.snapTo(finish, 180, 0);
            MapWorld.advance(p, ward);
            h.assertFalse(StoryRunner.busy(), "saw a floor switch through a wall");

            h.setBlock(new BlockPos(3, 3, 4), Blocks.AIR);
            lowerThreshold(h, p, start);
            stairJump(h, p, start);
            bridgeRail(h, p, start);
            clearedDesk(h, p, start);
            forestJump(h, p);
            sewerDrop(h, p);
            liftLogin(h, p, start);
            dev.bs2mc.story.FireBarrierGameTest.run(h, p, layout(147, 40, 32, start.add(0, 0, -2)));
            CreditsLandingGameTest.run(h, p);
        } finally {
            StoryRunner.reset();
            EventMotion.unlockAll();
            state.setSw(225, seen);
            state.setSw(84, open);
            state.setSw(85, defeated);
            MapWorld.leave(p);
            h.getLevel().getServer().getPlayerList().remove(p);
            old.forEach(h::setBlock);
        }
        h.succeed();
    }

    private static void liftLogin(GameTestHelper h, ServerPlayer p, Vec3 start) {
        var m = layout(330, 33, 77, start, 55, 100);
        for (int y = 9; y < 77; y++) m.tops()[33 + y * m.width()] += 2 * (77 - y) - 1;
        var level = h.getLevel();
        var saved = PartyPosition.TYPE.codecFactory().create(level)
                .parse(net.minecraft.nbt.NbtOps.INSTANCE, new net.minecraft.nbt.CompoundTag()).getOrThrow();
        saved.remember(m, 33, 92, 180);
        h.setBlock(new BlockPos(3, 2, 6), Blocks.STONE);
        h.setBlock(new BlockPos(3, 3, 4), Blocks.STONE);
        begin(p, m, start.add(0, 1, -2));
        var wall = new BlockPos(3, 4, 4);
        h.assertTrue(MapWorld.hasStandingRoom(p, level, p.position()), "missing lift step");
        h.setBlock(wall, Bs2Mc.SHUT.get());
        h.assertFalse(MapWorld.hasStandingRoom(p, level, p.position()), "expected the lift shaft barrier");
        h.assertTrue(saved.restore(p, level, java.util.List.of(m), 0) && p.position().equals(start),
                "reloaded inside the shaft instead of the landing");
        MapWorld.advance(p, m);
        h.assertFalse(StoryRunner.busy(), "login restarted the lift without leaving the arrival cell");
        dev.bs2mc.story.LiftRideGameTest.run(h, p, m);
    }

    private static void thresholds(GameTestHelper h, ServerPlayer p, StoryState state, Vec3 lane) {
        // 85/e3 is on the very last row. A batch ending past the map still crosses it.
        Vec3 approach = h.absoluteVec(new Vec3(3, 3, 2));
        var isolation = layout(85, 12, 117, approach, 25, 119);
        begin(p, isolation, approach);
        p.snapTo(approach.add(0, 0, 4.69), 0, 0);
        MapWorld.advance(p, isolation);
        h.assertTrue(StoryRunner.busy() && isolation.cellY(p.getBlockZ()) == 118,
                "lost 85/e3 on the last row");
        begin(p, isolation, approach.add(0, 0, 2));
        MapWorld.advance(p, isolation);
        h.assertFalse(StoryRunner.busy(), "fired 85/e3 on arrival");
        p.move(MoverType.PLAYER, new Vec3(0, 0, -2));
        p.move(MoverType.PLAYER, new Vec3(0, 0, 2));
        connectionTick(p, isolation);
        h.assertTrue(StoryRunner.busy(), "suppressed 85/e3 after leaving and returning in one tick");

        var entrance = layout(85, 12, 25, lane);
        state.setSw(85, false);
        begin(p, entrance, lane);
        p.snapTo(lane.add(0, 0, -2), 180, 0);
        MapWorld.advance(p, entrance);
        h.assertTrue(StoryRunner.busy() && p.position().equals(lane), "missed 85/e2 at the fog");
        p.snapTo(lane.add(1.4, 0, -5.5), 180, 0);
        MapWorld.advance(p, entrance);
        h.assertTrue(p.position().equals(lane.add(0, 0, -2)), "diagonal correction missed the fog lane");
        state.setSw(85, true);
        begin(p, entrance, lane);
        p.snapTo(lane.add(0, 0, -4), 180, 0);
        MapWorld.advance(p, entrance);
        h.assertFalse(StoryRunner.busy(), "restored a cleared fog gate or replayed Edith");

        for (int row : new int[]{0, 74}) {
            var border = layout(6, 0, row, lane, 75, 75);
            begin(p, border, lane);
            p.snapTo(lane.add(-1.5, 0, row == 0 ? -1.5 : 1.5), 0, 0);
            MapWorld.advance(p, border);
            h.assertTrue(p.position().equals(lane), "fell outside the park through corner " + row);
        }

        var park = layout(6, 73, 29, lane, 75, 75);
        begin(p, park, lane);
        p.snapTo(lane.add(4.69, 0, 0), -90, 0);
        MapWorld.advance(p, park);
        h.assertTrue(StoryRunner.busy() && park.cellX(p.getBlockX()) == 74,
                "wrapped past the departure-side R7 fog before CE67");
    }

    private static void patrolTurns(GameTestHelper h, ServerPlayer p, Vec3 patrolStart) {
        var patrol = layout(4, 67, 16, patrolStart);
        begin(p, patrol, patrolStart);
        p.snapTo(patrolStart.add(2, 0, -2), 135, 0);
        MapWorld.advance(p, patrol);
        h.assertTrue(StoryRunner.busy() && p.position().equals(patrolStart),
                "entered solid 4/e23 via an exact diagonal instead of bumping it");

        begin(p, patrol, patrolStart);
        p.move(MoverType.PLAYER, new Vec3(2, 0, -2));
        p.move(MoverType.PLAYER, new Vec3(-2, 0, 2));
        connectionTick(p, patrol);
        h.assertTrue(StoryRunner.busy() && p.position().equals(patrolStart),
                "returned to the approach but was pulled into the solid patrol");

        // Same start and end, different order. A chord would hit e23 in both cases.
        Vec3 west = patrolStart.add(0, 0, -2);
        Vec3 north = new Vec3(0, 0, -2), east = new Vec3(2.5, 0, 0);
        begin(p, patrol, west);
        p.move(MoverType.PLAYER, north);
        p.move(MoverType.PLAYER, east);
        connectionTick(p, patrol);
        h.assertFalse(StoryRunner.busy(), "invented a patrol contact across a turn");
        begin(p, patrol, west);
        p.move(MoverType.PLAYER, east);
        p.move(MoverType.PLAYER, north);
        connectionTick(p, patrol);
        h.assertTrue(StoryRunner.busy() && p.position().equals(west),
                "lost the patrol on the first leg of the turn");
    }

    private static void lowerThreshold(GameTestHelper h, ServerPlayer p, Vec3 start) {
        // South half at floor level, north half one block higher, as exported on 56 and 160.
        var low = start.add(.35, 0, -1.5);
        for (int x = 2; x <= 3; x++) h.setBlock(new BlockPos(x, 3, 3), Blocks.STONE);
        try {
            for (int[] cell : new int[][]{{56,39,52}, {160,36,0}, {91,11,6}, {353,40,56},
                    {60,18,0}, {60,19,0}, {60,20,0}, {170,34,17}, {170,35,17}, {170,36,17},
                    {313,81,28}, {313,82,28}, {313,83,28}, {335,10,29}, {335,11,29}, {335,12,29},
                    {66,57,11}}) {
                var m = layout(cell[0], cell[1], cell[2] + 1, start);
                m.tops()[cell[1] + cell[2] * m.width()]++;
                begin(p, m, start);
                p.snapTo(low, 180, 0);
                MapWorld.advance(p, m);
                h.assertTrue(StoryRunner.busy() == (cell[0] != 66), "lower tread contact on " + cell[0]);
            }
        } finally {
            for (int x = 2; x <= 3; x++) h.setBlock(new BlockPos(x, 3, 3), Blocks.AIR);
        }
        var flat = layout(56, 39, 53, start);
        flat.tops()[39 + 52 * flat.width()]++;
        begin(p, flat, start);
        p.snapTo(low, 180, 0);
        MapWorld.advance(p, flat);
        h.assertFalse(StoryRunner.busy(), "read a transfer through a missing stair");
    }

    private static void stairJump(GameTestHelper h, ServerPlayer p, Vec3 start) {
        // A two-block step and the apex of a normal jump put the feet above the old two-block limit.
        var stairs = layout(66, 57, 12, start);
        int high = 57 + 12 * stairs.width();
        stairs.tops()[high] += 2;
        for (int x = 2; x <= 3; x++) h.setBlock(new BlockPos(x, 4, 6), Blocks.STONE);
        begin(p, stairs, start.add(0, 2, 0));
        p.snapTo(start.add(0, 3.2, -4), 180, 0);
        MapWorld.advance(p, stairs);
        h.assertTrue(StoryRunner.busy() && p.position().equals(start.add(0, 0, -2)),
                "jumping down one step skipped 66/e46");

        stairs.tops()[high]++;
        begin(p, stairs, start.add(0, 3, 0));
        p.snapTo(start.add(0, 3, -4), 180, 0);
        MapWorld.advance(p, stairs);
        h.assertFalse(StoryRunner.busy(), "triggered e46 on a disconnected lower floor");
        for (int x = 2; x <= 3; x++) h.setBlock(new BlockPos(x, 4, 6), Blocks.AIR);
    }

    private static void bridgeRail(GameTestHelper h, ServerPlayer p, Vec3 start) {
        // Map 130, one-block rail under e2. The NPC itself is gone after the battle.
        var json = JsonParser.parseString("""
                {"cells":[{"x":8,"y":30,"pass":false},{"x":8,"y":32,"pass":true}]}
                """).getAsJsonObject();
        var blocked = MapBuilder.buildData(json, 130, 23, 40, StoryData.events(130)).blocked();
        h.assertFalse(blocked[8 + 32 * 23], "blocked the approach to Griffy's e77");
        lowBarrier(h, p, start, blocked[8 + 30 * 23], "130/e2");
    }

    // After picking up 154/e10 nothing remains of the sparkle's entity collision.
    // The one-block desk itself still blocks walking and still lets the examine ray through.
    private static void clearedDesk(GameTestHelper h, ServerPlayer p, Vec3 start) {
        var json = JsonParser.parseString("""
                {"cells":[{"x":32,"y":36,"kind":"low","pass":false},{"x":31,"y":36,"pass":true}]}
                """).getAsJsonObject();
        var desk = MapBuilder.buildData(json, 154, 44, 50, StoryData.events(154)).blocked();
        h.assertFalse(desk[31 + 36 * 44], "blocked the aisle beside 154/e10");
        lowBarrier(h, p, start, desk[32 + 36 * 44], "154/e10 after pickup");
    }

    private static void lowBarrier(GameTestHelper h, ServerPlayer p, Vec3 start, boolean blocked, String event) {
        var step = p.getAttribute(Attributes.STEP_HEIGHT);
        double previous = step.getBaseValue();
        try {
            step.setBaseValue(2.1);
            for (int x = 2; x <= 3; x++) h.setBlock(new BlockPos(x, 3, 4), Blocks.STONE);
            for (boolean guarded : new boolean[]{false, true}) {
                if (guarded && blocked) {
                    for (int x = 2; x <= 3; x++) for (int y = 4; y <= 5; y++)
                        h.setBlock(new BlockPos(x, y, 4), Bs2Mc.SHUT.get());
                }
                p.snapTo(start, 180, 0);
                var eye = p.getEyePosition();
                var hit = h.getLevel().clip(new net.minecraft.world.level.ClipContext(eye, eye.add(0, 0, -1.5),
                        net.minecraft.world.level.ClipContext.Block.OUTLINE, net.minecraft.world.level.ClipContext.Fluid.NONE, p));
                h.assertTrue(hit.getType() == net.minecraft.world.phys.HitResult.Type.MISS, "barrier blocked the examine ray at " + event);
                p.setOnGround(true);
                p.move(MoverType.SELF, new Vec3(0, 0, -1.5));
                if (guarded) h.assertTrue(p.getZ() > start.z - 1 && p.getY() == start.y, "climbed onto " + event);
                else h.assertTrue(p.getY() == start.y + 1, "control step did not climb the unprotected block");
            }
        } finally {
            step.setBaseValue(previous);
            for (int x = 2; x <= 3; x++) for (int y = 3; y <= 5; y++)
                h.setBlock(new BlockPos(x, y, 4), Blocks.AIR);
        }
    }

    private static void forestJump(GameTestHelper h, ServerPlayer p) {
        Vec3 approach = h.absoluteVec(new Vec3(3, 3, 2));
        var forest = layout(44, 9, 3, approach);
        forest.tops()[9 + 5 * forest.width()] = MapLayout.NO_TOP;
        for (double distance : new double[] {1.1, 4.2}) {
            begin(p, forest, approach);
            p.snapTo(approach.add(0, 0, distance), 0, 0);
            MapWorld.advance(p, forest);
            h.assertTrue(StoryRunner.busy() && p.position().equals(approach.add(0, 0, 2)),
                    "CE195 must take off from the centre of 44/R8, including on a dash");
        }
        begin(p, forest, approach.add(0, 0, 2));
        MapWorld.advance(p, forest);
        h.assertFalse(StoryRunner.busy(), "transferring onto 44/R8 started a jump");
    }

    private static void sewerDrop(GameTestHelper h, ServerPlayer p) {
        for (int z = 3; z <= 7; z++) {
            for (int x = 1; x <= 4; x++) {
                h.setBlock(new BlockPos(x, 2, z), Blocks.AIR);
                h.setBlock(new BlockPos(x, 3, z), Blocks.AIR);
            }
        }
        var edge = h.absoluteVec(new Vec3(3, 3, 2));
        var sewer = layout(56, 23, 72, edge);
        Arrays.fill(sewer.tops(), 73 * sewer.width(), sewer.tops().length, MapLayout.NO_TOP);
        // A step down onto the last sliver of support, before the ground flag arrives.
        begin(p, sewer, edge.add(0, 1, 0));
        p.snapTo(edge.add(0, 0, 1.15), 0, 0);
        MapWorld.advance(p, sewer);
        h.assertFalse(StoryRunner.busy(), "ignored partial support on a lower ledge");

        begin(p, sewer, edge);
        p.setShiftKeyDown(true);
        p.snapTo(edge.add(0, 0, 1.15), 0, 0);
        p.setOnGround(true);
        MapWorld.advance(p, sewer);
        h.assertFalse(StoryRunner.busy(), "a crouched foot on the lip started CE79");
        p.setOnGround(false);
        p.setDeltaMovement(0, -0.08, 0);
        MapWorld.advance(p, sewer);
        h.assertFalse(StoryRunner.busy(), "downward velocity alone started CE79");
        p.setShiftKeyDown(false);
        p.snapTo(edge.add(0, -0.08, 3.5), 0, 0);
        MapWorld.advance(p, sewer);
        h.assertTrue(StoryRunner.busy() && sewer.cellY(p.getBlockZ()) == 73,
                "lost R8 after the first actual fall cleared the lip");

        begin(p, sewer, edge);
        p.snapTo(edge.add(0, 1.2, 2), 0, 0);
        MapWorld.advance(p, sewer);
        p.snapTo(edge.add(0, 0.6, 2.5), 0, 0);
        MapWorld.advance(p, sewer);
        h.assertFalse(StoryRunner.busy(), "a jump above the lip started CE79");
        p.snapTo(edge, 0, 0);
        p.setOnGround(true);
        MapWorld.advance(p, sewer);
        h.assertFalse(StoryRunner.busy(), "jumping back to safety started CE79");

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
    }

    // The test floor is in the GameTest dimension. Run the normal trigger pass in the same
    // phase as MapWorld.tick, before the latter clears the trace outside Wonderland.
    private static void connectionTick(ServerPlayer p, MapLayout m) {
        p.tickCount = 1; // the embedded connection has no channel for the every-third-tick HUD hint
        Consumer<PlayerTickEvent.Post> contacts = event -> {
            if (event.getEntity() == p) MapWorld.advance(p, m);
        };
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGH, PlayerTickEvent.Post.class, contacts);
        try {
            p.connection.tick();
        } finally {
            NeoForge.EVENT_BUS.unregister(contacts);
        }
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
        return layout(map, x, y, at, x + 5, y + 5);
    }

    private static MapLayout layout(int map, int x, int y, Vec3 at, int w, int h) {
        int[] tops = new int[w * h];
        Arrays.fill(tops, (int) at.y - 1);
        return new MapLayout(map, 1, (int) at.x - 2 * x - 1, (int) at.y, (int) at.z - 2 * y - 1,
                w, h, new int[0], tops, new int[0], true);
    }
}
