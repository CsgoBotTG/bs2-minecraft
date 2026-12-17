package dev.bs2mc.command;

import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import dev.bs2mc.data.Bs2Game;
import dev.bs2mc.data.GameFiles;
import dev.bs2mc.data.RObject;
import dev.bs2mc.rpg.Hero;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;

/** Names from the current RPG database. A search result only fills the input line. */
enum Catalog {
    ITEM("item", 'i'), WEAPON("weapon", 'w'), ARMOR("armor", 'a'), VAR("var", 'v'), SWITCH("switch", 's');

    final String word;
    final char kind;
    private GameFiles source;
    private List<Entry> entries = List.of();

    Catalog(String word, char kind) {
        this.word = word;
        this.kind = kind;
    }

    boolean gearOrItem() {
        return this != VAR && this != SWITCH;
    }

    private record Entry(int id, String name, String hint, String search) {
        boolean matches(String query) {
            return Integer.toString(id).startsWith(query) || search.contains(query);
        }

        Component label() {
            if (hint != null) return Component.translatable("command.bs2mc." + hint);
            return name.isBlank() ? Component.translatable("command.bs2mc.unnamed") : Component.literal(name);
        }
    }

    private Entry entry(int id, String raw) {
        String name = raw.strip();
        String key = name.toLowerCase(Locale.ROOT);
        if (this == VAR) switch (id) {
            case 11: return new Entry(id, name, "progress", key + " progress прогресс сюжет");
            case 29: return new Entry(id, name, "return_x", key + " return x возврат");
            case 30: return new Entry(id, name, "return_y", key + " return y возврат");
            case 31: return new Entry(id, name, "return_map", key + " return map карта возврат");
            case 34: return new Entry(id, name, "hospital", key + " hospital door дверь больницы");
            case 38: return new Entry(id, name, "sen", key + " sen сен");
        }
        return new Entry(id, name, null, key);
    }

    private synchronized List<Entry> entries() {
        GameFiles game = Bs2Game.files();
        if (game == null) return List.of();
        if (source == game) return entries;
        var result = new ArrayList<Entry>();
        if (gearOrItem()) {
            Hero.itemNames(kind).forEach((id, name) -> result.add(entry(id, name)));
        } else {
            try {
                if (game.loadData("System") instanceof RObject sys) {
                    var rows = sys.list(this == VAR ? "variables" : "switches");
                    for (int id = 1; id < rows.size(); id++) {
                        Entry e = entry(id, rows.get(id) instanceof String s ? s : "");
                        if (!e.name.isBlank() || e.hint != null) result.add(e);
                    }
                }
            } catch (IOException ex) {
                com.mojang.logging.LogUtils.getLogger().warn("Cannot read BS2 flag names", ex);
            }
        }
        source = game;
        entries = List.copyOf(result);
        return entries;
    }

    Component label(int id) {
        return entries().stream().filter(e -> e.id == id).findFirst().orElseGet(() -> entry(id, "")).label();
    }

    CompletableFuture<Suggestions> suggest(SuggestionsBuilder builder) {
        String query = builder.getRemainingLowerCase().strip();
        entries().stream().filter(e -> e.matches(query)).limit(60)
                .forEach(e -> builder.suggest(e.id, e.label()));
        return builder.buildFuture();
    }

    int find(CommandSourceStack src, String query) {
        String key = query.strip().toLowerCase(Locale.ROOT);
        var found = entries().stream().filter(e -> e.matches(key)).toList();
        if (found.isEmpty()) {
            src.sendFailure(Component.translatable("command.bs2mc.not_found", query));
            return 0;
        }
        for (Entry e : found.stream().limit(10).toList()) {
            String cmd = "/bs2 " + (gearOrItem() ? "give " : "") + word + " " + e.id;
            src.sendSystemMessage(Component.literal(cmd + "  ").append(e.label()).withStyle(style ->
                    style.withClickEvent(new ClickEvent.SuggestCommand(cmd + " "))));
        }
        src.sendSystemMessage(Component.translatable("command.bs2mc.results", Math.min(10, found.size()), found.size()));
        return found.size();
    }
}
