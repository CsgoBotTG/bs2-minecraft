package dev.bs2mc.guide.world;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.BoolArgumentType;
import com.mojang.serialization.Codec;
import dev.bs2mc.Bs2Mc;
import dev.bs2mc.command.Bs2Commands;
import dev.bs2mc.guide.yard.GuideYard;
import dev.bs2mc.net.GuidePayload;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.flag.FeatureFlagSet;
import net.minecraft.world.level.gamerules.*;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.List;
import java.util.function.Supplier;

public final class GuideWorld {
    private GuideWorld() {}

    public static final DeferredRegister<GameRule<?>> RULES = DeferredRegister.create(Registries.GAME_RULE, Bs2Mc.MODID);
    public static final Supplier<GameRule<Boolean>> CREATE = RULES.register("guide", () -> new GameRule<>(
            GameRuleCategory.MISC, GameRuleType.BOOL, BoolArgumentType.bool(), GameRuleTypeVisitor::visitBoolean,
            Codec.BOOL, b -> b ? 1 : 0, false, FeatureFlagSet.of()));

    /** Only sample the creation rule once, before prebuild or any login. /gamerule cannot switch saves. */
    public static void start(MinecraftServer server) {
        var data = server.getDataStorage();
        GuideSave save = data.get(GuideSave.TYPE);
        if (save == null) {
            save = new GuideSave(server.getGameRules().get(CREATE.get()), List.of());
            data.set(GuideSave.TYPE, save);
        }
        server.getGameRules().set(CREATE.get(), save.training, null);
    }

    public static boolean active(MinecraftServer server) {
        if (server == null) return false; // parsing functions while building command resources
        GuideSave save = server.getDataStorage().get(GuideSave.TYPE);
        return save != null && save.training;
    }

    public static boolean active(ServerPlayer player) {
        return active(player.level().getServer());
    }

    /** Apply the permission at the root so "execute ... run bs2" has the same restriction. */
    public static void commands(CommandDispatcher<CommandSourceStack> dispatcher) {
        var commands = new CommandDispatcher<CommandSourceStack>();
        Bs2Commands.register(commands);
        var root = commands.getRoot().getChild("bs2");
        var guarded = net.minecraft.commands.Commands.literal("bs2")
                .requires(source -> root.canUse(source) && !active(source.getServer()))
                .executes(root.getCommand());
        root.getChildren().forEach(guarded::then);
        dispatcher.register(guarded);
    }

    public static void join(ServerPlayer player) {
        var save = player.level().getServer().getDataStorage().get(GuideSave.TYPE);
        player.setGameMode(net.minecraft.world.level.GameType.ADVENTURE);
        GuideYard.join(player, save.plot(player.getUUID()));
        send(player, false);
        player.sendSystemMessage(Component.translatable("guide.bs2mc.welcome",
                Component.keybind("key.bs2mc.talk"), Component.keybind("key.bs2mc.guide")));
    }

    private static final String QUIET = "bs2_guide_quiet";

    public static boolean hints(ServerPlayer player) {
        return !player.getPersistentData().getBooleanOr(QUIET, false);
    }

    private static void send(ServerPlayer player, boolean open) {
        PacketDistributor.sendToPlayer(player, new GuidePayload(open, GuideYard.current(player), GuideYard.marks(player), hints(player)));
    }

    public static void action(ServerPlayer player, int action) {
        if (!active(player) || !player.isAlive() || player.isSpectator()) return;
        switch (action) {
            case GuidePayload.EXAMINE -> {
                if (!GuideYard.examine(player)) send(player, true);
            }
            case GuidePayload.HINTS -> {
                player.getPersistentData().putBoolean(QUIET, hints(player));
                send(player, true);
            }
            case GuidePayload.MENU -> send(player, true);
            case GuidePayload.RETRY -> GuideYard.retry(player);
            case GuidePayload.HOME -> GuideYard.home(player);
            default -> {
                if (action >= 0 && action < GuidePayload.COUNT) GuideYard.select(player, action);
            }
        }
    }
}
