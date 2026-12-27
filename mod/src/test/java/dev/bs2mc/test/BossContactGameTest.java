package dev.bs2mc.test;

import dev.bs2mc.Bs2Mc;
import dev.bs2mc.combat.PlayerCombat;
import dev.bs2mc.data.Bs2Game;
import dev.bs2mc.data.SkillData;
import dev.bs2mc.entity.Bs2Enemy;
import dev.bs2mc.entity.EnemyStatus;
import dev.bs2mc.rpg.Hero;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BooleanSupplier;
import net.minecraft.world.entity.Entity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.FunctionGameTestInstance;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestData;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;
import net.neoforged.neoforge.registries.RegisterEvent;

/** Only loaded by the isolated combat test run. No registration in the mod's main sources. */
@EventBusSubscriber(modid = Bs2Mc.MODID)
public final class BossContactGameTest {
    private static final Identifier RESERVE = Identifier.fromNamespaceAndPath(Bs2Mc.MODID, "combat_reserve");
    private static final Identifier VOLLEY = Identifier.fromNamespaceAndPath(Bs2Mc.MODID, "combat_volley");
    private static final Identifier PAIRED = Identifier.fromNamespaceAndPath(Bs2Mc.MODID, "combat_paired");
    private static final Identifier FLEE = Identifier.fromNamespaceAndPath(Bs2Mc.MODID, "combat_flee");
    private static final Identifier ADVANCE = Identifier.fromNamespaceAndPath(Bs2Mc.MODID, "boss_advance");
    private static final Identifier SHOCK = Identifier.fromNamespaceAndPath(Bs2Mc.MODID, "boss_wave_wall");
    private static final Identifier COVER = Identifier.fromNamespaceAndPath(Bs2Mc.MODID, "combat_cover");
    private static final Identifier STANCE = Identifier.fromNamespaceAndPath(Bs2Mc.MODID, "combat_stance");
    private static final Identifier DUO = Identifier.fromNamespaceAndPath(Bs2Mc.MODID, "combat_duo");
    private static final Identifier GATE = Identifier.fromNamespaceAndPath(Bs2Mc.MODID, "combat_gate");
    private static final Identifier BOTTLE = Identifier.fromNamespaceAndPath(Bs2Mc.MODID, "combat_bottle");
    private static final Identifier FLANK = Identifier.fromNamespaceAndPath(Bs2Mc.MODID, "combat_flank");
    private static final Identifier SOLDIER = Identifier.fromNamespaceAndPath(Bs2Mc.MODID, "combat_soldier");
    private static final Identifier ID = Identifier.fromNamespaceAndPath(Bs2Mc.MODID, "boss_two_victims");

    private static final Identifier PENDING = Identifier.fromNamespaceAndPath(Bs2Mc.MODID, "boss_pending_hp");
    private static final Identifier CYCLE = Identifier.fromNamespaceAndPath(Bs2Mc.MODID, "boss_charge_cycle");

    @SubscribeEvent
    public static void functions(RegisterEvent event) {
        event.register(Registries.TEST_FUNCTION, RESERVE, () -> BossContactGameTest::reserve);
        event.register(Registries.TEST_FUNCTION, VOLLEY, () -> BossContactGameTest::volley);
        event.register(Registries.TEST_FUNCTION, PAIRED, () -> BossContactGameTest::paired);
        event.register(Registries.TEST_FUNCTION, FLEE, () -> BossContactGameTest::flee);
        event.register(Registries.TEST_FUNCTION, ADVANCE, () -> BossContactGameTest::advance);
        event.register(Registries.TEST_FUNCTION, SHOCK, () -> BossContactGameTest::waveWall);
        event.register(Registries.TEST_FUNCTION, COVER, () -> BossContactGameTest::lowCover);
        event.register(Registries.TEST_FUNCTION, STANCE, () -> BossContactGameTest::stance);
        event.register(Registries.TEST_FUNCTION, DUO, () -> BossContactGameTest::spreadScratches);
        event.register(Registries.TEST_FUNCTION, GATE, () -> BossContactGameTest::closeOnLeap);
        event.register(Registries.TEST_FUNCTION, BOTTLE, () -> BossContactGameTest::patrolFlask);
        event.register(Registries.TEST_FUNCTION, FLANK, () -> BossContactGameTest::flank);
        event.register(Registries.TEST_FUNCTION, SOLDIER, () -> BossContactGameTest::patrolCycle);
        event.register(Registries.TEST_FUNCTION, ID, () -> BossContactGameTest::run);
        event.register(Registries.TEST_FUNCTION, PENDING, () -> BossContactGameTest::pending);
        event.register(Registries.TEST_FUNCTION, CYCLE, () -> BossContactGameTest::cycle);
    }

    @SubscribeEvent
    public static void register(RegisterGameTestsEvent event) {
        event.registerTest(RESERVE, new FunctionGameTestInstance(ResourceKey.create(Registries.TEST_FUNCTION, RESERVE),
                new TestData<>(event.registerEnvironment(RESERVE), Identifier.withDefaultNamespace("empty"), 85, 0, true)));
        if (Boolean.parseBoolean(System.getProperty("bs2mc.patrolVolley", "true")))
            event.registerTest(VOLLEY, new FunctionGameTestInstance(ResourceKey.create(Registries.TEST_FUNCTION, VOLLEY),
                    new TestData<>(event.registerEnvironment(VOLLEY), Identifier.withDefaultNamespace("empty"), 135, 0, true)));
        if (Boolean.parseBoolean(System.getProperty("bs2mc.pairedTempo", "true"))
                && Boolean.parseBoolean(System.getProperty("bs2mc.flurry", "true")) && !Boolean.getBoolean("bs2mc.pressure"))
            event.registerTest(PAIRED, new FunctionGameTestInstance(ResourceKey.create(Registries.TEST_FUNCTION, PAIRED),
                    new TestData<>(event.registerEnvironment(PAIRED), Identifier.withDefaultNamespace("empty"), 145, 0, true)));
        if (Boolean.parseBoolean(System.getProperty("bs2mc.patrolActions", "true")))
            event.registerTest(FLEE, new FunctionGameTestInstance(ResourceKey.create(Registries.TEST_FUNCTION, FLEE),
                    new TestData<>(event.registerEnvironment(FLEE), Identifier.withDefaultNamespace("empty"), 100, 0, true)));
        if (Boolean.parseBoolean(System.getProperty("bs2mc.bossArena", "true")))
            event.registerTest(SHOCK, new FunctionGameTestInstance(ResourceKey.create(Registries.TEST_FUNCTION, SHOCK),
                    new TestData<>(event.registerEnvironment(SHOCK), Identifier.withDefaultNamespace("empty"), 130, 0, true)));
        if (Boolean.parseBoolean(System.getProperty("bs2mc.bossAdvance", "true"))
                && Boolean.parseBoolean(System.getProperty("bs2mc.bossArena", "true"))
                && Boolean.parseBoolean(System.getProperty("bs2mc.flurry", "true")))
            event.registerTest(ADVANCE, new FunctionGameTestInstance(ResourceKey.create(Registries.TEST_FUNCTION, ADVANCE),
                    new TestData<>(event.registerEnvironment(ADVANCE), Identifier.withDefaultNamespace("empty"), 140, 0, true)));
        event.registerTest(PENDING, new FunctionGameTestInstance(ResourceKey.create(Registries.TEST_FUNCTION, PENDING),
                new TestData<>(event.registerEnvironment(PENDING), Identifier.withDefaultNamespace("empty"), 90, 0, true)));
        event.registerTest(CYCLE, new FunctionGameTestInstance(ResourceKey.create(Registries.TEST_FUNCTION, CYCLE),
                new TestData<>(event.registerEnvironment(CYCLE), Identifier.withDefaultNamespace("empty"), 245, 0, true)));
        if (Boolean.parseBoolean(System.getProperty("bs2mc.patrolActions", "true")))
            event.registerTest(COVER, new FunctionGameTestInstance(ResourceKey.create(Registries.TEST_FUNCTION, COVER),
                    new TestData<>(event.registerEnvironment(COVER), Identifier.withDefaultNamespace("empty"), 145, 0, true)));
        if (Boolean.parseBoolean(System.getProperty("bs2mc.patrolActions", "true")))
            event.registerTest(STANCE, new FunctionGameTestInstance(ResourceKey.create(Registries.TEST_FUNCTION, STANCE),
                    new TestData<>(event.registerEnvironment(STANCE), Identifier.withDefaultNamespace("empty"), 145, 0, true)));
        if (Boolean.parseBoolean(System.getProperty("bs2mc.patrolActions", "true")))
            event.registerTest(DUO, new FunctionGameTestInstance(ResourceKey.create(Registries.TEST_FUNCTION, DUO),
                    new TestData<>(event.registerEnvironment(DUO), Identifier.withDefaultNamespace("empty"), 145, 0, true)));
        if (Boolean.parseBoolean(System.getProperty("bs2mc.patrolActions", "true")))
            event.registerTest(GATE, new FunctionGameTestInstance(ResourceKey.create(Registries.TEST_FUNCTION, GATE),
                    new TestData<>(event.registerEnvironment(GATE), Identifier.withDefaultNamespace("empty"), 145, 0, true)));
        if (Boolean.parseBoolean(System.getProperty("bs2mc.patrolActions", "true")))
            event.registerTest(BOTTLE, new FunctionGameTestInstance(ResourceKey.create(Registries.TEST_FUNCTION, BOTTLE),
                    new TestData<>(event.registerEnvironment(BOTTLE), Identifier.withDefaultNamespace("empty"), 145, 0, true)));
        if (Boolean.parseBoolean(System.getProperty("bs2mc.groupApproach", "true")))
            event.registerTest(FLANK, new FunctionGameTestInstance(ResourceKey.create(Registries.TEST_FUNCTION, FLANK),
                    new TestData<>(event.registerEnvironment(FLANK), Identifier.withDefaultNamespace("empty"), 145, 0, true)));
        if (Boolean.parseBoolean(System.getProperty("bs2mc.patrolActions", "true")))
            event.registerTest(SOLDIER, new FunctionGameTestInstance(ResourceKey.create(Registries.TEST_FUNCTION, SOLDIER),
                    new TestData<>(event.registerEnvironment(SOLDIER), Identifier.withDefaultNamespace("empty"), 145, 0, true)));
        event.registerTest(ID, new FunctionGameTestInstance(ResourceKey.create(Registries.TEST_FUNCTION, ID),
                new TestData<>(event.registerEnvironment(ID), Identifier.withDefaultNamespace("empty"), 120, 0, true)));
    }

    private static Vec3 platform(GameTestHelper h, HashMap<BlockPos, BlockState> old) {
        var origin = h.absolutePos(BlockPos.ZERO);
        int x = 8 - (origin.getX() & 15), z = 8 - (origin.getZ() & 15);
        for (var pos : BlockPos.betweenClosed(new BlockPos(x - 5, 7, z - 5), new BlockPos(x + 5, 7, z + 5))) {
            old.put(pos.immutable(), h.getBlockState(pos));
            h.setBlock(pos, Blocks.STONE);
        }
        return new Vec3(x + .5, 8, z + .5);
    }

    private static void run(GameTestHelper h) {
        var old = new HashMap<BlockPos, BlockState>();
        var center = platform(h, old);
        var boss = h.spawn(Bs2Mc.ENEMY.get(), center);
        var first = Bs2McGameTests.survivalPlayerInLevel(h, center.add(1.45, 0, 0));
        var second = Bs2McGameTests.survivalPlayerInLevel(h, center.add(-1.45, 0, 0));
        boss.setBoss(true);
        var rays = new SkillData(144, "rays", 1, "32", 0, 2, 5, 0, 2, "");
        boss.forceAction(first, rays);
        h.assertTrue(boss.parts().size() == 8, "eight rays");
        boss.breakEnemy();
        h.assertTrue(boss.parts().isEmpty() && boss.telegraph().none(), "Break must clear every area");
        boss.forceAction(first, rays);
        var end = boss.parts().getFirst().end();
        boss.setTarget(second);
        h.onEachTick(() -> {
            if (h.getLevel().getGameTime() < end) return;
            try {
                for (var p : List.of(first, second)) {
                    double unit = 32.0 * p.getMaxHealth() / Hero.params(p)[0];
                    double lost = p.getMaxHealth() - p.getHealth();
                    h.assertTrue(lost > 0, "no damage on one player");
                    if (Boolean.parseBoolean(System.getProperty("bs2mc.bossWaves", "true")))
                        h.assertTrue(lost <= unit + .001, "duplicate hit: " + lost + " expected at most " + unit);
                    else h.assertTrue(lost > unit + .001, "baseline overlap was not reproduced");
                }
                h.assertTrue(boss.parts().isEmpty(), "all rays spent");
                if (Bs2Game.enemy(1) != null) weapons(h, boss, first);
                swappedDuel(h, boss, first, second);
                if (Boolean.getBoolean("bs2mc.pressure")) group(h, center, first);
                h.succeed();
            } finally {
                boss.discard();
                for (var p : List.of(first, second)) h.getLevel().getServer().getPlayerList().remove(p);
                old.forEach(h::setBlock);
            }
        });
    }

    /** T613 slot zero becomes E557. The last special is still on cooldown on the old body. */
    private static void swappedDuel(GameTestHelper h, Bs2Enemy boss, ServerPlayer first, ServerPlayer second) {
        h.assertTrue(boss.setEnemy(556, true), "missing E556");
        boss.restoreStatus(new EnemyStatus(556, .75F, 1, 0, 3, List.of(), List.of()));
        boss.forceAction(first, Bs2Game.skill(977));
        h.assertTrue(!boss.telegraph().none(), "old form must be winding up");
        boss.transform(557);
        var saved = boss.battleStatus(556);
        h.assertTrue(boss.enemyId() == 557 && boss.telegraph().none() && boss.parts().isEmpty(),
                "swap must remove the old attack");
        h.assertTrue(saved.turn() == 3 && Math.abs(saved.health() - .75F) < .001F,
                "swap must keep the unfinished slot and HP fraction");
        boss.forceAction(second, Bs2Game.skill(976));
        h.assertTrue(boss.getTarget() == second, "stale target");
        if (Boolean.parseBoolean(System.getProperty("bs2mc.bossDecisions", "true"))) {
            h.assertTrue(boss.parts().size() == 1 && boss.parts().getFirst().shape() == 3,
                    "new form should declare the thrust immediately");
        } else h.assertTrue(boss.parts().isEmpty(), "baseline should inherit the old cooldown");
        boss.transform(556);
        h.assertTrue(boss.parts().isEmpty() && boss.telegraph().none(), "reverse swap kept an area");
    }

    /** Check the actual equipped stats and basic formula before spread and the one-point damage floor. */
    private static void weapons(GameTestHelper h, Bs2Enemy enemy, ServerPlayer player) {
        int original = Hero.of(player).actor();
        try {
            Hero.becomeActor(player, 3);
            boolean trial = Boolean.parseBoolean(System.getProperty("bs2mc.weaponAttack", "true"));
            for (double[] row : new double[][]{{1, 52, 68, 72, 98}, {184, 44, 2 * 54 * 54 / 112.0, 64, 82}, {3, 12, 24.3, 32, 39.675}}) {
                h.assertTrue(enemy.setEnemy((int) row[0], true), "missing enemy " + row[0]);
                Hero.equip(player, 0, 112);
                double basic = enemy.playerBlowBase(player);
                h.assertTrue(Math.abs(basic - row[trial ? 2 : 1]) < .001, "W112 against E" + row[0] + ": " + basic);
                Hero.equip(player, 0, 113);
                double upgraded = enemy.playerBlowBase(player);
                h.assertTrue(Math.abs(upgraded - row[trial ? 4 : 3]) < .001 && upgraded > basic, "W113 against E" + row[0] + ": " + upgraded);
            }
        } finally {
            Hero.becomeActor(player, original);
        }
    }

    /** Force five declarations on one tick to isolate impact scheduling from the two-attacker admission rule. */
    private static void group(GameTestHelper h, Vec3 center, ServerPlayer player) {
        var attackers = new ArrayList<Bs2Enemy>();
        try {
            for (int i = 0; i < 5; i++) {
                var e = h.spawn(Bs2Mc.ENEMY.get(), center.add(0, 0, i - 2));
                attackers.add(e);
                e.forceAction(player, new SkillData(1, "swing", 1, "32", 0, 1, 1, 0, 1, ""));
                h.assertTrue(!e.telegraph().none(), "missing warning " + i);
            }
            var times = attackers.stream().mapToLong(e -> e.telegraph().end()).sorted().toArray();
            for (int i = 1; i < times.length; i++)
                h.assertTrue(times[i] - times[i - 1] >= PlayerCombat.EVADE_COOLDOWN, "overlap at " + i);
        } finally {
            attackers.forEach(Bs2Enemy::discard);
        }
    }

    /** T615: out of reach, E558 queues S989. At exactly half HP the only admissible move is S991. */
    private static void pending(GameTestHelper h) {
        var old = new HashMap<BlockPos, BlockState>();
        var center = platform(h, old);
        var enemy = h.spawn(Bs2Mc.ENEMY.get(), center);
        h.assertTrue(enemy.setEnemy(558, true), "missing E558");
        enemy.setBoss(true);
        var player = Bs2McGameTests.survivalPlayerInLevel(h, center.add(16, 0, 0));
        enemy.setTarget(player);
        var near = h.absoluteVec(center.add(3, 0, 0));
        h.onEachTick(() -> {
            boolean cleanup = true;
            try {
                if (h.getTick() < 10) {
                    h.assertTrue(enemy.parts().isEmpty(), "premature attack from outside the arena");
                    cleanup = false;
                    return;
                }
                if (h.getTick() == 10) {
                    enemy.setHealth(enemy.getMaxHealth() / 2);
                    player.teleportTo(near.x, near.y, near.z);
                    player.setDeltaMovement(Vec3.ZERO);
                }
                h.assertTrue(h.getTick() < 80, "no action after closing in");
                if (enemy.parts().isEmpty()) {
                    cleanup = false;
                    return;
                }
                h.assertTrue(enemy.parts().getFirst().shape() == 2, "old sweep retained after HP threshold");
                h.assertTrue(enemy.battleStatus(558).turn() == 1, "replacement spent an extra action");
                h.succeed();
            } finally {
                if (cleanup) {
                    enemy.discard();
                    h.getLevel().getServer().getPlayerList().remove(player);
                    old.forEach(h::setBlock);
                }
            }
        });
    }

    /** Restore the sixth action, require the real AI to prepare 34, then spend it on one fourteen-part S778. */
    private static void cycle(GameTestHelper h) {
        h.assertTrue(Bs2Game.enemy(489) != null, "E489 requires the BS2 data export");
        boolean decisions = Boolean.parseBoolean(System.getProperty("bs2mc.bossDecisions", "true"));
        var old = new HashMap<BlockPos, BlockState>();
        var center = platform(h, old);
        var enemy = h.spawn(Bs2Mc.ENEMY.get(), center);
        var player = Bs2McGameTests.survivalPlayerInLevel(h, center.add(4, 0, 0));
        enemy.setEnemy(489, true);
        enemy.setBoss(true);
        enemy.restoreStatus(new EnemyStatus(489, 1, 1, 0, 6, List.of(), List.of()));
        enemy.setTarget(player);
        var safe = h.absoluteVec(center.add(4, 16, 0));
        h.onEachTick(new Runnable() {
            boolean prepared, announced;
            @Override public void run() {
                boolean cleanup = true;
                try {
                    int turn = enemy.battleStatus(489).turn();
                    h.assertTrue(h.getTick() < 230, "cycle stopped at " + turn + " " + enemy.phase());
                    if (!decisions && !enemy.parts().isEmpty()) {
                        h.assertTrue(turn == 6 && !enemy.statesNow().contains(34) && enemy.parts().size() == 14,
                                "baseline must reproduce the unprepared S778");
                        h.succeed();
                        return;
                    }
                    if (turn == 7) {
                        h.assertTrue(enemy.statesNow().contains(34), "missing charge on seventh action");
                        prepared = true;
                        if (!announced && !enemy.parts().isEmpty()) {
                            h.assertTrue(enemy.parts().size() == 14, "wrong release for state 34");
                            announced = true;
                        }
                    }
                    if (announced) {
                        // Avoid killing a level-one mock player. Keep it alive above the fixed wave until recovery.
                        player.teleportTo(safe.x, safe.y, safe.z);
                        player.setDeltaMovement(Vec3.ZERO);
                    }
                    if (turn == 8) {
                        h.assertTrue(prepared && announced && enemy.parts().isEmpty(), "incomplete charged move");
                        h.assertTrue(!enemy.statesNow().contains(34), "spent charge still overrides the next cycle");
                        enemy.selfBuff(h.getLevel(), Bs2Game.skill(777));
                        h.assertTrue(enemy.statesNow().contains(34), "second charge missing");
                        enemy.breakEnemy();
                        h.assertTrue(!enemy.statesNow().contains(34) && enemy.battleStatus(489).turn() == 8,
                                "Break must cancel a preparation without spending a turn");
                        h.succeed();
                    } else cleanup = false;
                } finally {
                    if (cleanup) {
                        enemy.discard();
                        h.getLevel().getServer().getPlayerList().remove(player);
                        old.forEach(h::setBlock);
                    }
                }
            }
        });
    }

    /** DLC E502/S782. A waist-high block stops a locked shot while the shooter still sees the player's eyes. */
    private static void lowCover(GameTestHelper helper) {
        if (dev.bs2mc.data.Bs2Game.enemy(502) == null) { helper.succeed(); return; }
        var room = new GroupRoom(helper);
        var player = room.player(10.5, 7.5);
        var shooter = room.patrol(4.5, 7.5);
        shooter.setEnemy(502, true);
        shooter.setBoss(false);
        shooter.matchFieldHeight(1.5F);
        shooter.forceAction(player, dev.bs2mc.data.Bs2Game.skill(782));
        var initial = shooter.telegraph();
        boolean[] blocked = {false};
        room.run(100, () -> {
            long left = initial.end() - helper.getLevel().getGameTime();
            if (left > 10) return false;
            if (!blocked[0]) {
                helper.assertTrue(initial.covers(player.getX(), player.getZ(), .3), "E502 shot not initially clear");
                room.block(7, 8, 7, Blocks.STONE.defaultBlockState());
                helper.assertTrue(shooter.hasLineOfSight(player), "expected eye-level sight over the low block");
                blocked[0] = true;
                return false;
            }
            if (shooter.phase() == Bs2Enemy.Phase.WINDUP) {
                var shown = shooter.telegraph();
                helper.assertTrue(shown.radius() < 3 && Math.abs(shown.aim() - initial.aim()) < .001, "line crossed cover or tracked late");
                if (left == 6) {
                    room.block(7, 8, 7, Blocks.AIR.defaultBlockState());
                    player.teleportTo(player.getX(), player.getY(), player.getZ() + 1.5);
                }
                return false;
            }
            helper.assertTrue(player.getHealth() == player.getMaxHealth(), "shot hit outside the shortened warning");
            return true;
        });
    }

    /** T310: a counter is a single, visible reaction inside the hero's turn. */
    private static void stance(GameTestHelper helper) {
        if (Bs2Game.enemy(271) == null) { helper.succeed(); return; }
        var room = new GroupRoom(helper);
        var player = room.player(9.5, 7.5);
        var enemy = room.patrol(7.5, 7.5);
        enemy.setEnemy(271, true);
        enemy.setBoss(true);
        enemy.setTarget(player);
        enemy.selfBuff(helper.getLevel(), Bs2Game.skill(21));
        int turn = enemy.battleStatus(271).turn();
        room.run(80, new BooleanSupplier() {
            boolean hit;
            public boolean getAsBoolean() {
                if (!hit) {
                    enemy.hurtServer(helper.getLevel(), helper.getLevel().damageSources().playerAttack(player), 1);
                    helper.assertTrue(enemy.phase() == Bs2Enemy.Phase.WINDUP && !enemy.telegraph().none(), "counter missing");
                    helper.assertTrue(enemy.telegraph().end() - helper.getLevel().getGameTime() >= 12, "counter too short");
                    hit = true;
                    return false;
                }
                if (enemy.phase() == Bs2Enemy.Phase.WINDUP) return false;
                helper.assertTrue(enemy.phase() == Bs2Enemy.Phase.RECOVER, "expected recovery");
                helper.assertTrue(enemy.battleStatus(271).turn() == turn, "counter spent a turn");
                return true;
            }
        });
    }

    /** E126's two random scratches should warn both players without replacing the original chase target. */
    private static void spreadScratches(GameTestHelper helper) {
        if (dev.bs2mc.data.Bs2Game.enemy(126) == null) { helper.succeed(); return; }
        var room = new GroupRoom(helper);
        var one = room.player(9.5, 7.5);
        var two = room.player(4.5, 7.5);
        var enemy = room.patrol(7.5, 7.5);
        enemy.setEnemy(126, true);
        enemy.forceAction(one, dev.bs2mc.data.Bs2Game.skill(67));
        boolean[] dodged = {false};
        room.run(75, () -> {
            var warning = enemy.telegraph();
            long tick = helper.getLevel().getGameTime();
            if (enemy.blowsLeft() == 2) {
                helper.assertTrue(warning.covers(one.getX(), one.getZ(), .3), "wrong opener");
                if (!dodged[0] && warning.end() - tick <= 3) dodged[0] = PlayerCombat.evade(one, tick);
                return false;
            }
            helper.assertTrue(dodged[0] && enemy.getTarget() == one && enemy.blowsLeft() == 1,
                    "a dodge ended the combo or moved aggro");
            helper.assertTrue(warning.covers(two.getX(), two.getZ(), .3) && !warning.covers(one.getX(), one.getZ(), .3),
                    "second scratch did not switch sides");
            return true;
        });
    }

    /** T175, natural S65. Move once before publishing the second warning. */
    private static void advance(GameTestHelper helper) {
        if (Bs2Game.enemy(11) == null) { helper.succeed(); return; }
        var room = new GroupRoom(helper);
        var target = room.player(8.5, 7.5);
        var boss = room.patrol(4.5, 7.5);
        boss.setEnemy(11, true);
        boss.setBoss(true);
        boss.setTarget(target);
        double[] first = {Double.NaN};
        boolean[] dodged = {false};
        room.run(120, () -> {
            var mark = boss.telegraph();
            if (mark.none()) return false;
            if (boss.blowsLeft() == 2) {
                if (Double.isNaN(first[0])) first[0] = mark.x();
                helper.assertTrue(Math.abs(mark.x() - first[0]) < .001, "first warning moved");
                long now = helper.getLevel().getGameTime();
                if (!dodged[0] && mark.end() - now <= 3) dodged[0] = PlayerCombat.evade(target, now);
                return false;
            }
            helper.assertTrue(dodged[0] && boss.blowsLeft() == 1, "missing second bite");
            helper.assertTrue(Math.abs(mark.x() - first[0] - .5 * Bs2Enemy.BLOCKS_PER_METER) < .01
                    && Math.abs(mark.x() - boss.getX()) < .01, "second warning did not start at the new position");
            return true;
        });
    }

    private static void waveWall(GameTestHelper helper) {
        var room = new GroupRoom(helper);
        var covered = room.player(10.5, 7.5);
        var exposed = room.player(4.5, 4.5);
        var boss = room.patrol(4.5, 7.5);
        boss.setBoss(true);
        boss.forceAction(covered, new SkillData(37, "quake", 1, "32", 0, 2, 2, 0, 1, ""));
        var warning = boss.parts().getFirst();
        helper.assertTrue(warning.covers(covered.getX(), covered.getZ(), .3)
                && warning.covers(exposed.getX(), exposed.getZ(), .3), "both players must start in the wave");
        for (int y = 8; y <= 11; y++) room.block(7, y, 7, Blocks.STONE.defaultBlockState());
        // The boss can see around the wall, the announced origin cannot.
        boss.setPos(boss.getX(), boss.getY(), boss.getZ() + 4);
        room.run(110, () -> {
            if (helper.getLevel().getGameTime() < warning.end()) return false;
            helper.assertTrue(boss.hasLineOfSight(covered), "wrong wall position");
            helper.assertTrue(covered.getHealth() == covered.getMaxHealth(), "wave went through the wall");
            helper.assertTrue(exposed.getHealth() < exposed.getMaxHealth(), "open side missed");
            return true;
        });
    }

    /** A gate closing after E125's warning must stop both the monster and its damage. */
    private static void closeOnLeap(GameTestHelper helper) {
        if (dev.bs2mc.data.Bs2Game.enemy(125) == null) { helper.succeed(); return; }
        var room = new GroupRoom(helper);
        var player = room.player(10.5, 7.5);
        var enemy = room.patrol(4.5, 7.5);
        enemy.setEnemy(125, true);
        enemy.setTarget(player);
        var start = enemy.position();
        boolean[] closed = {false};
        room.run(100, () -> {
            if (!closed[0]) {
                var warning = enemy.telegraph();
                if (warning.none()) return false;
                helper.assertTrue(warning.zone().shape() == dev.bs2mc.combat.AttackZone.Shape.LINE
                        && warning.covers(player.getX(), player.getZ(), .3), "missing leap warning");
                for (int y = 8; y < 12; y++) room.block(8, y, 7, Blocks.STONE.defaultBlockState());
                closed[0] = true;
                return false;
            }
            if (enemy.phase() == Bs2Enemy.Phase.WINDUP) return false;
            helper.assertTrue(enemy.getX() > start.x + 1 && enemy.getX() < start.x + 3.5
                    && player.getHealth() == player.getMaxHealth(), "leap crossed the closed gate or failed to move");
            return true;
        });
    }

    /** E11 and E15 expose their actual hit count. E13 can only finish one flask until a rest. */
    private static void patrolFlask(GameTestHelper helper) {
        if (dev.bs2mc.data.Bs2Game.enemy(13) == null) { helper.succeed(); return; }
        var room = new GroupRoom(helper);
        var player = room.player(9.5, 7.5);
        var enemy = room.patrol(6.5, 7.5);
        var bottle = dev.bs2mc.data.Bs2Game.skill(372);
        enemy.setEnemy(11, true);
        enemy.forceAction(player, dev.bs2mc.data.Bs2Game.skill(65));
        helper.assertTrue(enemy.blowsLeft() == 2, "dog bite count");
        enemy.cancelWindup();
        enemy.setEnemy(15, true);
        enemy.forceAction(player, dev.bs2mc.data.Bs2Game.skill(70));
        helper.assertTrue(enemy.blowsLeft() == 3, "peck count");
        enemy.cancelWindup();
        enemy.setEnemy(13, true);
        enemy.setHealth(.25F * enemy.getMaxHealth());
        enemy.forceAction(player, bottle);
        enemy.cancelWindup();
        enemy.forceAction(player, bottle);
        int[] round = {0};
        room.run(120, () -> {
            if (enemy.phase() == Bs2Enemy.Phase.WINDUP) return false;
            helper.assertTrue(enemy.phase() == Bs2Enemy.Phase.RECOVER, "flask interrupted");
            double hp = enemy.getHealth() / enemy.getMaxHealth();
            helper.assertTrue(Math.abs(hp - (round[0] == 1 ? .25 : .45)) < .001, "flask hp " + hp);
            if (++round[0] == 3) return true;
            if (round[0] == 2) enemy.backHome(enemy.position(), 0);
            enemy.setHealth(.25F * enemy.getMaxHealth());
            enemy.forceAction(player, bottle);
            return false;
        });
    }

    /** E1 closes head-on. Two E2s closing from behind it should choose opposite sides of the same player. */
    private static void flank(GameTestHelper helper) {
        var room = new GroupRoom(helper);
        var player = room.player(11.5, 7.5);
        var lead = room.patrol(6.5, 7.5);
        var left = room.patrol(4.5, 6.5);
        var right = room.patrol(4.5, 8.5);
        lead.setEnemy(1, true);
        left.setEnemy(2, true);
        right.setEnemy(2, true);
        var group = List.of(lead, left, right);
        for (var member : group) member.setTarget(player);
        var start = left.position();
        boolean[] separated = {false};
        room.run(75, () -> {
            if (lead.tickCount < 3) return false;
            var a = left.getNavigation().getPath();
            var b = right.getNavigation().getPath();
            if (a != null && b != null && a.canReach() && b.canReach()) {
                var x = a.getEntityPosAtNode(left, a.getNodeCount() - 1);
                var y = b.getEntityPosAtNode(right, b.getNodeCount() - 1);
                if (x.z < player.getZ() - 1 && y.z > player.getZ() + 1) separated[0] = true;
            }
            helper.assertTrue(group.stream().filter(m -> !m.telegraph().none()).count() <= 2,
                    "flanking bypassed the per-player attack cap");
            if (!separated[0] || left.distanceToSqr(start) < 1 || lead.telegraph().none()) return false;
            helper.assertTrue(group.stream().allMatch(m -> m.getTarget() == player), "lost the player while spreading");
            return true;
        });
    }


    /** A saved E8 must not replay its wait. E3 can lose its self preparation without losing a troop state. */
    private static void patrolCycle(GameTestHelper helper) {
        if (dev.bs2mc.data.Bs2Game.enemy(8) == null) { helper.succeed(); return; }
        var room = new GroupRoom(helper);
        var player = room.player(11.5, 7.5);
        var soldier = room.patrol(4.5, 5.5);
        var restored = room.patrol(4.5, 8.5);
        var knight = room.patrol(7.5, 7.5);
        soldier.setEnemy(8, true);
        restored.setEnemy(8, true);
        knight.setEnemy(3, true);
        for (var member : List.of(soldier, restored, knight)) member.setNoAi(true);
        room.run(10, () -> {
            var game = helper.getLevel();
            soldier.forceAction(player, dev.bs2mc.data.Bs2Game.skill(7));
            var saved = soldier.battleStatus(8);
            helper.assertTrue(saved.turn() == 2, "wait did not advance the soldier's turn");
            restored.restoreStatus(saved);
            restored.forceAction(player, dev.bs2mc.data.Bs2Game.skill(60));
            restored.cancelWindup();
            helper.assertTrue(restored.battleStatus(8).turn() == 2, "interruption changed the restored turn");
            restored.backHome(restored.position(), 0);
            helper.assertTrue(restored.battleStatus(8).turn() == 1, "a fresh encounter resumed an old turn");

            knight.selfBuff(game, dev.bs2mc.data.Bs2Game.skill(54));
            helper.assertTrue(knight.statesNow().contains(31), "E3 never charged");
            knight.forceAction(player, dev.bs2mc.data.Bs2Game.skill(55));
            knight.breakEnemy();
            helper.assertTrue(!knight.statesNow().contains(31), "Break left the own charge armed");
            knight.eventState(31, true);
            knight.breakEnemy();
            helper.assertTrue(knight.statesNow().contains(31), "Break removed a state owned by a troop page");
            return true;
        });
    }

    /** The last paid swing lands. Clicking through exhaustion cannot extend recovery or hit a new enemy. */
    private static void reserve(GameTestHelper helper) {
        if (Bs2Game.enemy(132) == null) { helper.succeed(); return; }
        var room = new GroupRoom(helper);
        var first = room.player(9.5, 7.5);
        var other = room.player(9.5, 9.5);
        var target = room.patrol(7.5, 7.5);
        target.setEnemy(132, true);
        target.setNoAi(true);
        var level = helper.getLevel();
        long now = level.getGameTime();
        first.setYRot(90);
        first.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,
                new net.minecraft.world.item.ItemStack(Bs2Mc.KNIGHT_SWORD.get()));
        first.startUsingItem(net.minecraft.world.InteractionHand.MAIN_HAND);
        PlayerCombat.startGuard(first, now);
        for (int i = 0; i < 2; i++)
            helper.assertTrue(PlayerCombat.takeBlow(level, first, target, 4F, true, false) == PlayerCombat.Outcome.PERFECT,
                    "paired frontal contacts did not parry");
        first.stopUsingItem();
        int[] stats = {5239, 181, 166, 96, 125, 89, 256, 193};
        int[] guarded = PlayerCombat.defending(first, stats, now + 34);
        helper.assertTrue(guarded[3] == (PlayerCombat.GUARD_BUFF ? 144 : 96)
                && guarded[5] == (PlayerCombat.GUARD_BUFF ? 133 : 89) && stats[3] == 96
                && java.util.Arrays.equals(stats, PlayerCombat.defending(other, stats, now + 17))
                && java.util.Arrays.equals(stats, PlayerCombat.defending(first, stats, now + PlayerCombat.POWER_TICKS)),
                "guard bonus stacked, leaked to a teammate or failed to expire");
        for (int i = 4; i >= 0; i--) PlayerCombat.recordSwing(other, now - i, 1);
        var source = level.damageSources().playerAttack(other);
        double before = target.hp();
        target.hurtServer(level, source, 1);
        helper.assertTrue(target.hp() < before && PlayerCombat.stamina(other) < .001, "last paid swing was lost");
        double paid = target.hp();
        target.forgetHits();
        PlayerCombat.recordSwing(other, now, 1);
        target.hurtServer(level, source, 1);
        helper.assertTrue((target.hp() == paid) == PlayerCombat.SWING_RESERVE, "free second contact at zero");
        room.run(60, () -> {
            if (!PlayerCombat.SWING_RESERVE) return true;
            long tick = level.getGameTime();
            if (tick <= now) return false;
            PlayerCombat.tick(other); // Mock connections do not drive PlayerTickEvent.Post.
            double stamina = PlayerCombat.stamina(other);
            PlayerCombat.recordSwing(other, tick, 1);
            target.hurtServer(level, source, 1);
            if (stamina > PlayerCombat.EMPTY_STAMINA) {
                helper.assertTrue(tick >= now + 30 && target.hp() < paid, "recovery failed to reopen melee");
                return true;
            }
            helper.assertTrue(target.hp() == paid, "empty click damaged E132");
            return false;
        });
    }

    /** T246: use E133's four S24 shots with fixed low damage so both players can stay in the line. */
    private static void volley(GameTestHelper helper) {
        if (Bs2Game.enemy(133) == null) { helper.succeed(); return; }
        var room = new GroupRoom(helper);
        var close = room.player(6.5, 7.5);
        var far = room.player(11.5, 7.5);
        var caster = room.patrol(3.5, 7.5);
        caster.setEnemy(133, true);
        PlayerCombat.arrived(close);
        PlayerCombat.arrived(far);
        var s = Bs2Game.skill(24);
        caster.forceAction(far, new SkillData(s.id(), s.name(), s.damageType(), "32", 0, s.hitType(),
                s.scope(), s.speed(), s.repeats(), s.note()));
        var start = caster.telegraph();
        helper.assertTrue(caster.blowsLeft() == 4 && !start.none(), "missing S24 warning");
        float[] hp = {close.getHealth(), far.getHealth()};
        int[] shots = {0};
        room.run(115, () -> {
            if (close.getHealth() == hp[0]) return false;
            int n = ++shots[0];
            float hit = hp[0] - close.getHealth();
            hp[0] = close.getHealth();
            if (n == 1) {
                helper.assertTrue(hit > 0 && far.getHealth() < hp[1], "first shot missed either player");
                hp[1] = far.getHealth();
                for (int y = 8; y <= 12; y++) room.block(9, y, 7, Blocks.STONE.defaultBlockState());
            } else helper.assertTrue(far.getHealth() == hp[1], "shot through new cover");
            if (n == 4) {
                helper.assertTrue(caster.phase() == Bs2Enemy.Phase.RECOVER && caster.telegraph().none(),
                        "S24 did not finish in one action");
                return true;
            }
            var warning = caster.telegraph();
            helper.assertTrue(caster.blowsLeft() == 4 - n && !warning.none()
                    && Math.abs(warning.aim() - start.aim()) < .001
                    && warning.end() == start.end() + dev.bs2mc.combat.pressure.PatrolVolley.offset(n),
                    "S24 contact " + n + " changed line or missed its deadline");
            return false;
        });
    }

    /** T22: two E15 pecks. Preserve their actual timing, replace only damage for the unguarded part. */
    private static void paired(GameTestHelper helper) {
        if (Bs2Game.enemy(15) == null) { helper.succeed(); return; }
        var room = new GroupRoom(helper);
        var player = room.player(9.5, 7.5);
        var birds = List.of(room.patrol(7, 6.5), room.patrol(7, 8.5));
        for (var bird : birds) bird.setEnemy(15, true);
        var level = helper.getLevel();
        long now = level.getGameTime();
        player.setYRot(90);
        player.setHealth(player.getMaxHealth() * .25F);
        player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,
                new net.minecraft.world.item.ItemStack(Bs2Mc.KNIGHT_SWORD.get()));
        player.startUsingItem(net.minecraft.world.InteractionHand.MAIN_HAND);
        for (int i = 4; i > 0; i--) PlayerCombat.recordSwing(player, now - i, 1);
        PlayerCombat.startGuard(player, now);
        for (var bird : birds)
            helper.assertTrue(PlayerCombat.takeBlow(level, player, bird, 6F, true, false) == PlayerCombat.Outcome.PERFECT,
                    "one press did not cover both frontal hits");
        double rewards = PlayerCombat.PARRY_ONCE ? 1 : 2;
        helper.assertTrue(Math.abs(player.getHealth() / player.getMaxHealth() - (.25 + .2 * rewards)) < .001
                && Math.abs(PlayerCombat.stamina(player) - (.2 + .3 * rewards)) < .001, "wrong shared parry reward");
        player.stopUsingItem();
        var s = Bs2Game.skill(70);
        var peck = new SkillData(s.id(), s.name(), s.damageType(), "0", 0, s.hitType(), s.scope(), s.speed(),
                s.repeats(), s.note());
        for (var bird : birds) bird.forceAction(player, peck);
        boolean[] checked = {false};
        room.run(120, () -> {
            for (var bird : birds) {
                if (bird.blowsLeft() != 2) continue;
                var show = bird.telegraph();
                helper.assertTrue(show.end() - show.start() >= PlayerCombat.EVADE_COOLDOWN, "no response after the opener");
                checked[0] = true;
            }
            if (birds.stream().noneMatch(b -> b.blowsLeft() == 1)) return false;
            helper.assertTrue(checked[0], "both follow-ups missing");
            for (var bird : birds) if (bird.blowsLeft() == 1) {
                var show = bird.telegraph();
                helper.assertTrue(show.end() - show.start() >= PlayerCombat.EVADE_COOLDOWN, "third hit arrived too soon");
            }
            return true;
        });
    }

    /** S6 must create an actual chase in the open but never cross a dead end or delete a story member. */
    private static void flee(GameTestHelper helper) {
        if (Bs2Game.enemy(82) == null) { helper.succeed(); return; }
        var room = new GroupRoom(helper);
        var player = room.player(7.5, 7.5);
        var free = room.patrol(4.5, 7.5);
        var trapped = room.patrol(10.5, 7.5);
        for (int z = 2; z <= 13; z++) for (int y = 8; y <= 11; y++) room.block(12, y, z, Blocks.STONE.defaultBlockState());
        for (var rabbit : List.of(free, trapped)) {
            rabbit.setEnemy(82, true);
            rabbit.setTarget(player);
        }
        var west = free.position();
        var east = trapped.position();
        room.run(80, () -> {
            helper.assertTrue(free.isAlive() && trapped.isAlive(), "escape removed a live troop member");
            if (free.tickCount < 50) return false;
            helper.assertTrue(free.getX() < west.x - 1, "rabbit failed to flee across a clear floor");
            helper.assertTrue(trapped.distanceToSqr(east) < .5, "cornered rabbit crossed a closed passage");
            helper.assertTrue(player.getHealth() == player.getMaxHealth(), "a passive enemy attacked");
            return true;
        });
    }

    private static final class GroupRoom {
        private final GameTestHelper helper;
        private final int dx, dz;
        private final Map<BlockPos, BlockState> previous = new HashMap<>();
        private final List<ServerPlayer> players = new ArrayList<>();
        private final List<Entity> spawned = new ArrayList<>();

        private GroupRoom(GameTestHelper helper) {
            this.helper = helper;
            var origin = helper.absolutePos(BlockPos.ZERO);
            dx = -(origin.getX() & 15);
            dz = -(origin.getZ() & 15);
            for (int x = 1; x <= 14; x++) for (int z = 2; z <= 13; z++)
                block(x, 7, z, Blocks.STONE.defaultBlockState());
        }

        private void block(int x, int y, int z, BlockState state) {
            var p = new BlockPos(dx + x, y, dz + z);
            previous.putIfAbsent(p, helper.getBlockState(p));
            helper.setBlock(p, state);
        }

        private ServerPlayer player(double x, double z) {
            var p = Bs2McGameTests.survivalPlayerInLevel(helper, new Vec3(dx + x, 8, dz + z));
            players.add(p);
            return p;
        }

        private Bs2Enemy patrol(double x, double z) {
            var e = helper.spawn(Bs2Mc.ENEMY.get(), new Vec3(dx + x, 8, dz + z));
            spawned.add(e);
            e.onStoryDeath(() -> {});
            e.setPatrol(true);
            return e;
        }

        private void run(int limit, BooleanSupplier finished) {
            helper.onEachTick(() -> {
                boolean cleanup = true;
                try {
                    helper.assertTrue(helper.getTick() < limit, "patrol scenario timed out");
                    for (var player : players) player.setDeltaMovement(Vec3.ZERO);
                    cleanup = finished.getAsBoolean();
                    if (cleanup) helper.succeed();
                } finally {
                    if (cleanup) {
                        for (var p : players) helper.getLevel().getServer().getPlayerList().remove(p);
                        spawned.forEach(Entity::discard);
                        previous.forEach(helper::setBlock);
                    }
                }
            });
        }
    }
}
