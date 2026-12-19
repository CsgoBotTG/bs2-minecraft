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

/** Player commands and operator-only playtest tools under /bs2. */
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
        if (Commands.hasPermission(Commands.LEVEL_GAMEMASTERS).test(src)) hint(src, "god");
        summary(src);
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
        java.util.function.Predicate<CommandSourceStack> op = Commands.hasPermission(Commands.LEVEL_GAMEMASTERS);
        var find = Commands.literal("find").requires(op).executes(c -> hint(c.getSource(), "find"));
        var give = Commands.literal("give").requires(op).executes(c -> hint(c.getSource(), "give"));
        for (Catalog catalog : Catalog.values()) {
            find.then(Commands.literal(catalog.word)
                    .executes(c -> catalog.find(c.getSource(), ""))
                    .then(Commands.argument("text", StringArgumentType.greedyString())
                            .executes(c -> catalog.find(c.getSource(), StringArgumentType.getString(c, "text")))));
            if (catalog.gearOrItem()) give.then(Commands.literal(catalog.word)
                    .executes(c -> hint(c.getSource(), "give"))
                    .then(grant(catalog, 1, 99)));
        }

        var diagnostics = Commands.literal("dev").requires(op).executes(c -> hint(c.getSource(), "dev"))
                .then(Commands.literal("enemies")
                        .executes(ctx -> enemies(ctx.getSource(), ""))
                        .then(Commands.argument("text", StringArgumentType.greedyString())
                                .executes(ctx -> enemies(ctx.getSource(), StringArgumentType.getString(ctx, "text")))))
                .then(Commands.literal("enemy")
                        .requires(op)
                        .then(Commands.argument("id", IntegerArgumentType.integer(1))
                                .executes(ctx -> spawn(ctx.getSource(), IntegerArgumentType.getInteger(ctx, "id"), false))
                                .then(Commands.literal("boss")
                                        .executes(ctx -> spawn(ctx.getSource(), IntegerArgumentType.getInteger(ctx, "id"), true)))))
                .then(Commands.literal("anim")                    // one of the game's animations: on you, or on an event of the party's map
                        .requires(op)
                        .then(Commands.argument("id", IntegerArgumentType.integer(1))
                                .executes(ctx -> dev.bs2mc.story.StoryRunner.debugAnimation(ctx.getSource().getServer(), IntegerArgumentType.getInteger(ctx, "id"), -1))
                                .then(Commands.argument("event", IntegerArgumentType.integer(1))
                                        .executes(ctx -> dev.bs2mc.story.StoryRunner.debugAnimation(ctx.getSource().getServer(),
                                                IntegerArgumentType.getInteger(ctx, "id"), IntegerArgumentType.getInteger(ctx, "event"))))))
                .then(Commands.literal("tune")                    // balance knobs for a playtest (combat.Tune), kept with the world
                        .requires(op)
                        .executes(ctx -> tune(ctx.getSource(), null, 0))
                        .then(Commands.argument("key", StringArgumentType.word())
                                .suggests((c, b) -> net.minecraft.commands.SharedSuggestionProvider.suggest(dev.bs2mc.combat.Tune.KEYS.keySet(), b))
                                .then(Commands.argument("value", com.mojang.brigadier.arguments.DoubleArgumentType.doubleArg(0.05, 20))
                                        .executes(ctx -> tune(ctx.getSource(), StringArgumentType.getString(ctx, "key"),
                                                com.mojang.brigadier.arguments.DoubleArgumentType.getDouble(ctx, "value"))))))
                .then(Commands.literal("build")
                        .requires(op)
                        .then(Commands.literal("all").executes(ctx -> {      // every voxelized map now (a check: ~0.2 s a map)
                            int n = dev.bs2mc.map.MapBuilder.buildAll();
                            ctx.getSource().sendSuccess(() -> Component.translatable("command.bs2mc.build_all", n), true);
                            return n;
                        }))
                        .then(Commands.argument("map", IntegerArgumentType.integer(1, 999))
                                .executes(ctx -> build(ctx.getSource(), IntegerArgumentType.getInteger(ctx, "map")))))
                .then(Commands.literal("reload")
                        .requires(op)
                        .executes(ctx -> reload(ctx.getSource())))
                .then(Commands.literal("eventcheck")
                        .requires(op)
                        .then(Commands.argument("maps", com.mojang.brigadier.arguments.StringArgumentType.greedyString())
                                .executes(ctx -> eventCheck(ctx.getSource(),
                                        com.mojang.brigadier.arguments.StringArgumentType.getString(ctx, "maps").trim()))))
                .then(Commands.literal("rubycheck")
                        .requires(op)
                        .executes(ctx -> {
                            var list = dev.bs2mc.story.RubyCheck.unknown(410);
                            var log = com.mojang.logging.LogUtils.getLogger();
                            log.info("BS2 rubycheck: {} kinds of statements not run", list.size());
                            for (var e : list) log.info("BS2 rubycheck: {} x {}", e.getValue(), e.getKey().replace('\n', ' '));
                            ctx.getSource().sendSuccess(() -> Component.translatable("command.bs2mc.ruby", list.size()), false);
                            return list.size();
                        }))
                .then(Commands.literal("effect")
                        .requires(op)
                        .then(Commands.argument("line", com.mojang.brigadier.arguments.StringArgumentType.greedyString())
                                .executes(ctx -> dev.bs2mc.story.StoryRunner.effects(ctx.getSource().getServer(),
                                        com.mojang.brigadier.arguments.StringArgumentType.getString(ctx, "line")) ? 1 : 0)));

        dispatcher.register(Commands.literal("bs2")
                .executes(c -> summary(c.getSource()))
                .then(Commands.literal("help").executes(c -> help(c.getSource())))
                .then(diagnostics).then(find).then(give)
                .then(Commands.literal("item").requires(op).executes(c -> hint(c.getSource(), "give"))
                        .then(grant(Catalog.ITEM, -999, 999)))
                .then(Commands.literal("sen").requires(op)
                        .executes(c -> flag(c.getSource(), 'v', StoryState.SEN, null))
                        .then(Commands.argument("value", IntegerArgumentType.integer())
                                .executes(c -> flag(c.getSource(), 'v', StoryState.SEN, IntegerArgumentType.getInteger(c, "value")))))
                .then(Commands.literal("god")
                        .requires(op)
                        .executes(ctx -> god(ctx.getSource(), null))
                        .then(Commands.literal("on").executes(ctx -> god(ctx.getSource(), true)))
                        .then(Commands.literal("off").executes(ctx -> god(ctx.getSource(), false))))
                .then(Commands.literal("game").executes(ctx -> game(ctx.getSource())))
                .then(Commands.literal("story")
                        .executes(ctx -> {
                            String w = dev.bs2mc.story.StoryRunner.where();
                            ctx.getSource().sendSuccess(() -> Component.literal("BS2: " + w), false);
                            return 1;
                        }))
                .then(Commands.literal("enter")
                        .requires(op)
                        .then(Commands.argument("map", IntegerArgumentType.integer(1, 999))
                                .executes(ctx -> enter(ctx.getSource(), IntegerArgumentType.getInteger(ctx, "map"), -1, -1))
                                .then(Commands.argument("x", IntegerArgumentType.integer(0, 999))
                                        .then(Commands.argument("y", IntegerArgumentType.integer(0, 999))
                                                .executes(ctx -> enter(ctx.getSource(), IntegerArgumentType.getInteger(ctx, "map"),
                                                        IntegerArgumentType.getInteger(ctx, "x"), IntegerArgumentType.getInteger(ctx, "y")))))))
                .then(Commands.literal("newgame")
                        .requires(op)
                        .executes(ctx -> newGame(ctx.getSource(), false))
                        .then(Commands.literal("confirm").executes(ctx -> newGame(ctx.getSource(), true))))
                .then(Commands.literal("hero").executes(ctx -> hero(ctx.getSource())))
                .then(Commands.literal("menu").executes(ctx -> {
                    dev.bs2mc.rpg.Menus.pick(ctx.getSource().getPlayerOrException(), "hero", -2);
                    return 1;
                }))
                .then(Commands.literal("souls")
                        .requires(op)
                        .then(Commands.argument("amount", IntegerArgumentType.integer(-99_999_999, 99_999_999))
                                .executes(ctx -> {
                                    var p = ctx.getSource().getPlayerOrException();
                                    dev.bs2mc.rpg.Hero.addGold(p, IntegerArgumentType.getInteger(ctx, "amount"));
                                    return hero(ctx.getSource());
                                })))
                .then(Commands.literal("use")
                        .requires(op)
                        .then(Commands.argument("id", IntegerArgumentType.integer(1, 9999))
                                .suggests((c, b) -> Catalog.ITEM.suggest(b))
                                .executes(ctx -> dev.bs2mc.rpg.Menus.useItem(ctx.getSource().getPlayerOrException(),
                                        IntegerArgumentType.getInteger(ctx, "id")) ? 1 : 0)))
                .then(Commands.literal("skill")
                        .requires(op)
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
                .then(Commands.literal("switch")
                        .requires(op)
                        .executes(c -> hint(c.getSource(), "switch"))
                        .then(Commands.argument("id", IntegerArgumentType.integer(1, 9999))
                                .suggests((c, b) -> Catalog.SWITCH.suggest(b))
                                .executes(ctx -> flag(ctx.getSource(), 's', IntegerArgumentType.getInteger(ctx, "id"), null))
                                .then(Commands.literal("on").executes(ctx -> flag(ctx.getSource(), 's', IntegerArgumentType.getInteger(ctx, "id"), 1)))
                                .then(Commands.literal("off").executes(ctx -> flag(ctx.getSource(), 's', IntegerArgumentType.getInteger(ctx, "id"), 0)))))
                .then(Commands.literal("var")
                        .requires(op)
                        .executes(c -> {
                            hint(c.getSource(), "var");
                            for (int id : new int[]{38, 11, 29, 30, 31, 34}) flag(c.getSource(), 'v', id, null);
                            return 1;
                        })
                        .then(Commands.argument("id", IntegerArgumentType.integer(1, 9999))
                                .suggests((c, b) -> Catalog.VAR.suggest(b))
                                .executes(ctx -> flag(ctx.getSource(), 'v', IntegerArgumentType.getInteger(ctx, "id"), null))
                                .then(Commands.argument("value", IntegerArgumentType.integer())
                                        .executes(ctx -> flag(ctx.getSource(), 'v', IntegerArgumentType.getInteger(ctx, "id"),
                                                IntegerArgumentType.getInteger(ctx, "value")))))));
    }

    private static com.mojang.brigadier.builder.RequiredArgumentBuilder<CommandSourceStack, Integer> grant(
            Catalog catalog, int min, int max) {
        return Commands.argument("id", IntegerArgumentType.integer(1, 9999))
                .suggests((c, b) -> catalog.suggest(b))
                .executes(c -> item(c.getSource(), catalog, IntegerArgumentType.getInteger(c, "id"), 1))
                .then(Commands.argument("count", IntegerArgumentType.integer(min, max))
                        .executes(c -> item(c.getSource(), catalog, IntegerArgumentType.getInteger(c, "id"),
                                IntegerArgumentType.getInteger(c, "count"))));
    }

    private static int hint(CommandSourceStack src, String topic) {
        src.sendSystemMessage(Component.translatable("help.bs2mc." + topic));
        return 1;
    }

    private static int summary(CommandSourceStack src) {
        hint(src, "commands");
        if (Commands.hasPermission(Commands.LEVEL_GAMEMASTERS).test(src)) {
            hint(src, "give");
            hint(src, "var");
            hint(src, "admin");
        }
        return 1;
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
        Catalog catalog = kind == 's' ? Catalog.SWITCH : Catalog.VAR;
        source.sendSuccess(() -> Component.literal((kind == 's' ? "S" : "V") + id + "  ")
                .append(catalog.label(id)).append(" = " + now), false);
        return 1;
    }

    /** The whole party to map {@code mapId} in Wonderland (built there the first time): cell (x, y), or its first entrance. */
    private static int enter(CommandSourceStack source, int mapId, int x, int y) {
        // Unloading a live encounter leaves its 301 checkpoint on the old map. Story recovery
        // then waits for that arena forever, even while another map queues new region calls.
        var battle = StoryState.get(source.getServer()).battle();
        if (battle != null && battle.arena() != mapId) {
            source.sendFailure(Component.translatable("command.bs2mc.enter_battle", battle.arena()));
            return 0;
        }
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

    private static int item(CommandSourceStack source, Catalog catalog, int id, int count) {
        var row = dev.bs2mc.rpg.Hero.dbItem(catalog.kind, id);
        if (row == null || row.s("name").isBlank()) {
            source.sendFailure(Component.translatable("command.bs2mc.unknown_item", catalog.word, id));
            return 0;
        }
        var st = StoryState.get(source.getServer());
        int before = st.count(catalog.kind, id);
        int after = Math.clamp(before + count, 0, 99);
        if (before != after) st.add(catalog.kind, id, after - before);
        source.sendSuccess(() -> Component.translatable("command.bs2mc.bag", row.s("name"),
                catalog.word, id, before, after), false);
        return 1;
    }

    /** {@code /bs2 dev tune [key value]}: the knobs listed, or one set (enemies about re-read their HP and speed). */
    private static int tune(CommandSourceStack src, String key, double value) {
        var server = src.getServer();
        if (key != null) {
            if (!dev.bs2mc.combat.Tune.KEYS.containsKey(key)) {
                src.sendFailure(Component.translatable("command.bs2mc.unknown_tune", key, String.join(", ", dev.bs2mc.combat.Tune.KEYS.keySet())));
                return 0;
            }
            dev.bs2mc.combat.Tune.set(server, key, value);
            int n = 0;
            for (var level : server.getAllLevels())
                for (var e : level.getEntities(dev.bs2mc.Bs2Mc.ENEMY.get(), x -> true)) { e.retune(); n++; }
            int m = n;
            src.sendSuccess(() -> Component.translatable("command.bs2mc.tuned", key, value, m), true);
            return 1;
        }
        var lines = Component.translatable("command.bs2mc.tune");
        for (String name : dev.bs2mc.combat.Tune.KEYS.keySet())
            lines.append("\n  " + name + " = " + dev.bs2mc.combat.Tune.get(name) + " · ")
                    .append(Component.translatable("command.bs2mc.tune." + name));
        src.sendSuccess(() -> lines, false);
        return 1;
    }
}
