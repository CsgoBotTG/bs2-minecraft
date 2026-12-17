package dev.bs2mc.rpg;

import dev.bs2mc.data.RObject;
import dev.bs2mc.net.MenuPayload;
import dev.bs2mc.story.GameScripts;
import dev.bs2mc.story.StoryState;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.BooleanSupplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The game's synthesis (its script "RGSS3 アイテム合成", Scene_ItemSynthesis): weapon upgrades - a weapon +1 is made of the
 * weapon before it and titanite-like items. The recipes are read from the game's own script
 * ({@code W_recipe[102] = [0, ["I",26,1],["W",101,1]]}); which of them the shop offers, the story turns on with
 * {@code w_recipe_switch_on(id)} (kept in {@link StoryState} as flags). Materials come from the party's bag, the souls
 * (the recipe's price, 0 in BS2) from the one who makes it.
 */
public final class Synthesis {
    private Synthesis() {}

    /** One material: kind 'i' / 'w' / 'a', id, how many. */
    public record Part(char kind, int id, int count) {}

    public record Recipe(char kind, int id, int price, List<Part> parts) {}

    private static final Pattern RECIPE = Pattern.compile("([IWA])_recipe\\[(\\d+)]\\s*=\\s*\\[\\s*(\\d+)\\s*,(.*)]");
    private static final Pattern PART = Pattern.compile("\\[\\s*\"([IWA])\"\\s*,\\s*(\\d+)\\s*,\\s*(\\d+)\\s*]");

    private static List<Recipe> recipes;

    /** Every recipe of the game's script, in its order (empty without the game). */
    public static synchronized List<Recipe> all() {
        if (recipes != null) return recipes;
        List<Recipe> out = new ArrayList<>();
        String src = GameScripts.withoutComments(GameScripts.find("W_recipe"));
        for (String line : src.split("\\r?\\n")) {
            Matcher m = RECIPE.matcher(line.trim());
            if (!m.matches()) continue;
            List<Part> parts = new ArrayList<>();
            Matcher pm = PART.matcher(m.group(4));
            while (pm.find()) {
                int id = Integer.parseInt(pm.group(2)), n = Integer.parseInt(pm.group(3));
                if (id > 0 && n > 0) parts.add(new Part(Character.toLowerCase(pm.group(1).charAt(0)), id, n));
            }
            if (!parts.isEmpty())
                out.add(new Recipe(Character.toLowerCase(m.group(1).charAt(0)), Integer.parseInt(m.group(2)), Integer.parseInt(m.group(3)), List.copyOf(parts)));
        }
        return recipes = List.copyOf(out);
    }

    /** For a fresh game folder (config changed): read again. */
    public static synchronized void clear() {
        recipes = null;
    }

    public static boolean on(StoryState s, char kind, int id) {
        return s.flag("rcp" + kind + id) != null;
    }

    /** The story turns recipe {@code id} of {@code kind} on or off (id 0: every recipe of the kind). */
    public static void set(StoryState s, char kind, int id, boolean on) {
        if (id != 0) { s.setFlag("rcp" + kind + id, on ? "1" : null); return; }
        for (Recipe r : all()) if (r.kind == kind) s.setFlag("rcp" + kind + r.id, on ? "1" : null);
    }

    // ---- the screen: as the shop's (MenuPayload "synth") --------------------------------------------------------------

    private static final Map<UUID, List<Recipe>> OPEN = new HashMap<>();

    /** Opens the recipes the story has turned on for {@code p}; done when the screen closes. Null: none to show. */
    public static BooleanSupplier open(ServerPlayer p) {
        StoryState s = StoryState.get(p.level().getServer());
        List<Recipe> list = new ArrayList<>();
        for (Recipe r : all()) if (on(s, r.kind, r.id) && Hero.dbItem(r.kind, r.id) != null) list.add(r);
        UUID id = p.getUUID();
        OPEN.put(id, list);
        send(p);
        var server = p.level().getServer();
        return () -> !OPEN.containsKey(id) || server.getPlayerList().getPlayer(id) == null;
    }

    private static boolean canMake(ServerPlayer p, StoryState s, Recipe r) {
        if (Hero.of(p).gold() < r.price || s.count(r.kind, r.id) >= 99) return false;
        for (Part q : r.parts) if (s.count(q.kind, q.id) < q.count) return false;
        return true;
    }

    private static void send(ServerPlayer p) {
        List<Recipe> list = OPEN.get(p.getUUID());
        if (list == null) return;
        StoryState s = StoryState.get(p.level().getServer());
        List<MenuPayload.Entry> e = new ArrayList<>();
        for (Recipe r : list) {
            RObject o = Hero.dbItem(r.kind, r.id);
            StringBuilder need = new StringBuilder();
            for (Part q : r.parts) {
                RObject m = Hero.dbItem(q.kind, q.id);
                if (!need.isEmpty()) need.append(", ");
                need.append(m == null ? "?" : m.s("name")).append(' ').append(s.count(q.kind, q.id)).append('/').append(q.count);
            }
            String right = s.count(r.kind, r.id) > 0 ? "(" + s.count(r.kind, r.id) + ")" : "";
            e.add(new MenuPayload.Entry(o.s("name"), need + (r.price > 0 ? "; " + r.price : ""), right, canMake(p, s, r), false));
        }
        if (e.isEmpty()) e.add(new MenuPayload.Entry(Component.translatable("screen.bs2mc.synth_none").getString(), "", "", false, false));
        PacketDistributor.sendToPlayer(p, new MenuPayload("synth", Component.translatable("screen.bs2mc.synth").getString(),
                Component.translatable("hud.bs2mc.hero_souls", Hero.of(p).gold()).getString(), e));
    }

    /** A pick on the screen: index of the recipe, or below 0 to close. */
    public static void pick(ServerPlayer p, int index) {
        List<Recipe> list = OPEN.get(p.getUUID());
        if (list == null) return;
        if (index < 0) { OPEN.remove(p.getUUID()); return; }
        if (index >= list.size()) return;
        Recipe r = list.get(index);
        StoryState s = StoryState.get(p.level().getServer());
        if (!canMake(p, s, r)) return;
        Hero.addGold(p, -r.price);
        for (Part q : r.parts) {
            s.add(q.kind, q.id, -q.count);
            Hero.itemUsed(p, q.kind, q.id, q.count);
        }
        s.add(r.kind, r.id, 1);
        p.level().playSound(null, p.blockPosition(), SoundEvents.SMITHING_TABLE_USE, SoundSource.PLAYERS, 0.8F, 1.0F);
        send(p);
    }

    public static void reset() {
        OPEN.clear();
    }
}
