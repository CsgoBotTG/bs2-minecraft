package dev.bs2mc.story;

import dev.bs2mc.entity.Bs2Enemy;
import dev.bs2mc.map.MapLayout;
import dev.bs2mc.rpg.Hero;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.NbtOps;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.Arrays;
import java.util.HashMap;
import java.util.List;

/** T24 p1 summons two identical E20s. A repeat summon must not pay another 120 souls. */
public final class TroopReviveGameTest implements Interpreter.Host {
    private final StoryState state = new StoryState();
    public StoryState state() { return state; }
    public void transfer(int map, int x, int y, int dir) { throw new AssertionError(); }
    public void message(String face, int index, int position, String text, List<String> choices, int cancel) {
        throw new AssertionError(text);
    }

    @SuppressWarnings("removal")
    public static void run(GameTestHelper h) {
        var previous = new HashMap<BlockPos, BlockState>();
        var player = h.makeMockServerPlayerInLevel();
        try {
            for (var p : BlockPos.betweenClosed(new BlockPos(0, 2, 0), new BlockPos(9, 7, 9))) {
                previous.put(p.immutable(), h.getBlockState(p));
                h.setBlock(p, p.getY() == 2 ? Blocks.STONE : Blocks.AIR);
            }
            var o = h.absolutePos(BlockPos.ZERO);
            int[] tops = new int[25];
            Arrays.fill(tops, o.getY() + 2);
            var map = new MapLayout(9024, 0, o.getX(), o.getY(), o.getZ(), 5, 5, new int[75], tops, new int[0], false);
            player.snapTo(h.absoluteVec(new Vec3(5, 3, 1)), 0, 0);
            new TroopReviveGameTest().summon(h, player, map);
            new TroopReviveGameTest().splitRecovery(h, player, map);
            new TroopReviveGameTest().transform(h, player, map);
        } finally {
            h.getLevel().getServer().getPlayerList().remove(player);
            previous.forEach(h::setBlock);
        }
        h.succeed();
    }

    /** Real T174 executes 336 and 334 in the same tick. Insert one tick to expose the intermediate save. */
    private void splitRecovery(GameTestHelper h, ServerPlayer player, MapLayout map) {
        var page = new StoryData.TroopPage(false, true, 0, 0, false, 0, 0, false, 0, false, 0, 0,
                List.of(new StoryData.Cmd(336, 0, List.of(0, 184)), new StoryData.Cmd(230, 0, List.of(3)),
                        new StoryData.Cmd(334, 0, List.of(-1)), new StoryData.Cmd(0, 0, List.of())));
        var troop = new StoryData.Troop(174, "split", StoryData.troop(174).members(), false, null, List.of(page));
        var area = new AABB(h.absoluteVec(new Vec3(0, 3, 0)), h.absoluteVec(new Vec3(10, 8, 10)));
        state.setBattle(new BattleCheckpoint(9024, 9024, 1, 0, 174, List.of(), -1, -1,
                List.of(), List.of(), List.of()));
        for (int step = 0; step < 2; step++) {
            var battle = StoryBattle.start(player, map, troop, null, false, true, true, this);
            h.assertTrue(battle != null, "split transformation did not start");
            try {
                var enemy = h.getLevel().getEntitiesOfClass(Bs2Enemy.class, area).getFirst();
                if (step == 0) {
                    enemy.setHealth(enemy.getMaxHealth() / 2);
                    enemy.eventState(10, true);
                    battle.result();
                }
                h.assertTrue(enemy.enemyId() == 184 && enemy.hpPercent() == 50 && enemy.immortal(),
                        "the 336/334 boundary was lost on step " + step);
                h.assertTrue(battle.enemyData(0, 0) == Math.round(enemy.hp())
                        && battle.enemyData(0, 4) == enemy.params()[2], "122 lost transformed HP or attack");
                if (step == 1) {
                    battle.result();
                    h.assertTrue(enemy.hpPercent() == 100 && !enemy.immortal(), "the pending 334 did not execute");
                }
            } finally {
                battle.abandon();
            }
            var saved = BattleCheckpoint.CODEC.encodeStart(NbtOps.INSTANCE, state.battle()).getOrThrow();
            state.setBattle(BattleCheckpoint.CODEC.parse(NbtOps.INSTANCE, saved).getOrThrow());
        }
    }

    /** Rebuild T174 from NBT before, during and after its form change. */
    private void transform(GameTestHelper h, ServerPlayer player, MapLayout map) {
        var troop = StoryData.troop(174);
        var area = new AABB(h.absoluteVec(new Vec3(0, 3, 0)), h.absoluteVec(new Vec3(10, 8, 10)));
        state.setBattle(new BattleCheckpoint(9024, 9024, 1, 0, 174, List.of(), -1, -1,
                List.of(), List.of(), List.of()));
        for (int step = 0; step < 6; step++) {
            var battle = StoryBattle.start(player, map, troop, null, false, true, true, this);
            h.assertTrue(battle != null, "T174 failed to spawn");
            try {
                var enemies = h.getLevel().getEntitiesOfClass(Bs2Enemy.class, area);
                h.assertTrue(enemies.size() == 1, "T174 formation");
                var enemy = enemies.getFirst();
                h.assertTrue(battle.result() < 0, "T174 ended early");
                if (step == 0) {
                    h.assertTrue(enemy.enemyId() == 185 && enemy.immortal(), "T174 initial state");
                    enemy.addGameHp(-999999, true);
                } else if (step == 1) {
                    var r = state.battle().round();
                    h.assertTrue(enemy.immortal() && enemy.hpPercent() <= 1 && r.page() == 1 && r.delay() == 40,
                            "T174 lost immortality or skipped the wait");
                    // Skip to the last tick of the 120-frame wait, keeping the actual script cursor.
                    state.setBattle(state.battle().withRound(new BattleCheckpoint.Round(r.layout(), r.ticks(),
                            r.turnEnd(), r.stamps(), r.page(), r.frames(), 1)));
                } else if (step == 2) {
                    h.assertTrue(enemy.enemyId() == 184 && !enemy.immortal() && enemy.hpPercent() == 100,
                            "T174 did not resume 333/336/334");
                    enemy.growParty(2);
                    enemy.setHealth(enemy.getMaxHealth() / 2);
                } else {
                    if (step < 5) h.assertTrue(enemy.enemyId() == 184 && !enemy.immortal() && enemy.hpPercent() == 50
                            && enemy.party() == 2, "T174 replayed its opening page or healed");
                    else h.assertTrue(enemy.enemyId() == 184 && enemy.hpPercent() == 100 && !enemy.immortal(),
                            "reloading a revived 336 slot lost the second form");
                    var finalPhase = state.battle();
                    enemy.addGameHp(-999999, true);
                    if (step == 3) {
                        h.assertTrue(battle.result() == 0 && state.battle().dropForms().equals(List.of(184)),
                                "T174 final form could not die or dropped the initial form");
                        state.setBattle(finalPhase);
                    } else if (step == 4) {
                        // Synthetic 334 on a dead, transformed member, followed immediately by a restart.
                        battle.command(334, new StoryData.Cmd(334, 0, List.of(0)));
                    } else {
                        StoryBattle.wiped();
                        h.assertTrue(StoryBattle.takeLostOnPurpose(), "simultaneous wipe lost the scripted 603");
                        h.assertTrue(battle.result() == 2 && state.finishBattle(2).isEmpty(),
                                "simultaneous wipe granted victory or drops");
                        StoryBattle.takeLostOnPurpose();
                        return;
                    }
                }
            } finally {
                battle.abandon();
            }
            var saved = BattleCheckpoint.CODEC.encodeStart(NbtOps.INSTANCE, state.battle()).getOrThrow();
            state.setBattle(BattleCheckpoint.CODEC.parse(NbtOps.INSTANCE, saved).getOrThrow());
        }
    }

    private void summon(GameTestHelper h, ServerPlayer player, MapLayout map) {
        var troop = StoryData.troop(24);
        state.setBattle(new BattleCheckpoint(9024, 9024, 1, 0, 24, List.of(), -1, -1,
                List.of(), List.of(), List.of()));
        var appear = new StoryData.Cmd(335, 0, List.of(1));
        var recover = new StoryData.Cmd(334, 0, List.of(1));
        var kill = new StoryData.Cmd(333, 0, List.of(1, 0, 1));
        int gold = Hero.of(player).gold();
        for (int round = 0; round < 3; round++) {
            var battle = StoryBattle.start(player, map, troop, null, false, false, false, this);
            h.assertTrue(battle != null, "T24 formation failed");
            try {
                if (round == 0) {
                    h.assertTrue(battle.enemyData(1, 0) == 0 && battle.enemyData(-1, 0) == 0,
                            "122 read an absent enemy");
                    battle.command(334, recover);
                    h.assertTrue(!battle.enemyCondition(1, 0, 0), "334 revealed a hidden slot");
                }
                if (round < 2) {
                    var page = new Interpreter(this, 0, 0, troop.pages().get(1).list()).troop(24, 1, battle);
                    page.tick();
                    h.assertTrue(!page.running(), "summon did not finish");
                }
                h.assertTrue(battle.enemyCondition(1, 0, 0) && !battle.enemyCondition(2, 0, 0),
                        "wrong slot after summon or reload");
                // 111/5 observes the exact restriction, never every form of stagger.
                for (int id : new int[]{6, 7, 8, 13, 44}) {
                    battle.command(333, new StoryData.Cmd(333, 0, List.of(1, 0, id)));
                    h.assertTrue(battle.enemyCondition(1, 1, id) && !battle.enemyCondition(1, 1, id == 8 ? 7 : 8),
                            "stagger state " + id);
                    if (round == 0) battle.command(334, recover);
                    else battle.command(333, new StoryData.Cmd(333, 0, List.of(1, 1, id)));
                    h.assertTrue(!battle.enemyCondition(1, 1, id), "lingering restriction " + id);
                }
                battle.command(333, kill);
                battle.command(335, appear);
                h.assertTrue(battle.enemyCondition(1, 1, 1) && state.battle().dropForms().equals(List.of(20)),
                        "335 revived a defeated member");
                if (round == 1) {
                    battle.command(334, recover);
                    h.assertTrue(battle.enemyCondition(1, 0, 0) && state.battle().dropForms().isEmpty(),
                            "334 left a dead slot or a pending drop");
                }
                h.assertTrue(Hero.of(player).gold() == gold + 120,
                        "unexpected reward on round " + round + ": " + (Hero.of(player).gold() - gold));
            } finally {
                battle.abandon();
            }
            var codec = BattleCheckpoint.CODEC;
            var saved = codec.encodeStart(NbtOps.INSTANCE, state.battle()).getOrThrow();
            state.setBattle(codec.parse(NbtOps.INSTANCE, saved).getOrThrow());
        }
        h.assertTrue(state.finishBattle(0).equals(List.of(20)), "extra drop after repeated revival");
    }
}
