package dev.bs2mc.story;

import dev.bs2mc.Bs2Mc;
import dev.bs2mc.combat.Moves;
import dev.bs2mc.entity.Bs2Enemy;
import dev.bs2mc.entity.MapEventEntity;
import dev.bs2mc.entity.SpriteScale;
import dev.bs2mc.map.MapLayout;
import dev.bs2mc.rpg.Hero;
import dev.bs2mc.rpg.Skills;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.NbtOps;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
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
            for (var p : BlockPos.betweenClosed(new BlockPos(1, 2, 0), new BlockPos(5, 6, 11))) {
                previous.put(p.immutable(), helper.getBlockState(p));
                if (!helper.getBlockState(p).isAir()) helper.setBlock(p, Blocks.AIR);
            }
            player.snapTo(helper.absoluteVec(new Vec3(1, 3, 1)), 0, 0);
            FormationGapGameTest.run(helper);
            stairs(helper, player);
            if (dev.bs2mc.data.Bs2Game.files() != null) archiveGate(helper, player);
            bridge(helper, player);
            corridor(helper, player);
            lutwidge(helper, player);
        } finally {
            helper.getLevel().getServer().getPlayerList().remove(player);
            previous.forEach(helper::setBlock);
        }
        helper.succeed();
    }

    /** 175/e6. The floor is two blocks wide between twelve-block walls. Retreat five blocks from the trigger. */
    public static void dinah(GameTestHelper h, ServerPlayer player, boolean transform) {
        var level = h.getLevel();
        var o = h.absolutePos(BlockPos.ZERO);
        int dx = 8 - (o.getX() & 15), dz = 9 - (o.getZ() & 15);
        var previous = new HashMap<BlockPos, BlockState>();
        for (int x = dx - 2; x <= dx + 1; x++) for (int z = dz - 9; z <= dz + 6; z++) {
            for (int y = 7; y < (x < dx - 1 || x >= dx + 1 ? 20 : 8); y++) {
                var p = new BlockPos(x, y, z);
                previous.put(p, h.getBlockState(p));
                h.setBlock(p, Blocks.STONE);
            }
        }
        var anchor = h.absolutePos(new BlockPos(dx, 8, dz));
        var event = StoryData.event(175, 6);
        var pass = StoryData.passage(175);
        int[] tops = new int[pass.width() * pass.height()];
        Arrays.fill(tops, MapLayout.NO_TOP);
        for (int y = 0; y < pass.height(); y++) tops[event.x() + y * pass.width()] = anchor.getY() - 1;
        var map = new MapLayout(175, 0, anchor.getX() - event.x() * 2 - 1, anchor.getY(),
                anchor.getZ() - event.y() * 2 - 1, pass.width(), pass.height(), new int[0], tops, new int[0], true);
        player.snapTo(h.absoluteVec(new Vec3(dx, 8, dz)), 180, 0);
        var host = new Interpreter.Host() {
            final StoryState state = new StoryState();
            public StoryState state() { return state; }
            public void message(String face, int index, int position, String text, List<String> choices, int cancel) {}
            public void transfer(int map, int x, int y, int dir) {}
        };
        var battle = StoryBattle.start(player, map, StoryData.troop(309), event, false, true, true, host);
        h.assertTrue(battle != null, "T309 did not fit in the two-block lane");
        var boss = level.getEntitiesOfClass(Bs2Enemy.class, player.getBoundingBox().inflate(9), e -> e.enemyId() == 268).getFirst();
        double start = boss.getZ();
        player.snapTo(player.position().add(0, 0, 5), 180, 0);
        if (transform) {
            boss.setHealth(boss.getMaxHealth() * 0.49F);
            // Survive the four claws, then expose the player to the real, unforced wave.
            player.addEffect(new MobEffectInstance(MobEffects.RESISTANCE, 400, 4));
        }
        var state = StoryState.get(level.getServer());
        boolean before24 = state.sw(24), before80 = state.sw(80);
        boolean[] charged = {false};
        h.onEachTick(() -> {
            boolean cleanup = true;
            try {
                h.assertTrue(h.getTick() < 300, "Dinah failed to hit: " + boss.enemyId() + " " + boss.phase()
                        + " moved=" + (boss.getZ() - start) + " gap=" + boss.distanceTo(player));
                h.assertTrue(boss.pictureWidth() <= 1.81F && Math.abs(boss.getBbWidth() - 1.8F) < .001F
                        && boss.getBbHeight() <= 1.2F && Math.abs(boss.pictureHeight() - boss.getBbHeight()) < .001F,
                        "Dinah's body must match her picture without losing melee reach");
                h.assertTrue(boss.getBoundingBox().minX >= anchor.getX() - 1 && boss.getBoundingBox().maxX <= anchor.getX() + 1,
                        "Dinah crossed the side wall");
                if (transform && !charged[0] && boss.statesNow().contains(34)) {
                    h.assertTrue(state.sw(24) && state.sw(80), "Dinah did not prepare her wave");
                    charged[0] = true;
                    player.removeEffect(MobEffects.RESISTANCE);
                    dev.bs2mc.combat.PlayerStates.clear(player);
                    player.setHealth(player.getMaxHealth());
                }
                if (transform ? charged[0] && !boss.statesNow().contains(34) : player.getHealth() < player.getMaxHealth()) {
                    if (transform) h.assertTrue(!state.sw(24) && player.getHealth() < 0.1 * player.getMaxHealth(),
                            "wave failed, HP=" + player.getHealth());
                    h.assertTrue(boss.enemyId() == (transform ? 269 : 268) && boss.getZ() > start + 2,
                            "wrong form or no pursuit: " + boss);
                    h.succeed();
                    return;
                }
                battle.result();
                cleanup = false;
            } finally {
                if (cleanup) {
                    battle.abandon();
                    state.setSw(24, before24);
                    state.setSw(80, before80);
                    level.getServer().getPlayerList().remove(player);
                    previous.forEach(h::setBlock);
                }
            }
        });
    }

    /** T184 at 154/e5. Acknowledge the turn-zero message, then let E200 choose its own attack. */
    public static void libraryBoss(GameTestHelper h, ServerPlayer player) {
        var level = h.getLevel();
        var o = h.absolutePos(BlockPos.ZERO);
        int dx = 8 - (o.getX() & 15), dz = 8 - (o.getZ() & 15);
        var previous = new HashMap<BlockPos, BlockState>();
        for (int x = dx - 5; x < dx + 5; x++) for (int z = dz - 5; z < dz + 5; z++) {
            var p = new BlockPos(x, 7, z);
            previous.put(p, h.getBlockState(p));
            h.setBlock(p, Blocks.STONE);
        }
        var anchor = h.absolutePos(new BlockPos(dx, 8, dz));
        var event = StoryData.event(154, 5);
        var pass = StoryData.passage(154);
        int[] tops = new int[pass.width() * pass.height()];
        Arrays.fill(tops, anchor.getY() - 1);
        var map = new MapLayout(154, 0, anchor.getX() - event.x() * 2 - 1, anchor.getY() - 1,
                anchor.getZ() - event.y() * 2 - 1, pass.width(), pass.height(), new int[0], tops, new int[0], true);
        player.snapTo(h.absoluteVec(new Vec3(dx, 8, dz - 3)), 0, 0);
        var host = new Interpreter.Host() {
            final StoryState state = new StoryState();
            public StoryState state() { return state; }
            public void message(String face, int index, int position, String text, List<String> choices, int cancel) {}
            public void transfer(int map, int x, int y, int dir) {}
        };
        var battle = StoryBattle.start(player, map, StoryData.troop(184), event, false, true, true, host);
        h.assertTrue(battle != null, "T184 did not spawn");
        var boss = level.getEntitiesOfClass(Bs2Enemy.class, player.getBoundingBox().inflate(5), e -> e.enemyId() == 200).getFirst();
        h.onEachTick(() -> {
            boolean cleanup = true;
            try {
                h.assertTrue(h.getTick() < 120, "E200 failed to hit after the message: " + boss.phase()
                        + " noAI=" + boss.isNoAi() + " target=" + boss.getTarget());
                if (player.getHealth() < player.getMaxHealth()) {
                    h.assertTrue(boss.tickCount > 10, "damage during opening prompt");
                    h.succeed();
                    return;
                }
                battle.result();
                if (boss.tickCount <= 10) {
                    h.assertTrue(battle.awaiting() && boss.isNoAi(), "missing turn-zero prompt");
                    if (boss.tickCount == 10) h.assertTrue(battle.answer(0), "turn-zero answer rejected");
                } else {
                    h.assertTrue(!boss.isNoAi(), "still waiting after turn-zero answer");
                    if (boss.tickCount == 16) {
                        var warning = boss.parts().isEmpty() ? boss.telegraph() : boss.parts().getFirst();
                        h.assertTrue(boss.getTarget() == player && warning.covers(player.getX(), player.getZ(),
                                player.getBbWidth() / 2), "E200 failed to target the reader");
                    }
                }
                cleanup = false;
            } finally {
                if (cleanup) {
                    battle.abandon();
                    level.getServer().getPlayerList().remove(player);
                    previous.forEach(h::setBlock);
                }
            }
        });
    }

    /** 152/e38 and e39. Test the old gap at z=31.5, the seam and the north edge. */
    private static void archiveGate(GameTestHelper h, ServerPlayer player) {
        var o = h.absolutePos(BlockPos.ZERO);
        int[] tops = new int[3 * 16];
        Arrays.fill(tops, o.getY() + 2);
        var map = new MapLayout(152, 4, o.getX(), o.getY() + 3, o.getZ() - 27, 3, 16,
                new int[0], tops, new int[0], true);
        var state = StoryState.get(h.getLevel().getServer());
        boolean greeted = state.sw(174);
        var panels = new ArrayList<MapEventEntity>();
        var places = new ArrayList<MapEvents.Place>();
        places.add(new MapEvents.Place(38, 3, 0, 28.04, MapEventEntity.PLANE, 0, 1));
        places.add(new MapEvents.Place(39, 3, 0, 30.04, MapEventEntity.PLANE, 0, 1));
        MapEvents.archiveGate(places);
        h.assertTrue(places.size() == 2, "duplicated archive doors in an old export");
        try {
            for (int x = 1; x <= 5; x++) for (int z = 1; z <= 4; z++)
                h.setBlock(new BlockPos(x, 2, z), Blocks.STONE);
            state.setSw(174, false);
            for (var pl : places) {
                var door = StoryData.event(152, pl.id());
                var page = state.page(152, door);
                var panel = h.spawn(Bs2Mc.MAP_EVENT.get(), new Vec3(pl.x(), 3 + pl.y(), pl.z() - 27));
                panels.add(panel);
                panel.place(pl.mode(), pl.scale());
                panel.show(page.characterName(), page.characterIndex(), page.direction(), page.pattern(),
                        MapEvents.blocksPassage(152, page, page.through(), page.characterName(), page.characterIndex()));
                h.assertTrue(pl.yaw() == -90, "archive door was parallel to the passage");
            }
            Vec3 west = new Vec3(-1, 0, 0);
            for (var panel : panels) {
                var eye = panel.position().add(2, 1.6, 0);
                h.assertFalse(StoryRunner.clearView(player, eye, west, 3.5, null), "examined through the archive gate");
                h.assertTrue(StoryRunner.clearView(player, eye, west, 2, panel), "gate hid its own action");
            }
            for (double z : new double[]{1.5, 3, 4.5}) {
                player.snapTo(h.absoluteVec(new Vec3(5, 3, z)), 90, 0);
                player.setOnGround(true);
                player.move(MoverType.SELF, new Vec3(-4, 0, 0));
                h.assertTrue(map.cellX(player.getBlockX()) == 2, "walked past the archive gate at z=" + z);
            }
            for (int y : new int[]{14, 15}) {
                player.snapTo(h.absoluteVec(new Vec3(1, 3, y * 2 - 26)), 90, 0);
                h.assertTrue(StoryRunner.touch(player, map, 0, y) == StoryRunner.Touch.BLOCKED
                        && map.cellX(player.getBlockX()) == 2 && !StoryRunner.busy(), "archive transfer behind a locked gate");
            }
            state.setSw(174, true);
            for (var panel : panels) panel.show("", 0, 2, 1, false);
            for (var panel : panels)
                h.assertTrue(StoryRunner.clearView(player, panel.position().add(2, 1.6, 0), west, 3.5, null),
                        "hidden gate still caught the examine ray");
            for (int z : new int[]{2, 4}) {
                player.snapTo(h.absoluteVec(new Vec3(5, 3, z)), 90, 0);
                player.move(MoverType.SELF, new Vec3(-4, 0, 0));
                h.assertTrue(map.cellX(player.getBlockX()) == 0, "archive still closed after the greeting");
                h.assertTrue(StoryRunner.touch(player, map, 0, map.cellY(player.getBlockZ())) == StoryRunner.Touch.STARTED
                        && StoryRunner.busy(), "archive transfer never started after the greeting");
                StoryRunner.reset();
                EventMotion.forget(152);
            }
        } finally {
            panels.forEach(MapEventEntity::discard);
            state.setSw(174, greeted);
            StoryRunner.leave(player);
            dev.bs2mc.map.MapWorld.leave(player);
            for (int x = 1; x <= 5; x++) for (int z = 1; z <= 4; z++)
                h.setBlock(new BlockPos(x, 2, z), Blocks.AIR);
        }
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
            for (int step = 1; step <= 2; step++) {
                h.setBlock(new BlockPos(2, 2 + step, 3), Blocks.STONE);
                walk(player, start.add(0, step, 0));
                h.assertTrue(player.getX() < start.x + 1 && player.getY() == start.y + step,
                        "used the NPC as the next stair from +" + step);
            }
            for (int y = 3; y <= 4; y++) h.setBlock(new BlockPos(2, y, 3), Blocks.AIR);
            // 51/e44 is the raised body next to 51/e52. The 2.1-block step still applies on top of it.
            var body = Bs2Mc.MAP_EVENT.get().create(level, EntitySpawnReason.EVENT);
            body.snapTo(start, 0, 0);
            body.place(MapEventEntity.LYING, 1);
            body.show("死体・血・サイン", 0, 4, 1, true);
            actor.show("$うさぎ", 0, 4, 0, true);
            level.addFreshEntity(body);
            try {
                var onBody = start.add(0, body.getBbHeight(), 0);
                h.assertTrue(onBody.y == start.y + 0.375, "51/e44 should have the same low footprint as 157/e63");
                walk(player, onBody);
                h.assertTrue(player.getX() < start.x + 1 && player.getY() == onBody.y,
                        "stepped from 51/e44 onto the rabbit 51/e52: " + player.position());
            } finally {
                body.discard();
            }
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
            if (dev.bs2mc.data.Bs2Game.files() != null) wardStairs(h, player, actor, start);
        } finally {
            actor.discard();
        }
        h.setBlock(new BlockPos(4, 3, 3), Blocks.STONE);
        h.setBlock(new BlockPos(4, 4, 3), Blocks.STONE);
        walk(player, start);
        h.assertTrue(player.getY() == start.y + 2, "two-block stair assist disabled");
        for (int x = 1; x <= 5; x++) for (int y = 2; y <= 4; y++) h.setBlock(new BlockPos(x, y, 3), Blocks.AIR);
    }

    private static void wardStairs(GameTestHelper h, ServerPlayer player, MapEventEntity actor, Vec3 start) {
        // 67/e65 and 153/e21 have a four-block wall at the edge of their cell.
        for (int y = 3; y <= 6; y++) h.setBlock(new BlockPos(5, y, 3), Blocks.STONE);
        try {
            for (int[] t : new int[][]{{67, 65}, {153, 21}, {157, 63}, {159, 7}, {25, 26}}) {
                var body = StoryData.event(t[0], t[1]).pages().getFirst();
                boolean flat = MapEvents.floorBody(t[0], t[1], body.characterName(), body.characterIndex(), MapEventEntity.BILLBOARD);
                actor.place(flat ? MapEventEntity.LYING : MapEventEntity.BILLBOARD, 1);
                actor.show(body.characterName(), body.characterIndex(), body.direction(), body.pattern(), true);
                actor.look(1, false, false, true, true, false);
                walk(player, start);
                h.assertTrue(player.getX() == start.x + 2 && player.getY() == start.y + 0.375,
                        "wrong footprint on " + t[0] + "/e" + t[1] + ": " + player.position());
                walk(player, player.position());
                h.assertTrue(player.getX() < start.x + 3 && player.getY() == start.y + 0.375,
                        "stepped onto wall from " + t[0] + "/e" + t[1] + ": " + player.position());
            }
        } finally {
            for (int y = 3; y <= 6; y++) h.setBlock(new BlockPos(5, y, 3), Blocks.AIR);
        }
        var doll = StoryData.event(12, 7).pages().getFirst();
        actor.place(MapEventEntity.BILLBOARD, 1);
        actor.show(doll.characterName(), doll.characterIndex(), doll.direction(), doll.pattern(), true);
        actor.look(1, false, false);
        actor.snapTo(start.add(2, 1, 0), 0, 0);
        walk(player, start);
        h.assertTrue(player.getX() < start.x + 1 && player.getY() == start.y, "walked through 12/e7 from the floor");
        walk(player, start.add(0, 1, 0));
        h.assertTrue(player.getX() < start.x + 1 && player.getY() == start.y + 1, "climbed onto 12/e7 from desk height");
        actor.show("", 0, 2, 1, false);
        walk(player, start);
        h.assertTrue(player.getX() == start.x + 2 && player.getY() == start.y, "invisible obstacle after 12/e7");
    }

    private static void walk(ServerPlayer player, Vec3 start) {
        player.snapTo(start, 0, 0);
        player.setOnGround(true);
        player.move(MoverType.SELF, new Vec3(2, 0, 0));
    }

    /** The groups rolled by 8/e29 and 151/e7, on a one-tile lane with room on both sides. */
    private static void corridor(GameTestHelper h, ServerPlayer player) {
        if (dev.bs2mc.data.Bs2Game.files() == null) return;
        var level = h.getLevel();
        BlockPos o = h.absolutePos(BlockPos.ZERO);
        int[] tops = new int[24];
        Arrays.fill(tops, o.getY() + 2);
        var map = new MapLayout(9003, 0, o.getX() - 1, o.getY(), o.getZ(), 4, 6, new int[72], tops, new int[0], false);
        for (int z = 0; z < 12; z++) {
            for (int x = 3; x <= 4; x++) h.setBlock(new BlockPos(x, 2, z), Blocks.STONE);
            for (int x : new int[]{2, 5}) h.setBlock(new BlockPos(x, 3, z), Bs2Mc.SHUT.get());
        }
        player.snapTo(h.absoluteVec(new Vec3(4, 3, 4)), 90, 0);
        var area = new AABB(h.absoluteVec(new Vec3(3, 3, 0)), h.absoluteVec(new Vec3(5, 7, 12)));
        var event = new StoryData.Event(1, "lane", 2, 2, List.of(StoryData.event(8, 29).pages().getFirst()));
        for (int id : new int[]{165, 169}) {
            var troop = StoryData.troop(id);
            var battle = StoryBattle.start(player, map, troop, event, true, true, false);
            h.assertTrue(battle != null, "lost T" + id + " in a corridor");
            try {
                var enemies = level.getEntitiesOfClass(Bs2Enemy.class, area);
                h.assertTrue(enemies.size() == (id == 165 ? 5 : 7), "wrong group size in T" + id);
                for (var enemy : enemies) {
                    var box = enemy.getBoundingBox();
                    h.assertTrue(box.minZ >= player.getZ() && !box.intersects(player.getBoundingBox()),
                            "T" + id + " spawned behind or inside the player: " + enemy + ", player=" + player.position());
                    for (var other : enemies) if (enemy != other)
                        h.assertFalse(box.intersects(other.getBoundingBox()), "overlapping members in T" + id);
                }
            } finally {
                battle.abandon();
            }
        }
    }

    /** Reproduce the flags next to 8/e29 on an old, physically clear deck. Tile 228 closes (36,63). */
    private static void lutwidge(GameTestHelper h, ServerPlayer player) {
        var pass = StoryData.passage(8);
        if (pass == null) return;
        var level = h.getLevel();
        BlockPos o = h.absolutePos(BlockPos.ZERO);
        int[] tops = new int[pass.width() * pass.height()];
        Arrays.fill(tops, o.getY() + 2);
        var map = new MapLayout(8, 79, o.getX() - 70, o.getY(), o.getZ() - 120, pass.width(), pass.height(),
                new int[0], tops, new int[0], true);
        var probe = Bs2Mc.ENEMY.get().create(level, EntitySpawnReason.EVENT);
        for (int z : new int[]{5, 7}) {
            for (int x = 1; x <= 5; x++) {
                h.setBlock(new BlockPos(x, 2, z), Blocks.STONE);
                h.setBlock(new BlockPos(x, 3, z), Blocks.AIR);
            }
            Vec3 from = h.absoluteVec(new Vec3(1.5, 3, z + 0.5));
            Vec3 wanted = from.add(4, 0, 0);
            var at = BattleFooting.at(level, map, 29, from, player.position()).find(probe, wanted, List.of());
            h.assertTrue(at != null && wanted.equals(at) == (z == 5), "wrong side of (36,63) next to 8/e29");
        }
    }

    /** A blocked swing must leave the armed blade and the per-enemy hit timer untouched. */
    private static void meleeAtDoor(GameTestHelper h, ServerPlayer player, MapEventEntity door, boolean art) {
        var level = h.getLevel();
        var start = player.position();
        var enemy = h.spawnWithNoFreeWill(Bs2Mc.ENEMY.get(), new Vec3(4, 3, 5));
        try {
            player.snapTo(h.absoluteVec(new Vec3(4, 3, 2)), 0, 0);
            enemy.getAttribute(Attributes.MAX_HEALTH).setBaseValue(1000);
            enemy.setHealth(1000);
            var source = level.damageSources().playerAttack(player);
            float hp = enemy.getHealth();
            h.assertTrue(player.isWithinEntityInteractionRange(enemy, 0) && player.hasLineOfSight(enemy),
                    "door test needs a reachable enemy with a clear block ray");
            h.assertFalse(enemy.hasLineOfSight(player), "closed gate allowed sight");
            if (art) {
                Hero.learn(player, 117, true);
                Hero.addParam(player, 1, 100);
                Hero.addMp(player, 100);
                player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Bs2Mc.KNIGHT_SWORD.get()));
                h.assertTrue(Skills.use(player, 117), "could not arm skill 117");
            }
            int mp = Hero.mp(player);
            h.assertTrue(!enemy.hurtServer(level, source, 1) && enemy.getHealth() == hp
                    && Hero.mp(player) == mp && Skills.cooling(player, 117) == 0, "hit through a closed door");
            door.show(door.sheet(), door.index(), door.dir(), door.pattern(), false);
            h.assertTrue(enemy.hasLineOfSight(player), "open gate still blocked sight");
            h.assertTrue(enemy.hurtServer(level, source, 1) && enemy.getHealth() < hp
                    && (!art || Hero.mp(player) == mp - 10 && Skills.cooling(player, 117) > 0),
                    "opening the door did not allow the same hit");
        } finally {
            enemy.discard();
            player.snapTo(start, 0, 0);
        }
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
            StoryState state = new StoryState();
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
            h.assertTrue(battle.enemyCondition(0, 0, 1) && !battle.enemyCondition(1, 0, 1)
                    && !battle.enemyCondition(1, 1, 1), "hidden reinforcement was alive or dead");
            h.assertTrue(!battle.enemyCondition(-1, 0, 1) && !battle.enemyCondition(7, 0, 1)
                    && !battle.enemyCondition(0, 2, 1), "unknown slot or enemy test");
            if (dev.bs2mc.data.Bs2Game.files() != null) {
                var first = initialEnemies.getFirst();
                first.addGameMp(-43);
                first.getRandom().setSeed(4096L);
                first.skillHit(level, player, dev.bs2mc.data.Bs2Game.skill(35), dev.bs2mc.rpg.Skills.raw(35));
                h.assertTrue(first.mp() == 7 && first.statesNow().contains(2), "pre-reload MP and poison");
            }
            h.assertTrue(battle.result() < 0 && host.state().battle().revealed().equals(List.of(1)), "335 lost the reinforcement");
            h.assertTrue(host.state().sw(57), "empty slot interrupted the troop page");
            h.assertTrue(battle.enemyCondition(1, 0, 1) && !battle.enemyCondition(1, 1, 1), "335 did not reveal slot 1");
            if (dev.bs2mc.data.Bs2Game.files() != null)
                h.assertTrue(battle.enemyCondition(0, 1, 2) && !battle.enemyCondition(1, 1, 2),
                        "poison condition leaked to an identical reinforcement");
            var enemies = level.getEntitiesOfClass(Bs2Enemy.class, area);
            h.assertTrue(enemies.size() == 2, "missing troop member");
            for (var e : enemies) {
                var box = e.getBoundingBox();
                Vec3 toward = player.position().subtract(e.position()).normalize();
                h.assertTrue(e.getViewYRot(1) == e.getYRot() && e.getViewVector(1).dot(toward) > 0.99,
                        "body and patrol art must face the starter at spawn");
                h.assertTrue(box.minX >= o.getX() + 3 && box.maxX <= o.getX() + 5 && box.minY == o.getY() + 3
                        && level.noCollision(e, box) && !box.intersects(player.getBoundingBox()), "unsafe footing " + box);
            }
            h.assertTrue(!enemies.getFirst().getBoundingBox().intersects(enemies.getLast().getBoundingBox()), "stacked enemies");
        } finally {
            battle.abandon();
        }
        host.state().setSw(57, false);
        host.state().setBattle(host.state().battle().defeated(1, 1));
        var codec = StoryState.TYPE.codecFactory().create(level);
        var saved = codec.encodeStart(NbtOps.INSTANCE, host.state()).getOrThrow();
        host.state = codec.parse(NbtOps.INSTANCE, saved).getOrThrow();
        var resumed = StoryBattle.start(player, map, troop, event, true, true, false, host);
        h.assertTrue(resumed != null, "could not resume a partially defeated troop");
        try {
            var survivor = level.getEntitiesOfClass(Bs2Enemy.class, area).getFirst();
            h.assertTrue(resumed.enemyCondition(0, 0, 1) && !resumed.enemyCondition(1, 0, 1)
                    && resumed.enemyCondition(1, 1, 1), "lost slot 1 death across reload");
            if (dev.bs2mc.data.Bs2Game.files() != null) {
                h.assertTrue(survivor.mp() == 7 && survivor.statesNow().contains(2), "MP or poison lost on story reload");
                survivor.recoverAll();
                var restored = host.state().battle().magic().getFirst();
                h.assertTrue(restored.mp() == 50 && restored.states().effects().isEmpty(), "334 not saved after reload");
            }
            var safe = survivor.position();
            survivor.setHealth(survivor.getMaxHealth() / 2);
            float hp = survivor.getHealth();
            survivor.forceAction(player, Moves.PLAIN_ATTACK);
            h.assertTrue(!survivor.telegraph().none(), "missing attack before fall");
            survivor.setPos(safe.add(-2, -12, 0));
            survivor.setDeltaMovement(-0.2, -1.3, 0);
            survivor.fallDistance = 12;
            h.assertTrue(resumed.result() < 0 && safe.equals(survivor.position()) && survivor.fallDistance == 0
                    && survivor.getDeltaMovement().equals(Vec3.ZERO) && survivor.getHealth() == hp
                    && survivor.telegraph().none(), "survivor fell through the deck or struck after recovery: " + survivor);
            h.assertTrue(resumed.result() < 0 && !host.state().sw(57), "one-shot reinforcement page repeated");
            resumed.command(335, new StoryData.Cmd(335, 0, List.of(1)));
            h.assertTrue(level.getEntitiesOfClass(Bs2Enemy.class, area).size() == 1, "335 respawned a defeated member");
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

        var wanted = h.absoluteVec(new Vec3(4, 3, 2));
        h.assertTrue(wanted.equals(footing.find(probe, wanted, List.of())), "free deck blocked");
        var door = Bs2Mc.MAP_EVENT.get().create(level, EntitySpawnReason.EVENT);
        door.snapTo(h.absoluteVec(new Vec3(4, 3, 3.5)), 0, 0);
        door.place(MapEventEntity.PLANE, 1);
        door.show("!Door1", 0, 2, 1, true);
        level.addFreshEntity(door);
        var sprite = Bs2Mc.MAP_EVENT.get().create(level, EntitySpawnReason.EVENT);
        sprite.snapTo(patrol, 0, 0);
        try {
            h.assertTrue(player.hasLineOfSight(sprite) && !MapEvents.strikeVisible(player, sprite),
                    "a closed event door admitted an opening strike");
            var closed = footing.find(probe, wanted, List.of());
            h.assertTrue(closed != null && closed.z >= o.getZ() + 4, "formation crossed a closed door");
            var fromDoor = BattleFooting.at(level, map, 1, door.position(), player.position());
            var beyond = fromDoor.find(probe, patrol, List.of());
            h.assertTrue(beyond != null && beyond.z < door.getZ(), "formed on the far side from inside a closed door");
            meleeAtDoor(h, player, door, false);
            h.assertTrue(MapEvents.strikeVisible(player, sprite), "open door still blocked an opening strike");
            h.assertTrue(wanted.equals(footing.find(probe, wanted, List.of())), "an open door still split the formation");
            if (dev.bs2mc.data.Bs2Game.files() != null) {
                // 152/e2 occupies a passable tile. Only its live billboard shuts the cell.
                var gate = StoryData.event(152, 2).pages().getFirst();
                door.mapId = 152;
                door.eventId = 2;
                door.place(MapEventEntity.BILLBOARD, 1);
                door.show(gate.characterName(), gate.characterIndex(), gate.direction(), gate.pattern(),
                        MapEvents.blocksPassage(152, gate, gate.through(), gate.characterName(), gate.characterIndex()));
                h.assertFalse(MapEvents.strikeVisible(player, sprite), "opening strike crossed a cell gate");
                h.assertTrue(BattleFooting.at(level, map, 1, door.position(), player.position()).origin().equals(player.position()),
                        "formation started inside the cell gate");
                meleeAtDoor(h, player, door, true);
                h.assertTrue(MapEvents.strikeVisible(player, sprite), "open cell gate kept blocking the patrol");
            }
        } finally {
            door.discard();
        }
        for (int x = 3; x <= 4; x++) h.setBlock(new BlockPos(x, 2, 3), Blocks.AIR);
        var acrossGap = footing.find(probe, wanted, List.of());
        // A 301 with no visible event would aim 6.4 blocks ahead, beyond the missing row.
        var trigger = StoryBattle.start(player, map, troop, null, false, false, false);
        h.assertTrue(trigger != null, "an invisible trigger lost the near bank");
        try {
            var enemy = level.getEntitiesOfClass(Bs2Enemy.class, area).getFirst();
            h.assertTrue(enemy.getBoundingBox().maxZ <= o.getZ() + 3, "the fight appeared on the far bank");
        } finally {
            trigger.abandon();
        }
        for (int x = 3; x <= 4; x++) {
            h.setBlock(new BlockPos(x, 2, 3), Blocks.STONE);
            h.setBlock(new BlockPos(x, 3, 3), Blocks.STONE_SLAB);
        }
        var acrossRail = footing.find(probe, wanted, List.of());
        for (int x = 3; x <= 4; x++) h.setBlock(new BlockPos(x, 3, 3), Blocks.AIR);
        h.assertTrue(acrossGap != null && acrossGap.z >= o.getZ() + 4 && acrossRail != null && acrossRail.z >= o.getZ() + 4,
                "formation crossed a gap or low rail: wanted=" + wanted + ", gap=" + acrossGap + ", rail=" + acrossRail);
        var lower = patrol.add(0, -6, 0);
        probe.snapTo(lower, 0, 0);
        int cell = map.cellX(probe.getBlockX()) + map.cellY(probe.getBlockZ()) * map.width();
        tops[cell] -= 6;
        h.assertTrue(footing.track(probe, patrol, List.of()) != null && probe.position().equals(lower),
                "ordinary descent to a mapped floor was mistaken for a fall");
        tops[cell] += 6;
        Vec3 start = player.position();
        player.snapTo(patrol, 0, 0);
        var returned = footing.track(probe, patrol, List.of());
        h.assertTrue(returned != null && returned.equals(probe.position()) && returned.y == patrol.y
                && !probe.getBoundingBox().intersects(player.getBoundingBox()), "returned inside the player");
        player.snapTo(start, 0, 0);

        // A ledge catches the mob exactly two blocks down. A real mapped descent remains valid.
        for (int x = 3; x <= 4; x++) for (int z = 5; z <= 6; z++) h.setBlock(new BlockPos(x, 4, z), Blocks.STONE);
        var deck = patrol.add(0, 2, 0);
        var raised = BattleFooting.at(level, map, 1, deck, start);
        probe.snapTo(wanted.add(0, 0.5, 0), 0, 0);
        probe.move(MoverType.SELF, new Vec3(0, -1, 0));
        h.assertTrue(probe.onGround() && probe.position().equals(wanted), "missed the lower ledge");
        h.assertTrue(raised.track(probe, deck, List.of()).equals(wanted), "rejected the mapped step down");
        Arrays.fill(tops, o.getY() + 4);
        h.assertTrue(deck.equals(raised.track(probe, deck, List.of())) && probe.position().equals(deck),
                "stayed on an unmapped ledge under the bridge");
        Arrays.fill(tops, o.getY() + 2);
        for (int x = 3; x <= 4; x++) for (int z = 5; z <= 6; z++) h.setBlock(new BlockPos(x, 4, z), Blocks.AIR);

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
