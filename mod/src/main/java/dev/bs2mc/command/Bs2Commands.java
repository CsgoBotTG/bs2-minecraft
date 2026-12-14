package dev.bs2mc.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import dev.bs2mc.Bs2Mc;
import dev.bs2mc.data.Bs2Game;
import dev.bs2mc.data.EnemyData;
import dev.bs2mc.data.GameFiles;
import dev.bs2mc.entity.Bs2Enemy;
import dev.bs2mc.entity.EnemyRoster;
import dev.bs2mc.map.MapWorld;
import dev.bs2mc.story.MapEvents;
import dev.bs2mc.story.StoryData;
import dev.bs2mc.story.StoryRunner;
import dev.bs2mc.story.StoryState;
import java.io.IOException;
import java.util.List;
import java.util.Locale;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EntitySpawnReason;

/**
 * Chat commands (Brigadier is Minecraft's command parser: literal("x") is a fixed word, argument(...) a value):
 * <pre>
 * /bs2 game              where the game copy is and whether it was read
 * /bs2 enemies [text]    enemies whose name contains the text (id, name, HP)
 * /bs2 enemy &lt;id&gt; [boss] spawn that enemy where you stand (operators only); "boss": with a boss's areas and health bar
 * /bs2 reload            read the game folder again (operators only)
 * /bs2 enter &lt;map&gt; [x y]  the whole party to map &lt;map&gt; in the Wonderland dimension (built there the first time)
 * /bs2 build &lt;map&gt;       build map &lt;map&gt; of the game with its north-west corner here (operators only)
 * </pre>
 */
public final class Bs2Commands {
    private Bs2Commands() {}

    /** The keys this player has bound (shown with their own bindings by their client). */
    private static net.minecraft.network.chat.MutableComponent key(String id) {
        return Component.keybind(id).withStyle(net.minecraft.ChatFormatting.YELLOW);
    }

    /** How to play, in the chat: the keys (as this player bound them) and what the screen shows. */
    public static int help(CommandSourceStack src) {
        src.sendSystemMessage(Component.translatable("help.bs2mc.title").withStyle(net.minecraft.ChatFormatting.GOLD));
        src.sendSystemMessage(Component.translatable("help.bs2mc.talk", key("key.bs2mc.talk")));
        src.sendSystemMessage(Component.translatable("help.bs2mc.fight", key("key.attack"), key("key.use"), key("key.bs2mc.evade")));
        src.sendSystemMessage(Component.translatable("help.bs2mc.flask", key("key.bs2mc.flask")));
        src.sendSystemMessage(Component.translatable("help.bs2mc.menu", key("key.bs2mc.hero"), key("key.bs2mc.skills")));
        src.sendSystemMessage(Component.translatable("help.bs2mc.skills", key("key.bs2mc.cast"), key("key.bs2mc.next_skill")));
        src.sendSystemMessage(Component.translatable("help.bs2mc.telegraph"));
        src.sendSystemMessage(Component.translatable("help.bs2mc.bonfire"));
        src.sendSystemMessage(Component.translatable("help.bs2mc.death"));
        src.sendSystemMessage(Component.translatable("help.bs2mc.story"));
        if (Commands.hasPermission(Commands.LEVEL_GAMEMASTERS).test(src)) src.sendSystemMessage(Component.translatable("help.bs2mc.god"));
        return 1;
    }

    private static int god(CommandSourceStack src, Boolean requested) throws CommandSyntaxException {
        var player = src.getPlayerOrException();
        boolean on = requested != null ? requested : !dev.bs2mc.combat.PlaytestMode.active(player);
        dev.bs2mc.combat.PlaytestMode.set(player, on);
        src.sendSystemMessage(Component.translatable(on ? "message.bs2mc.god_on" : "message.bs2mc.god_off"));
        return 1;
    }

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("bs2")
                .executes(ctx -> help(ctx.getSource()))
                .then(Commands.literal("help").executes(ctx -> help(ctx.getSource())))
                .then(Commands.literal("god")
                        .requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                        .executes(ctx -> god(ctx.getSource(), null))
                        .then(Commands.literal("on").executes(ctx -> god(ctx.getSource(), true)))
                        .then(Commands.literal("off").executes(ctx -> god(ctx.getSource(), false))))
                .then(Commands.literal("game").executes(ctx -> game(ctx.getSource())))
                .then(Commands.literal("enemies")
                        .executes(ctx -> enemies(ctx.getSource(), ""))
                        .then(Commands.argument("text", StringArgumentType.greedyString())
                                .executes(ctx -> enemies(ctx.getSource(), StringArgumentType.getString(ctx, "text")))))
                .then(Commands.literal("enemy")
                        .requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                        .then(Commands.argument("id", IntegerArgumentType.integer(1))
                                .executes(ctx -> spawn(ctx.getSource(), IntegerArgumentType.getInteger(ctx, "id"), false))
                                .then(Commands.literal("boss")
                                        .executes(ctx -> spawn(ctx.getSource(), IntegerArgumentType.getInteger(ctx, "id"), true)))))
                .then(Commands.literal("anim")                    // one of the game's animations: on you, or on an event of the party's map
                        .requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                        .then(Commands.argument("id", IntegerArgumentType.integer(1))
                                .executes(ctx -> dev.bs2mc.story.StoryRunner.debugAnimation(ctx.getSource().getServer(), IntegerArgumentType.getInteger(ctx, "id"), -1))
                                .then(Commands.argument("event", IntegerArgumentType.integer(1))
                                        .executes(ctx -> dev.bs2mc.story.StoryRunner.debugAnimation(ctx.getSource().getServer(),
                                                IntegerArgumentType.getInteger(ctx, "id"), IntegerArgumentType.getInteger(ctx, "event"))))))
                .then(Commands.literal("tune")                    // balance knobs for a playtest (combat.Tune), kept with the world
                        .requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                        .executes(ctx -> tune(ctx.getSource(), null, 0))
                        .then(Commands.argument("key", StringArgumentType.word())
                                .suggests((c, b) -> net.minecraft.commands.SharedSuggestionProvider.suggest(dev.bs2mc.combat.Tune.KEYS.keySet(), b))
                                .then(Commands.argument("value", com.mojang.brigadier.arguments.DoubleArgumentType.doubleArg(0.05, 20))
                                        .executes(ctx -> tune(ctx.getSource(), StringArgumentType.getString(ctx, "key"),
                                                com.mojang.brigadier.arguments.DoubleArgumentType.getDouble(ctx, "value"))))))
                .then(Commands.literal("story")
                        .executes(ctx -> {
                            String w = dev.bs2mc.story.StoryRunner.where();
                            ctx.getSource().sendSuccess(() -> Component.literal("BS2: " + w), false);
                            return 1;
                        }))
                .then(Commands.literal("build")
                        .requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                        .then(Commands.literal("all").executes(ctx -> {      // every voxelized map now (a check: ~0.2 s a map)
                            int n = dev.bs2mc.map.MapBuilder.buildAll();
                            ctx.getSource().sendSuccess(() -> Component.literal("BS2: " + n + " maps to build, one each half a second (see the log)"), true);
                            return n;
                        }))
                        .then(Commands.argument("map", IntegerArgumentType.integer(1, 999))
                                .executes(ctx -> build(ctx.getSource(), IntegerArgumentType.getInteger(ctx, "map")))))
                .then(Commands.literal("enter")
                        .requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                        .then(Commands.argument("map", IntegerArgumentType.integer(1, 999))
                                .executes(ctx -> enter(ctx.getSource(), IntegerArgumentType.getInteger(ctx, "map"), -1, -1))
                                .then(Commands.argument("x", IntegerArgumentType.integer(0, 999))
                                        .then(Commands.argument("y", IntegerArgumentType.integer(0, 999))
                                                .executes(ctx -> enter(ctx.getSource(), IntegerArgumentType.getInteger(ctx, "map"),
                                                        IntegerArgumentType.getInteger(ctx, "x"), IntegerArgumentType.getInteger(ctx, "y")))))))
                .then(Commands.literal("reload")
                        .requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                        .executes(ctx -> reload(ctx.getSource())))
                // a new game: the story from its start (the game's start map: its prologue runs by itself)
                .then(Commands.literal("newgame")
                        .requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                        .executes(ctx -> newGame(ctx.getSource(), false))
                        .then(Commands.literal("confirm").executes(ctx -> newGame(ctx.getSource(), true))))
                // the player's hero: what it is; souls by hand (testing)
                .then(Commands.literal("hero").executes(ctx -> hero(ctx.getSource())))
                .then(Commands.literal("menu").executes(ctx -> {
                    dev.bs2mc.rpg.Menus.pick(ctx.getSource().getPlayerOrException(), "hero", -2);
                    return 1;
                }))
                .then(Commands.literal("souls")
                        .requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                        .then(Commands.argument("amount", IntegerArgumentType.integer(-99_999_999, 99_999_999))
                                .executes(ctx -> {
                                    var p = ctx.getSource().getPlayerOrException();
                                    dev.bs2mc.rpg.Hero.addGold(p, IntegerArgumentType.getInteger(ctx, "amount"));
                                    return hero(ctx.getSource());
                                })))
                // the game's items by hand (testing): into the party's bag; or used by the hero as from the menu
                .then(Commands.literal("item")
                        .requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                        .then(Commands.argument("id", IntegerArgumentType.integer(1, 9999))
                                .executes(ctx -> item(ctx.getSource(), IntegerArgumentType.getInteger(ctx, "id"), 1))
                                .then(Commands.argument("count", IntegerArgumentType.integer(-999, 999))
                                        .executes(ctx -> item(ctx.getSource(), IntegerArgumentType.getInteger(ctx, "id"),
                                                IntegerArgumentType.getInteger(ctx, "count"))))))
                // developers: every event of the maps (and the common events) run on a scratch state - what breaks (to the log)
                .then(Commands.literal("eventcheck")
                        .requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                        .then(Commands.argument("maps", com.mojang.brigadier.arguments.StringArgumentType.greedyString())
                                .executes(ctx -> eventCheck(ctx.getSource(),
                                        com.mojang.brigadier.arguments.StringArgumentType.getString(ctx, "maps").trim()))))
                // developers: which of the game's Ruby lines the mod does not run yet (to the log)
                .then(Commands.literal("rubycheck")
                        .requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                        .executes(ctx -> {
                            var list = dev.bs2mc.story.RubyCheck.unknown(410);
                            var log = com.mojang.logging.LogUtils.getLogger();
                            log.info("BS2 rubycheck: {} kinds of statements not run", list.size());
                            for (var e : list) log.info("BS2 rubycheck: {} x {}", e.getValue(), e.getKey().replace('\n', ' '));
                            ctx.getSource().sendSuccess(() -> Component.literal("BS2: " + list.size() + " kinds of Ruby lines not run (see the log)"), false);
                            return list.size();
                        }))
                // the game's screen effects by hand (rich_fog_start, start_noise, brain_noise_start, ..._stop / end_)
                .then(Commands.literal("effect")
                        .requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                        .then(Commands.argument("line", com.mojang.brigadier.arguments.StringArgumentType.greedyString())
                                .executes(ctx -> dev.bs2mc.story.StoryRunner.effects(ctx.getSource().getServer(),
                                        com.mojang.brigadier.arguments.StringArgumentType.getString(ctx, "line")) ? 1 : 0)))
                .then(Commands.literal("use")
                        .requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                        .then(Commands.argument("id", IntegerArgumentType.integer(1, 9999))
                                .executes(ctx -> dev.bs2mc.rpg.Menus.useItem(ctx.getSource().getPlayerOrException(),
                                        IntegerArgumentType.getInteger(ctx, "id")) ? 1 : 0)))
                // the hero's skills: list them / learn one / use one as if picked in the V menu
                .then(Commands.literal("skill")
                        .requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                        .executes(ctx -> {
                            var p = ctx.getSource().getPlayerOrException();
                            var ids = dev.bs2mc.rpg.Skills.known(p);
                            StringBuilder sb = new StringBuilder("MP " + dev.bs2mc.rpg.Hero.mp(p) + ":");
                            for (int id : ids) { var s = dev.bs2mc.rpg.Skills.raw(id); sb.append(' ').append(id).append(' ').append(s.s("name")).append(';'); }
                            ctx.getSource().sendSuccess(() -> Component.literal(sb.toString()), false);
                            return ids.size();
                        })
                        .then(Commands.literal("learn").then(Commands.argument("id", IntegerArgumentType.integer(1, 9999))
                                .executes(ctx -> { dev.bs2mc.rpg.Hero.learn(ctx.getSource().getPlayerOrException(), IntegerArgumentType.getInteger(ctx, "id"), true); return 1; })))
                        .then(Commands.argument("id", IntegerArgumentType.integer(1, 9999))
                                .executes(ctx -> dev.bs2mc.rpg.Skills.use(ctx.getSource().getPlayerOrException(),
                                        IntegerArgumentType.getInteger(ctx, "id")) ? 1 : 0)))
                // the story's flags by hand (testing a scene, getting past one that does not run yet)
                .then(Commands.literal("switch")
                        .requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                        .then(Commands.argument("id", IntegerArgumentType.integer(1, 9999))
                                .executes(ctx -> flag(ctx.getSource(), 's', IntegerArgumentType.getInteger(ctx, "id"), null))
                                .then(Commands.literal("on").executes(ctx -> flag(ctx.getSource(), 's', IntegerArgumentType.getInteger(ctx, "id"), 1)))
                                .then(Commands.literal("off").executes(ctx -> flag(ctx.getSource(), 's', IntegerArgumentType.getInteger(ctx, "id"), 0)))))
                .then(Commands.literal("var")
                        .requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                        .then(Commands.argument("id", IntegerArgumentType.integer(1, 9999))
                                .executes(ctx -> flag(ctx.getSource(), 'v', IntegerArgumentType.getInteger(ctx, "id"), null))
                                .then(Commands.argument("value", IntegerArgumentType.integer())
                                        .executes(ctx -> flag(ctx.getSource(), 'v', IntegerArgumentType.getInteger(ctx, "id"),
                                                IntegerArgumentType.getInteger(ctx, "value")))))));
    }

    /** Restart the shared story only. Heroes and other world data belong to the save. */
    private static int newGame(CommandSourceStack source, boolean confirmed) {
        var server = source.getServer();
        if (StoryRunner.busy()) {
            source.sendFailure(Component.translatable("command.bs2mc.newgame_busy"));
            return 0;
        }
        int[] start = StoryData.start();
        if (start == null || start[0] <= 0) {
            source.sendFailure(Component.translatable("command.bs2mc.newgame_system"));
            return 0;
        }
        try {
            if (!StoryState.get(server).beginNewGame(confirmed,
                    () -> MapWorld.transferToStart(server, start[0], start[1], start[2]))) {
                source.sendFailure(Component.translatable("command.bs2mc.newgame_confirm"));
                return 0;
            }
        } catch (IOException | RuntimeException e) {
            com.mojang.logging.LogUtils.getLogger().warn("BS2: cannot start on map {}", start[0], e);
            source.sendFailure(Component.translatable("command.bs2mc.newgame_failed", e.toString()));
            return 0;
        }
        StoryRunner.reset();
        MapEvents.reset();
        // Dimension changes sent the previous story's effects during the move.
        for (var player : server.getPlayerList().getPlayers()) StoryRunner.effectsTo(player);
        source.sendSuccess(() -> Component.translatable("command.bs2mc.newgame_started", start[0]), true);
        return 1;
    }

    /** Shows (value null) or sets switch / variable {@code id} of the story. */
    private static int flag(CommandSourceStack source, char kind, int id, Integer value) {
        dev.bs2mc.story.StoryState st = dev.bs2mc.story.StoryState.get(source.getServer());
        if (value != null) {
            if (kind == 's') st.setSw(id, value != 0); else st.setVar(id, value);
        }
        String now = kind == 's' ? (st.sw(id) ? "on" : "off") : String.valueOf(st.var(id));
        source.sendSuccess(() -> Component.literal((kind == 's' ? "switch " : "variable ") + id + " = " + now), false);
        return 1;
    }

    /** The whole party to map {@code mapId} in Wonderland (built there the first time): cell (x, y), or its first entrance. */
    private static int enter(CommandSourceStack source, int mapId, int x, int y) {
        java.nio.file.Path json = dev.bs2mc.map.MapBuilder.jsonOf(mapId);
        if (!java.nio.file.Files.isRegularFile(json)) {
            source.sendFailure(Component.translatable("command.bs2mc.no_map", json.toString()));
            return 0;
        }
        try {
            if (x < 0) {
                int[] seed = dev.bs2mc.map.MapBuilder.entrance(mapId);
                x = seed[0];
                y = seed[1];
            }
            dev.bs2mc.map.MapWorld.transfer(source.getServer(), mapId, x, y, 2);
            return 1;
        } catch (java.io.IOException | RuntimeException e) {
            source.sendFailure(Component.literal(e.toString()));
            return 0;
        }
    }

    private static int build(CommandSourceStack source, int mapId) {
        java.nio.file.Path json = dev.bs2mc.map.MapBuilder.jsonOf(mapId);
        if (!java.nio.file.Files.isRegularFile(json)) {
            source.sendFailure(Component.translatable("command.bs2mc.no_map", json.toString()));
            return 0;
        }
        try {
            net.minecraft.core.BlockPos at = net.minecraft.core.BlockPos.containing(source.getPosition());
            long t0 = System.nanoTime();
            var m = dev.bs2mc.map.MapBuilder.build(source.getLevel(), mapId, at);
            long ms = (System.nanoTime() - t0) / 1_000_000;
            source.sendSuccess(() -> Component.translatable("command.bs2mc.built", mapId, m.width() * 2, m.height() * 2, ms), true);
            return 1;
        } catch (java.io.IOException | RuntimeException e) {
            source.sendFailure(Component.literal(e.toString()));
            return 0;
        }
    }

    private static int eventCheck(CommandSourceStack source, String arg) {
        GameFiles files = Bs2Game.files();
        if (files == null) return game(source);
        java.util.Set<Integer> maps = new java.util.LinkedHashSet<>();
        boolean all = arg.equals("all");
        if (!all) {
            for (String token : arg.split(" *, *| +", -1)) {
                if (!token.matches("[0-9]{1,3}") || Integer.parseInt(token) == 0) {
                    source.sendFailure(Component.translatable("command.bs2mc.eventcheck_maps"));
                    return 0;
                }
                maps.add(Integer.parseInt(token));
            }
        }
        for (int id = 1; id <= 999; id++) {
            if (!all && !maps.contains(id)) continue;
            boolean exists = files.exists(String.format(Locale.ROOT, "Data/Map%03d.rvdata2", id));
            if (all && exists) maps.add(id);
            if (!all && !exists) {
                source.sendFailure(Component.translatable("command.bs2mc.eventcheck_missing", id));
                return 0;
            }
        }
        if (maps.isEmpty()) {
            source.sendFailure(Component.translatable("command.bs2mc.eventcheck_maps"));
            return 0;
        }
        var report = dev.bs2mc.story.EventCheck.run(List.copyOf(maps), true);
        var log = com.mojang.logging.LogUtils.getLogger();
        for (String detail : report.details()) log.info("BS2 eventcheck: {}", detail);
        log.info("BS2 eventcheck: {}", report.summary());
        source.sendSuccess(() -> Component.translatable("command.bs2mc.eventcheck", maps.size(), report.pages(),
                report.exceptions(), report.unfinished(), report.skipped()), false);
        return 1;
    }

    private static int game(CommandSourceStack source) {
        GameFiles files = Bs2Game.files();
        if (files == null) {
            source.sendFailure(Component.translatable("command.bs2mc.no_game", Bs2Game.problem()));
            return 0;
        }
        int enemies = (int) Bs2Game.enemies().stream().filter(e -> e != null).count();
        source.sendSuccess(() -> Component.translatable("command.bs2mc.game", files.dir.toString(), enemies), false);
        return 1;
    }

    private static int enemies(CommandSourceStack source, String text) {
        if (Bs2Game.files() == null) return game(source);
        String needle = text.toLowerCase(Locale.ROOT);
        List<EnemyData> found = Bs2Game.enemies().stream()
                .filter(e -> e != null && !e.name().isEmpty() && e.name().toLowerCase(Locale.ROOT).contains(needle))
                .toList();
        int shown = Math.min(found.size(), 20);
        for (EnemyData e : found.subList(0, shown))
            source.sendSuccess(() -> Component.literal(String.format(Locale.ROOT, "%4d  %s  (HP %d, ATK %d)", e.id(), e.name(), e.mhp(), e.atk())), false);
        source.sendSuccess(() -> Component.translatable("command.bs2mc.enemies", found.size(), shown), false);
        return found.size();
    }

    private static int spawn(CommandSourceStack source, int id, boolean boss) {
        if (Bs2Game.files() == null) return game(source);
        EnemyData data = Bs2Game.enemy(id);
        if (data == null) {
            source.sendFailure(Component.translatable("command.bs2mc.no_enemy", id));
            return 0;
        }
        Bs2Enemy enemy = Bs2Mc.ENEMY.get().create(source.getLevel(), EntitySpawnReason.COMMAND);
        if (enemy == null) return 0;
        enemy.snapTo(source.getPosition(), source.getRotation().y, 0.0F);
        enemy.setEnemy(id, true);
        enemy.setBoss(boss);
        enemy.setPersistenceRequired();
        source.getLevel().addFreshEntity(enemy);
        EnemyRoster.get(source.getLevel()).add(enemy);        // a field enemy: a bonfire's rest brings it back
        source.sendSuccess(() -> Component.translatable("command.bs2mc.spawned", data.name(), id), true);
        return 1;
    }

    private static int reload(CommandSourceStack source) {
        Bs2Game.reload();
        dev.bs2mc.rpg.Hero.reload();
        dev.bs2mc.rpg.Skills.reload();
        return game(source);
    }

    private static int hero(CommandSourceStack src) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        var p = src.getPlayerOrException();
        var d = dev.bs2mc.rpg.Hero.of(p);
        int[] ps = dev.bs2mc.rpg.Hero.params(p);
        src.sendSuccess(() -> Component.translatable("command.bs2mc.hero", d.actor(), d.level(), d.exp(), d.gold(),
                dev.bs2mc.rpg.Hero.hp(p), ps[0], ps[2], ps[3], ps[6], String.join(", ", dev.bs2mc.rpg.Hero.equipNames(p).stream().filter(x -> !x.isEmpty()).toList())), false);
        return 1;
    }

    private static int item(CommandSourceStack source, int id, int count) {
        var st = dev.bs2mc.story.StoryState.get(source.getServer());
        st.add('i', id, Math.max(count, -st.count('i', id)));
        source.sendSuccess(() -> Component.literal("BS2: item " + id + " x" + st.count('i', id)), false);
        return 1;
    }

    /** {@code /bs2 tune [key value]}: the knobs listed, or one set (enemies about re-read their HP and speed). */
    private static int tune(CommandSourceStack src, String key, double value) {
        var server = src.getServer();
        if (key != null) {
            if (!dev.bs2mc.combat.Tune.KEYS.containsKey(key)) {
                src.sendFailure(Component.literal("BS2: no knob " + key + " (" + String.join(", ", dev.bs2mc.combat.Tune.KEYS.keySet()) + ")"));
                return 0;
            }
            dev.bs2mc.combat.Tune.set(server, key, value);
            int n = 0;
            for (var level : server.getAllLevels())
                for (var e : level.getEntities(dev.bs2mc.Bs2Mc.ENEMY.get(), x -> true)) { e.retune(); n++; }
            int m = n;
            src.sendSuccess(() -> Component.literal("BS2: " + key + " = " + value + " (" + m + " enemies updated)"), true);
            return 1;
        }
        StringBuilder b = new StringBuilder("BS2 tune (1 = as made):");
        for (var e : dev.bs2mc.combat.Tune.KEYS.entrySet())
            b.append("\n  ").append(e.getKey()).append(" = ").append(dev.bs2mc.combat.Tune.get(e.getKey())).append(" - ").append(e.getValue());
        src.sendSuccess(() -> Component.literal(b.toString()), false);
        return 1;
    }
}
