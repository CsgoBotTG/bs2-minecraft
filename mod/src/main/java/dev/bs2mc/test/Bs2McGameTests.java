package dev.bs2mc.test;

import dev.bs2mc.Bs2Mc;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.FunctionGameTestInstance;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestData;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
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

    private static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath(Bs2Mc.MODID, path);
    }
}
