package dev.bs2mc.story;

import dev.bs2mc.map.MapLayout;
import dev.bs2mc.rpg.Hero;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.NbtOps;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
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
        } finally {
            h.getLevel().getServer().getPlayerList().remove(player);
            previous.forEach(h::setBlock);
        }
        h.succeed();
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
