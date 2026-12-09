package dev.bs2mc.test;

import dev.bs2mc.Bs2Mc;
import dev.bs2mc.data.Bs2Game;
import dev.bs2mc.entity.Bs2Enemy;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.FunctionGameTestInstance;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestData;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * GameTests: automatic checks that run inside a real Minecraft server, without a player at the keyboard.
 * Run them all with {@code ./gradlew runGameTestServer} (the server starts, runs the tests, prints the result, exits),
 * or in a dev world with the command {@code /test runall}.
 *
 * A test is two registry entries: a test function (the code below) and a test instance that says which
 * structure to build around it and how many ticks it may take. NeoForge only fires {@link RegisterGameTestsEvent}
 * in development (never in a player's game), so this code is inert in the released jar.
 */
public final class Bs2McGameTests {
    private static final DeferredRegister<Consumer<GameTestHelper>> FUNCTIONS =
            DeferredRegister.create(Registries.TEST_FUNCTION, Bs2Mc.MODID);

    private static final DeferredHolder<Consumer<GameTestHelper>, Consumer<GameTestHelper>> BONFIRE_REST =
            FUNCTIONS.register("bonfire_rest", () -> Bs2McGameTests::bonfireRest);

    private static final DeferredHolder<Consumer<GameTestHelper>, Consumer<GameTestHelper>> ENEMY_FROM_GAME =
            FUNCTIONS.register("enemy_from_game", () -> Bs2McGameTests::enemyFromGame);

    private Bs2McGameTests() {}

    public static void register(IEventBus modEventBus) {
        FUNCTIONS.register(modEventBus);
        modEventBus.addListener(Bs2McGameTests::onRegisterTests);
    }

    private static void onRegisterTests(RegisterGameTestsEvent event) {
        var environment = event.registerEnvironment(id("default"));
        // "minecraft:empty" is vanilla's 1x1x1 test structure; the test places its own blocks.
        event.registerTest(id("bonfire_rest"), new FunctionGameTestInstance(BONFIRE_REST.getKey(),
                new TestData<>(environment, Identifier.withDefaultNamespace("empty"), 100, 0, true)));
        // Needs the game's files: only where they are (dev runs read ../gamedata; GitHub Actions has none).
        if (Bs2Game.files() != null) {
            event.registerTest(id("enemy_from_game"), new FunctionGameTestInstance(ENEMY_FROM_GAME.getKey(),
                    new TestData<>(environment, Identifier.withDefaultNamespace("empty"), 100, 0, true)));
        }
    }

    /** Resting at a bonfire heals to full and sets a forced respawn point in this dimension. */
    private static void bonfireRest(GameTestHelper helper) {
        BlockPos bonfire = BlockPos.ZERO;
        helper.setBlock(bonfire, Bs2Mc.BONFIRE.get());

        @SuppressWarnings("removal") // vanilla marks the mock server player for removal, but it is the only one with a connection
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        try {
            player.setHealth(5.0F);
            helper.useBlock(bonfire, player);

            helper.assertTrue(player.getHealth() >= player.getMaxHealth(),
                    "bonfire should heal to full, health is " + player.getHealth());
            ServerPlayer.RespawnConfig respawn = player.getRespawnConfig();
            helper.assertTrue(respawn != null && respawn.forced(), "bonfire should set a forced respawn point");
            helper.assertTrue(respawn.respawnData().globalPos().dimension() == helper.getLevel().dimension(),
                    "respawn point should be in the bonfire's dimension");
        } finally {
            helper.getLevel().getServer().getPlayerList().remove(player);
        }
        helper.succeed();
    }

    /**
     * Enemy 3 (Headless Knight, picture "4", 162×190 px, 700 HP, ATK 90) takes its name, stats and size from the game,
     * and keeps them through saving and loading.
     */
    private static void enemyFromGame(GameTestHelper helper) {
        Bs2Enemy enemy = helper.spawnWithNoFreeWill(Bs2Mc.ENEMY.get(), BlockPos.ZERO);
        helper.assertTrue(enemy.setEnemy(3, true), "enemy 3 should exist");
        helper.assertTrue(enemy.getCustomName() != null && enemy.getCustomName().getString().equals("Безголовый рыцарь"),
                "name from Enemies.rvdata2, got " + enemy.getCustomName());
        helper.assertTrue(enemy.battler().equals("4"), "picture name");
        helper.assertTrue(enemy.getMaxHealth() == 70.0F && enemy.getHealth() == 70.0F, "700 HP × 0.1, got " + enemy.getMaxHealth());
        // 190 px / 105 = 1.81 m tall, × 4/3 blocks per metre = 2.41 blocks; 162 px wide -> 2.06 blocks
        float h = 190F / 105F * Bs2Enemy.BLOCKS_PER_METER, w = h * 162F / 190F;
        helper.assertTrue(Math.abs(enemy.pictureHeight() - h) < 1e-4 && Math.abs(enemy.pictureWidth() - w) < 1e-4,
                "billboard size " + enemy.pictureWidth() + "×" + enemy.pictureHeight());
        helper.assertTrue(Math.abs(enemy.getBbHeight() - h) < 1e-4, "hitbox as tall as the picture, got " + enemy.getBbHeight());

        enemy.setHealth(30.0F);
        TagValueOutput out = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, helper.getLevel().registryAccess());
        enemy.saveWithoutId(out);
        Bs2Enemy copy = Bs2Mc.ENEMY.get().create(helper.getLevel(), EntitySpawnReason.LOAD);
        copy.load(TagValueInput.create(ProblemReporter.DISCARDING, helper.getLevel().registryAccess(), out.buildResult()));
        helper.assertTrue(copy.enemyId() == 3 && copy.battler().equals("4"), "id and picture survive saving");
        helper.assertTrue(copy.getHealth() == 30.0F && copy.getMaxHealth() == 70.0F, "wounds survive saving, got " + copy.getHealth());
        helper.assertTrue(Math.abs(copy.getBbHeight() - h) < 1e-4, "size survives saving");
        helper.succeed();
    }

    private static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath(Bs2Mc.MODID, path);
    }
}
