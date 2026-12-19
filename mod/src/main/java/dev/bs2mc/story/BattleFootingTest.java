package dev.bs2mc.story;

import dev.bs2mc.Bs2Mc;
import dev.bs2mc.entity.Bs2Enemy;
import dev.bs2mc.entity.MapEventEntity;
import dev.bs2mc.entity.SpriteScale;
import dev.bs2mc.map.MapLayout;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.Arrays;
import java.util.HashMap;
import java.util.List;

/** Real Minecraft movement, then a narrow bridge with a stale tile height over a gap and a blocked edge. */
public final class BattleFootingTest {
    @SuppressWarnings("removal")
    public static void run(GameTestHelper helper) {
        var player = helper.makeMockServerPlayerInLevel();
        var previous = new HashMap<BlockPos, BlockState>();
        try {
            // The deck extends beyond the empty template. Leave later test batches their original blocks.
            for (var p : BlockPos.betweenClosed(new BlockPos(1, 2, 0), new BlockPos(5, 5, 7))) {
                previous.put(p.immutable(), helper.getBlockState(p));
                if (!helper.getBlockState(p).isAir()) helper.setBlock(p, Blocks.AIR);
            }
            stairs(helper, player);
            bridge(helper, player);
        } finally {
            helper.getLevel().getServer().getPlayerList().remove(player);
            previous.forEach(helper::setBlock);
        }
        helper.succeed();
    }

    private static void stairs(GameTestHelper h, ServerPlayer player) {
        var level = h.getLevel();
        Vec3 start = h.absoluteVec(new Vec3(2, 3, 3.5));
        player.getAttribute(Attributes.STEP_HEIGHT).setBaseValue(2.1);
        for (int x = 1; x <= 5; x++) h.setBlock(new BlockPos(x, 2, 3), Blocks.STONE);
        float height = SpriteScale.height("紳士", 4);
        // A server without the private sheet would test the default 2.8-block actor, which never reproduced the bug.
        var actor = height > 0 ? Bs2Mc.MAP_EVENT.get().create(level, EntitySpawnReason.EVENT)
                : new MapEventEntity(Bs2Mc.MAP_EVENT.get(), level) {
                    @Override public EntityDimensions getDimensions(Pose pose) {
                        return mode() == BILLBOARD ? EntityDimensions.fixed(1.8F, 2F) : super.getDimensions(pose);
                    }
                };
        actor.snapTo(start.add(2, 0, 0), 0, 0);
        actor.show("紳士", 4, 2, 1, true);
        h.assertTrue(actor.getBbHeight() <= player.maxUpStep() && actor.getBbHeight() == (height > 0 ? height : 2F),
                "changed examine height");
        level.addFreshEntity(actor);
        try {
            walk(player, start);
            h.assertTrue(player.getX() < start.x + 1 && player.getY() == start.y, "walked onto the NPC");
            actor.show("紳士", 4, 2, 1, false);
            actor.patrol(true);
            h.assertTrue(actor.getBoundingBox().getYsize() == actor.getBbHeight(), "aim extended above the patrol");
            walk(player, start);
            h.assertTrue(player.getX() == start.x + 2 && player.getY() == start.y, "blocked a passable page");
            if (height > 0) {
                var opponent = Bs2Mc.ENEMY.get().create(level, EntitySpawnReason.EVENT);
                for (int id : new int[]{13, 14, 17, 20}) {
                    if (id == 17) actor.show("獣人_r", 6, 2, 1, false);
                    actor.patrolArt(id);
                    opponent.setEnemy(id, true);
                    opponent.matchFieldHeight(SpriteScale.battleHeight(id, 0));
                    h.assertTrue(Math.abs(actor.getBbWidth() - opponent.getBbWidth()) < 0.001
                            && Math.abs(actor.getBbHeight() - opponent.getBbHeight()) < 0.001,
                            "patrol and battle disagree on body size for enemy " + id);
                }
                actor.patrolArt(0);
            }
            actor.patrol(false);
            actor.place(MapEventEntity.LYING, 1);
            actor.show("Damage2", 3, 6, 1, true);
            walk(player, start);
            h.assertTrue(player.getX() > start.x + 1 && player.getY() == start.y + 0.375, "could not step onto the body");
        } finally {
            actor.discard();
        }
        h.setBlock(new BlockPos(4, 3, 3), Blocks.STONE);
        h.setBlock(new BlockPos(4, 4, 3), Blocks.STONE);
        walk(player, start);
        h.assertTrue(player.getY() == start.y + 2, "two-block stair assist disabled");
        for (int x = 1; x <= 5; x++) for (int y = 2; y <= 4; y++) h.setBlock(new BlockPos(x, y, 3), Blocks.AIR);
    }

    private static void walk(ServerPlayer player, Vec3 start) {
        player.snapTo(start, 0, 0);
        player.setOnGround(true);
        player.move(MoverType.SELF, new Vec3(2, 0, 0));
    }

    private static void bridge(GameTestHelper h, ServerPlayer player) {
        var level = h.getLevel();
        BlockPos o = h.absolutePos(BlockPos.ZERO);
        int[] tops = new int[16];
        Arrays.fill(tops, o.getY() + 2);
        var map = new MapLayout(9003, 0, o.getX(), o.getY(), o.getZ(), 4, 4, new int[48], tops, new int[0], false);
        for (int z = 0; z < 8; z++) {
            for (int x = 3; x <= 4; x++) h.setBlock(new BlockPos(x, 2, z), Blocks.STONE);
            h.setBlock(new BlockPos(5, 3, z), Bs2Mc.SHUT.get());
        }
        player.snapTo(h.absoluteVec(new Vec3(4, 3, 1)), 0, 0);
        var always = new StoryData.Cond(false, 0, false, 0, false, 0, 0, false, "", false, 0, false, 0);
        var page = new StoryData.Page(always, "紳士", 4, 2, 1, 0, 2, 1, false, false, 3, 0, 3, null, List.of());
        var event = new StoryData.Event(1, "rail", 2, 2, List.of(page));
        var reveal = new StoryData.TroopPage(false, true, 0, 0, false, 0, 0, false, 0, false, 0, 0,
                List.of(new StoryData.Cmd(335, 0, List.of(7)), new StoryData.Cmd(335, 0, List.of(1)),
                        new StoryData.Cmd(121, 0, List.of(57, 57, 0)), new StoryData.Cmd(0, 0, List.of())));
        var troop = new StoryData.Troop(1, "bridge", List.of(new StoryData.Member(1, 0, 0, false),
                new StoryData.Member(1, 1, 0, true)), false, null, List.of(reveal));
        var host = new Interpreter.Host() {
            final StoryState state = new StoryState();
            int outcome = -1;
            public StoryState state() { return state; }
            public void message(String face, int index, int position, String text, List<String> choices, int cancel) {}
            public void transfer(int map, int x, int y, int dir) {}
            public Interpreter.Battle battle(int id, boolean escape, boolean lose, boolean boss, int mapId, int eventId) {
                var started = StoryBattle.start(player, map, troop, event, escape, lose, boss, this);
                // Lose the actual bridge between commands 301 and 335, keeping the old tile heights.
                for (int z = 0; z < 8; z++) for (int x = 3; x <= 4; x++) h.setBlock(new BlockPos(x, 2, z), Blocks.AIR);
                return started;
            }
            public void battleOver(int result) {
                outcome = result;
                state.finishBattle(result);
            }
        };
        var initial = new BattleCheckpoint(9003, 9003, 1, 0, 1, List.of(), -1, -1, List.of(), List.of(), List.of());
        host.state().setBattle(initial);
        // Adjacent test environments can leave a living enemy within nine blocks of the player.
        var area = new AABB(h.absoluteVec(new Vec3(3, 3, 0)), h.absoluteVec(new Vec3(5, 7, 8)));
        var battle = StoryBattle.start(player, map, troop, event, true, true, false, host);
        h.assertTrue(battle != null, "blocked rail stopped the encounter");
        try {
            var initialEnemies = level.getEntitiesOfClass(Bs2Enemy.class, area);
            h.assertTrue(initialEnemies.size() == 1, "wrong initial formation on " + area + ": " + initialEnemies);
            h.assertTrue(battle.result() < 0 && host.state().battle().revealed().equals(List.of(1)), "335 lost the reinforcement");
            h.assertTrue(host.state().sw(57), "empty slot interrupted the troop page");
            var enemies = level.getEntitiesOfClass(Bs2Enemy.class, area);
            h.assertTrue(enemies.size() == 2, "missing troop member");
            for (var e : enemies) {
                var box = e.getBoundingBox();
                h.assertTrue(box.minX >= o.getX() + 3 && box.maxX <= o.getX() + 5 && box.minY == o.getY() + 3
                        && level.noCollision(e, box) && !box.intersects(player.getBoundingBox()), "unsafe footing " + box);
            }
            h.assertTrue(!enemies.getFirst().getBoundingBox().intersects(enemies.getLast().getBoundingBox()), "stacked enemies");
        } finally {
            battle.abandon();
        }
        host.state().setSw(57, false);
        host.state().setBattle(initial.revealed(1).defeated(1, 1));
        var resumed = StoryBattle.start(player, map, troop, event, true, true, false, host);
        h.assertTrue(resumed != null, "could not resume a partially defeated troop");
        try {
            h.assertTrue(resumed.result() < 0 && host.state().sw(57) && level.getEntitiesOfClass(Bs2Enemy.class, area).size() == 1,
                    "335 respawned a defeated member or interrupted the page");
        } finally {
            resumed.abandon();
        }
        // The player rounded a corner after the alert. A valid anchor beyond the wall stays there.
        for (int x = 3; x <= 4; x++) for (int y = 3; y <= 5; y++) h.setBlock(new BlockPos(x, y, 3), Blocks.STONE);
        Vec3 patrol = h.absoluteVec(new Vec3(4, 3, 6));
        var footing = BattleFooting.at(level, map, 1, patrol, player.position());
        var probe = Bs2Mc.ENEMY.get().create(level, EntitySpawnReason.EVENT);
        var at = footing.find(probe, h.absoluteVec(new Vec3(4, 3, 2)), List.of());
        h.assertTrue(at != null && at.z >= o.getZ() + 4, "formation crossed a solid wall");
        for (int x = 3; x <= 4; x++) for (int y = 3; y <= 5; y++) h.setBlock(new BlockPos(x, y, 3), Blocks.AIR);

        host.state().setSw(57, false);
        host.state().setBattle(initial);
        var encounter = new Interpreter(host, 9003, 1, List.of(new StoryData.Cmd(301, 0, List.of(0, 1, true, true)),
                new StoryData.Cmd(601, 0, List.of()), new StoryData.Cmd(121, 1, List.of(56, 56, 0)),
                new StoryData.Cmd(604, 0, List.of()), new StoryData.Cmd(0, 0, List.of())));
        encounter.tick();
        h.assertTrue(!encounter.running() && host.outcome == 3 && !host.state().sw(56) && !host.state().sw(57)
                        && host.state().battle() == null,
                "failed 335 left a checkpoint or ran the victory branch");
        h.assertTrue(StoryBattle.start(player, map, troop, event, true, true, false, host) == null
                && level.getEntitiesOfClass(Bs2Enemy.class, area).isEmpty(), "empty bridge counted as a battle");
    }
}
