package dev.bs2mc.test;

import dev.bs2mc.Bs2Mc;
import dev.bs2mc.combat.PlayerCombat;
import dev.bs2mc.data.SkillData;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.FunctionGameTestInstance;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestData;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;
import net.neoforged.neoforge.registries.RegisterEvent;

/** Isolated server fixture. Two members, three players and a single curtain. */
@EventBusSubscriber(modid = Bs2Mc.MODID)
public final class Walk2Arena5CGameTest {
    private static final Identifier ID = Identifier.fromNamespaceAndPath(Bs2Mc.MODID, "walk2_arena_5c");

    private static final Identifier GATE = Identifier.fromNamespaceAndPath(Bs2Mc.MODID, "walk2_charge_5c");
    private static final Identifier KING = Identifier.fromNamespaceAndPath(Bs2Mc.MODID, "walk2_king_5c");

    @SubscribeEvent
    public static void functions(RegisterEvent event) {
        event.register(Registries.TEST_FUNCTION, ID, () -> Walk2Arena5CGameTest::run);
        event.register(Registries.TEST_FUNCTION, GATE, () -> Walk2Arena5CGameTest::gate);
        event.register(Registries.TEST_FUNCTION, KING, () -> Walk2Arena5CGameTest::king);
    }

    @SubscribeEvent
    public static void register(RegisterGameTestsEvent event) {
        event.registerTest(ID, new FunctionGameTestInstance(ResourceKey.create(Registries.TEST_FUNCTION, ID),
                new TestData<>(event.registerEnvironment(ID), Identifier.withDefaultNamespace("empty"), 140, 0, true)));
        event.registerTest(GATE, new FunctionGameTestInstance(ResourceKey.create(Registries.TEST_FUNCTION, GATE),
                new TestData<>(event.registerEnvironment(GATE), Identifier.withDefaultNamespace("empty"), 100, 0, true)));
        event.registerTest(KING, new FunctionGameTestInstance(ResourceKey.create(Registries.TEST_FUNCTION, KING),
                new TestData<>(event.registerEnvironment(KING), Identifier.withDefaultNamespace("empty"), 520, 0, true)));
    }

    private static void king(GameTestHelper h) {
        var origin = h.absolutePos(BlockPos.ZERO);
        var start = new Vec3(8 - (origin.getX() & 15), 8, 11 - (origin.getZ() & 15));
        dev.bs2mc.story.Walk2King5C.run(h, Bs2McGameTests.survivalPlayerInLevel(h, start));
    }

    /** Put a wall in the middle after the warning. The old endpoint is still unoccupied. */
    private static void gate(GameTestHelper h) {
        var level = h.getLevel();
        var origin = h.absolutePos(BlockPos.ZERO);
        int dx = -(origin.getX() & 15), dz = -(origin.getZ() & 15);
        var previous = new java.util.HashMap<BlockPos, net.minecraft.world.level.block.state.BlockState>();
        for (int x = 1; x <= 14; x++) for (int z = 5; z <= 9; z++) {
            var pos = new BlockPos(dx + x, 7, dz + z);
            previous.put(pos, h.getBlockState(pos));
            h.setBlock(pos, Blocks.STONE);
        }
        var boss = h.spawn(Bs2Mc.ENEMY.get(), new Vec3(dx + 2.5, 8, dz + 7.5));
        boss.setBoss(true);
        var player = Bs2McGameTests.survivalPlayerInLevel(h, new Vec3(dx + 9.5, 8, dz + 7.5));
        PlayerCombat.arrived(player);
        boss.forceAction(player, new SkillData(53, "charge", 1, "200", 0, 1, 1, 0, 1, ""));
        var warning = boss.parts().getFirst();
        h.runAfterDelay(3, () -> {
            for (int y = 8; y <= 11; y++) {
                var pos = new BlockPos(dx + 6, y, dz + 7);
                previous.put(pos, h.getBlockState(pos));
                h.setBlock(pos, Blocks.STONE);
            }
        });
        h.onEachTick(() -> {
            if (level.getGameTime() <= warning.end()) return;
            try {
                h.assertTrue(warning.radius() > 7, "player outside original warning");
                h.assertTrue(player.getHealth() == player.getMaxHealth(), "hit through a closing gate");
                double ran = boss.getX() - warning.x();
                h.assertTrue(ran > 1 && ran < 3.5, "invalid travel before gate: " + ran);
            } finally {
                level.getServer().getPlayerList().remove(player);
                boss.discard();
                previous.forEach(h::setBlock);
            }
            h.succeed();
        });
    }

    private static void run(GameTestHelper h) {
        var level = h.getLevel();
        var origin = h.absolutePos(BlockPos.ZERO);
        int dx = -(origin.getX() & 15), dz = -(origin.getZ() & 15);
        var previous = new java.util.HashMap<BlockPos, net.minecraft.world.level.block.state.BlockState>();
        for (int x = 1; x <= 14; x++) for (int z = 2; z <= 13; z++) {
            var pos = new BlockPos(dx + x, 7, dz + z);
            previous.put(pos, h.getBlockState(pos));
            h.setBlock(pos, Blocks.STONE);
        }
        var lead = h.spawnWithNoFreeWill(Bs2Mc.ENEMY.get(), new Vec3(dx + 4.5, 8, dz + 7.5));
        lead.setBoss(true);
        var inside = Bs2McGameTests.survivalPlayerInLevel(h, new Vec3(dx + 8.5, 8, dz + 7.5));
        var jumping = Bs2McGameTests.survivalPlayerInLevel(h, new Vec3(dx + 6.5, 8, dz + 5.5));
        var outside = Bs2McGameTests.survivalPlayerInLevel(h, new Vec3(dx + 10, 8, dz + 7.5));
        var party = List.of(inside, jumping, outside);
        party.forEach(PlayerCombat::arrived);
        Vec3 centre = lead.position().add(-.5, 0, -.5); // whole blocks stay exact at distant GameTest origins
        lead.startArena(level, centre, 6);
        var ally = h.spawn(Bs2Mc.ENEMY.get(), new Vec3(dx + 6.5, 8, dz + 7.5));
        ally.setBoss(true);
        var troop = List.of(lead, ally);
        troop.forEach(member -> member.shareArena(troop));
        var bottle = new SkillData(78, "lob", 1, "200", 0, 1, 1, 0, 1, "");
        ally.forceAction(inside, bottle);
        var mark = ally.telegraph();
        h.runAfterDelay(3, () -> jumping.teleportTo(centre.x + 7, centre.y + 2, centre.z - 2));
        h.runAfterDelay(6, () -> lead.kill(level));
        long check = mark.end() - mark.start() + 2;
        h.runAfterDelay(check, () -> {
            try {
                h.assertTrue(ally.arenaRadius() == 6 && ally.arenaCenter().equals(centre), "fog moved on death");
                h.assertTrue(ally.canEngage(jumping) && jumping.distanceToSqr(centre) < 30, "jump escaped the ring");
                h.assertTrue(!mark.none() && mark.zone().contains(outside.getX(), outside.getZ(), .3), "control missed mark");
                h.assertTrue(inside.getHealth() < inside.getMaxHealth(), "inside was not hit, age=" + ally.tickCount + " phase=" + ally.phase() + " engaged=" + ally.canEngage(inside) + " mark=" + mark);
                h.assertTrue(!ally.canEngage(outside) && outside.getHealth() == outside.getMaxHealth(), "hit through fog");
                float before = ally.getHealth();
                PlayerCombat.recordSwing(outside, level.getGameTime(), 1);
                ally.hurtServer(level, level.damageSources().playerAttack(outside), 1);
                h.assertTrue(ally.getHealth() == before, "outside melee crossed fog");
                outside.teleportTo(centre.x + 3, centre.y, centre.z + 2);
            } catch (Throwable failure) {
                party.forEach(level.getServer().getPlayerList()::remove);
                ally.discard();
                previous.forEach(h::setBlock);
                throw failure;
            }
        });
        h.runAfterDelay(check + 4, () -> {
            try {
                h.assertTrue(ally.canEngage(outside), "reinforcement ignored a late entrant");
                // Stop tracking before the next periodic range poll, as on a map transfer.
                h.assertTrue(ally.showsBossBarTo(inside), "boss bar never appeared");
                ally.stopSeenByPlayer(inside);
                h.assertTrue(!ally.showsBossBarTo(inside), "boss bar stayed subscribed after transfer");
                h.assertTrue(ally.showsBossBarTo(jumping), "unsubscribed another player");
            } finally {
                party.forEach(level.getServer().getPlayerList()::remove);
                ally.discard();
                previous.forEach(h::setBlock);
            }
            h.succeed();
        });
    }
}
