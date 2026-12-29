package dev.bs2mc.story;

import dev.bs2mc.entity.Bs2Enemy;
import dev.bs2mc.map.MapLayout;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/** T539 on a flat test deck. Exercise troop pages and arena membership independently of attack AI. */
public final class Walk2King5C implements Interpreter.Host {
    private final StoryState state = new StoryState();
    private final HashMap<BlockPos, BlockState> previous = new HashMap<>();
    private StoryBattle battle;
    private Bs2Enemy king;
    private long threshold, revealed;

    public StoryState state() { return state; }
    public void transfer(int map, int x, int y, int dir) { throw new AssertionError("Unexpected transfer"); }
    public void message(String face, int index, int position, String text, List<String> choices, int cancel) {
        throw new AssertionError(text);
    }

    public static void run(GameTestHelper h, ServerPlayer player) {
        var fixture = new Walk2King5C();
        try {
            fixture.start(h, player);
        } catch (Throwable failure) {
            fixture.close(h, player);
            throw failure;
        }
        h.onEachTick(() -> {
            boolean cleanup = true;
            try {
                h.assertTrue(h.getTick() < 500, "T539 did not reveal the turn-three reinforcement");
                cleanup = fixture.tick(h, player);
            } finally {
                if (cleanup) fixture.close(h, player);
            }
            if (cleanup) h.succeed();
        });
    }

    private void start(GameTestHelper h, ServerPlayer player) {
        var pos = player.blockPosition();
        var offset = pos.subtract(h.absolutePos(BlockPos.ZERO));
        for (int x = -8; x < 8; x++) for (int z = -11; z < 5; z++) {
            var floor = offset.offset(x, -1, z);
            previous.put(floor, h.getBlockState(floor));
            h.setBlock(floor, Blocks.STONE);
        }
        var passage = StoryData.passage(271);
        int[] tops = new int[passage.width() * passage.height()];
        Arrays.fill(tops, pos.getY() - 1);
        // The script's approach has already put the player at (14,14), facing north.
        var map = new MapLayout(271, 0, pos.getX() - 29, pos.getY(), pos.getZ() - 29,
                passage.width(), passage.height(), new int[0], tops, new int[0], true);
        player.snapTo(player.position(), 180, 0);
        battle = StoryBattle.start(player, map, StoryData.troop(539), StoryData.event(271, 11),
                false, true, true, this);
        h.assertTrue(battle != null, "T539 did not start");
        king = h.getLevel().getEntitiesOfClass(Bs2Enemy.class, player.getBoundingBox().inflate(12),
                e -> e.enemyId() == 489).getFirst();
        king.setNoAi(true);
        king.startArena(h.getLevel(), king.position());
        h.assertTrue(battle.result() < 0 && king.immortal(), "Missing turn-zero immortality");
        // Test-only HP setup above the threshold, then below it in tick(). No victory or death is injected.
        king.setHealth(king.getMaxHealth() * .02F);
    }

    private boolean tick(GameTestHelper h, ServerPlayer player) {
        h.assertTrue(battle.result() < 0 && king.isAlive() && king.immortal(), "T539 ended during summons");
        king.setNoAi(true); // result() normally releases the story pause between pages.
        var allies = h.getLevel().getEntitiesOfClass(Bs2Enemy.class, player.getBoundingBox().inflate(15),
                e -> e.enemyId() == 490);
        if (threshold == 0) {
            h.assertTrue(allies.isEmpty() && !state.sw(33), "E490 appeared above 1%");
            if (king.statesNow().contains(42)) {
                threshold = h.getTick();
                king.setHealth(king.getMaxHealth() * .005F);
            }
            return false;
        }
        for (var ally : allies) {
            ally.setNoAi(true);
            h.assertTrue(ally.immortal() && ally.isAlive() && ally.canEngage(player)
                    && ally.arenaRadius() > 0 && ally.arenaCenter().equals(king.arenaCenter()),
                    "E490 lost immortality or opened its own arena");
        }
        if (revealed == 0) {
            if (allies.isEmpty()) return false;
            revealed = h.getTick();
            h.assertTrue(revealed - threshold >= 54 && allies.size() == 1 && !state.sw(33),
                    "T539 skipped the flashes or enabled S33 before tint");
        }
        if (!state.sw(33)) return false;
        h.assertTrue(h.getTick() - revealed >= 40 && state.var(121) == 0, "Early S33 or spurious defeat");
        if (state.var(122) == 0) return false;
        h.assertTrue(state.var(122) == 1 && allies.size() == 2, "Wrong turn-three reinforcement count");
        return true;
    }

    private void close(GameTestHelper h, ServerPlayer player) {
        if (battle != null) {
            battle.abandon();
            StoryBattle.bossOn(271); // clear the completed encounter reference
        }
        h.getLevel().getServer().getPlayerList().remove(player);
        previous.forEach(h::setBlock);
    }
}
