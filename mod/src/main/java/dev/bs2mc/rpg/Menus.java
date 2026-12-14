package dev.bs2mc.rpg;

import dev.bs2mc.data.RObject;
import dev.bs2mc.net.MenuPayload;
import dev.bs2mc.story.PartyDeath;
import dev.bs2mc.story.StoryRunner;
import dev.bs2mc.story.StoryState;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.StringJoiner;
import java.util.UUID;
import java.util.function.BooleanSupplier;
import java.util.function.IntConsumer;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * The list menus: the game's shop (Shop Processing 302 - buy for souls; what is bought goes to the party's bag, as the
 * story counts items) and the hero's menu (B: the equipment, the bag's weapons and armour to put on, its items to use).
 * The bag is the party's (the story's item counts: keys, flags), the equipment and the souls each player's own.
 */
public final class Menus {
    private Menus() {}

    record Good(char kind, int id, int price) {}

    /** One line of the hero's menu and what picking it does. */
    record Act(String what, int id, int slot, int worn) {
        Act(String what, int id) { this(what, id, -1, 0); }
        Act(Hero.Data d, int slot, int id) { this("equip", id, slot, d.equip(slot)); }

        static Act putOn(Hero.Data d, char kind, int id, RObject o) {
            int slot = kind == 'w' ? 0 : Math.clamp(o.i("etype_id"), 1, 4);
            // A ring goes to the first free finger, or replaces ring 1 when all are occupied.
            if (slot == 4) for (int k = 4; k < Hero.SLOTS; k++) if (d.equip(k) == 0) { slot = k; break; }
            return new Act(d, slot, id);
        }

        /** Window_EquipItem#update_help: change just this slot on a copy, then compare the hero's totals. */
        String preview(Hero.Data d, int[] before, RObject o) {
            int[] projected = d.equips().clone();
            projected[slot] = id;
            String delta = changes(before, Hero.params(d, projected));
            if (id != 0 && slot >= 4) delta = slotName(slot) + "  " + delta;
            return delta + "\n" + description(o);
        }

        private char kind() { return slot == 0 ? 'w' : 'a'; }

        // Recheck both stacks and the slot as shown. StoryState.add silently caps a stack at 99.
        boolean canEquip(StoryState s, Hero.Data d) {
            return slot >= 0 && d.equip(slot) == worn && worn != id
                    && (id == 0 || s.count(kind(), id) > 0)
                    && (worn == 0 || s.count(kind(), worn) < 99);
        }

        boolean exchange(StoryState s, Hero.Data d, IntConsumer equip) {
            if (!canEquip(s, d)) return false;
            if (id != 0) s.add(kind(), id, -1);
            if (worn != 0) s.add(kind(), worn, 1);
            equip.accept(id);
            return true;
        }
    }

    private static final Map<UUID, List<Good>> SHOPS = new HashMap<>();
    private static final Map<UUID, View<Act>> HERO = new HashMap<>();
    private static long revision;

    /** A row number belongs to just one rendering, even if the bag changes between two clicks. */
    record View<T>(String token, List<T> actions) {
        static <T> View<T> create(String window, List<T> actions) {
            // A null action marks a heading or a disabled row.
            return new View<>(window + "#" + ++revision, java.util.Collections.unmodifiableList(new ArrayList<>(actions)));
        }

        T pick(String kind, int index) {
            if (!token.equals(kind) || index < 0 || index >= actions.size()) return null;
            return actions.get(index);
        }
    }

    // ---- the shop ------------------------------------------------------------------------------------------------

    /**
     * Shop Processing for {@code p}: goods as the command gives them (type 0 item / 1 weapon / 2 armour, id, price type
     * 0 the database's / 1 its own, price). What the event waits on: the shop closed.
     */
    public static BooleanSupplier openShop(ServerPlayer p, List<int[]> goods) {
        List<Good> list = new ArrayList<>();
        for (int[] g : goods) {
            char kind = g[0] == 1 ? 'w' : g[0] == 2 ? 'a' : 'i';
            RObject o = Hero.dbItem(kind, g[1]);
            if (o == null) continue;
            list.add(new Good(kind, g[1], g[2] == 0 ? o.i("price") : g[3]));
        }
        if (list.isEmpty()) return null;
        UUID id = p.getUUID();
        SHOPS.put(id, list);
        sendShop(p);
        var server = p.level().getServer();
        return () -> !SHOPS.containsKey(id) || server.getPlayerList().getPlayer(id) == null;
    }

    private static void sendShop(ServerPlayer p) {
        List<Good> goods = SHOPS.get(p.getUUID());
        if (goods == null) return;
        StoryState s = StoryState.get(p.level().getServer());
        Hero.Data d = Hero.of(p);
        int souls = d.gold();
        int[] ps = Hero.params(p);
        List<MenuPayload.Entry> e = new ArrayList<>();
        for (Good g : goods) {
            RObject o = Hero.dbItem(g.kind, g.id);
            String right = g.price + (s.count(g.kind, g.id) > 0 ? "  (" + s.count(g.kind, g.id) + ")" : "");
            String about = g.kind == 'i' ? description(o) : Act.putOn(d, g.kind, g.id, o).preview(d, ps, o);
            e.add(new MenuPayload.Entry(o.s("name"), about, right, souls >= g.price, false));
        }
        PacketDistributor.sendToPlayer(p, new MenuPayload("shop", Component.translatable("screen.bs2mc.shop").getString(),
                Component.translatable("hud.bs2mc.hero_souls", souls).getString(), e));
    }

    private static void buy(ServerPlayer p, int index) {
        List<Good> goods = SHOPS.get(p.getUUID());
        if (goods == null || index < 0 || index >= goods.size()) return;
        Good g = goods.get(index);
        StoryState s = StoryState.get(p.level().getServer());
        if (Hero.of(p).gold() < g.price || s.count(g.kind, g.id) >= 99) return;
        Hero.addGold(p, -g.price);
        s.add(g.kind, g.id, 1);
        p.level().playSound(null, p.blockPosition(), SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.PLAYERS, 0.6F, 0.8F);
        sendShop(p);
    }

    // ---- the hero's menu -----------------------------------------------------------------------------------------

    private static final String[] SLOTS = {"slot.bs2mc.weapon", "slot.bs2mc.shield", "slot.bs2mc.head", "slot.bs2mc.body"};

    private static String slotName(int slot) {
        return slot >= 4 ? Component.translatable("slot.bs2mc.accessory", slot - 3).getString()
                : Component.translatable(SLOTS[slot]).getString();
    }

    private static boolean heroAllowed(ServerPlayer p) {
        return p.isAlive() && !p.isSpectator() && !PartyDeath.downed(p) && !StoryRunner.busy()
                && StoryState.get(p.level().getServer()).flag("noMenu") == null;
    }

    /** A selection made before the party started an event must not outlive that event. */
    public static void closeHeroes(net.minecraft.server.MinecraftServer server) {
        if (HERO.isEmpty()) return;
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            if (HERO.containsKey(p.getUUID()) && p.connection != null && p.connection.hasChannel(MenuPayload.TYPE))
                PacketDistributor.sendToPlayer(p, new MenuPayload("hero", "", "", List.of()));
        }
        HERO.clear();
    }

    public static void leave(ServerPlayer p) {
        HERO.remove(p.getUUID());
        SHOPS.remove(p.getUUID());
        Synthesis.pick(p, -1);
        Skills.pick(p, -1);
    }

    static void openHero(ServerPlayer p) {
        if (!heroAllowed(p)) return;
        StoryState s = StoryState.get(p.level().getServer());
        Hero.Data d = Hero.of(p);
        int[] ps = Hero.params(p);
        List<MenuPayload.Entry> e = new ArrayList<>();
        List<Act> acts = new ArrayList<>();
        e.add(header("screen.bs2mc.equipment")); acts.add(null);
        for (int k = 0; k < Hero.SLOTS; k++) {
            RObject o = Hero.dbItem(k == 0 ? 'w' : 'a', d.equip(k));
            Act off = new Act(d, k, 0);
            boolean enabled = o != null && off.canEquip(s, d);
            e.add(new MenuPayload.Entry(slotName(k) + ": " + (o == null ? "—" : o.s("name")),
                    o == null ? "" : off.preview(d, ps, o), "", enabled, false));
            acts.add(enabled ? off : null);
        }
        e.add(header("screen.bs2mc.bag")); acts.add(null);
        for (char kind : new char[] {'w', 'a'}) for (int id : s.owned(kind)) {
            RObject o = Hero.dbItem(kind, id);
            if (o == null) continue;
            Act on = Act.putOn(d, kind, id, o);
            boolean enabled = on.canEquip(s, d);
            e.add(new MenuPayload.Entry(o.s("name"), on.preview(d, ps, o), "×" + s.count(kind, id), enabled, false));
            acts.add(enabled ? on : null);
        }
        e.add(header("screen.bs2mc.items")); acts.add(null);
        for (int id : s.owned('i')) {
            RObject o = Hero.dbItem('i', id);
            if (o == null) continue;
            boolean usable = canUseFromMenu(o);
            e.add(new MenuPayload.Entry(o.s("name"), description(o), "×" + s.count('i', id), usable, false));
            acts.add(new Act("use", id));
        }
        List<Integer> spirits = s.owned('s');
        if (!spirits.isEmpty()) {                            // the covenant: whom this hero is pledged to (each their own)
            e.add(header("screen.bs2mc.covenant")); acts.add(null);
            for (int n : spirits) {
                String name = Hero.spiritName(n);
                if (name.isEmpty()) continue;
                boolean mine = d.partner() == n;
                e.add(new MenuPayload.Entry((mine ? "▶ " : "") + name, Component.translatable(mine ? "screen.bs2mc.covenant_off" : "screen.bs2mc.covenant_on").getString(),
                        "", true, false));
                acts.add(new Act("pledge", n));
            }
        }
        var view = View.create("hero", acts);
        HERO.put(p.getUUID(), view);
        String footer = Component.translatable("screen.bs2mc.hero_line", d.level(), Hero.hp(p), ps[0], ps[2], ps[3], ps[6], d.gold()).getString();
        PacketDistributor.sendToPlayer(p, new MenuPayload(view.token(), Component.translatable("screen.bs2mc.hero").getString(), footer, e));
    }

    private static MenuPayload.Entry header(String key) {
        return new MenuPayload.Entry(Component.translatable(key).getString(), "", "", false, true);
    }

    private static void heroPick(ServerPlayer p, String kind, int index) {
        if (!heroAllowed(p)) {
            HERO.remove(p.getUUID());
            return;
        }
        var view = HERO.get(p.getUUID());
        if (view == null) return;
        if (index == -1 && view.token().equals(kind)) HERO.remove(p.getUUID());
        Act a = view.pick(kind, index);
        if (a == null) return;
        StoryState s = StoryState.get(p.level().getServer());
        Hero.Data d = Hero.of(p);
        switch (a.what) {
            case "equip" -> {
                if (a.exchange(s, d, id -> Hero.equip(p, a.slot, id)) && a.id != 0)
                    p.level().playSound(null, p.blockPosition(), SoundEvents.ARMOR_EQUIP_IRON.value(), SoundSource.PLAYERS, 0.8F, 1.0F);
            }
            case "pledge" -> {                                // pledge to it, or (pledged already) break it
                if (s.count('s', a.id) <= 0) return;
                Hero.pledge(p, d.partner() == a.id ? 0 : a.id);
                p.level().playSound(null, p.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 1.0F, 0.8F);
            }
            case "use" -> {
                if (!useItem(p, a.id) || StoryRunner.busy()) return;
            }
            default -> {}
        }
        openHero(p);
    }

    /** VR menuUsable: category controls the tab, not use. The key item I67 runs CE36. */
    static boolean canUseFromMenu(RObject item) {
        if (item == null || item.list("effects").isEmpty()) return false;
        int occasion = item.i("occasion"), scope = item.i("scope");
        return (occasion == 0 || occasion == 2) && (scope < 1 || scope > 6);
    }

    /** The hero of {@code p} uses item {@code id} from the party's bag, as from the menu. */
    public static boolean useItem(ServerPlayer p, int id) {
        if (!heroAllowed(p)) return false;
        StoryState s = StoryState.get(p.level().getServer());
        RObject o = Hero.dbItem('i', id);
        if (!canUseFromMenu(o) || s.count('i', id) <= 0 || !reserveEvents(p, o) || !applyEffects(p, o)) return false;
        if (o.b("consumable")) s.add('i', id, -1);
        return true;
    }

    /** No healing, MP cost or item consumption if an accompanying common event cannot be started. */
    static boolean reserveEvents(ServerPlayer p, RObject item) {
        List<Integer> events = new ArrayList<>();
        for (Object eo : item.list("effects"))
            if (eo instanceof RObject ef && ef.i("code") == 44) events.add(ef.i("data_id"));
        return events.isEmpty() || StoryRunner.queueItem(p, events);
    }

    /**
     * An item's (or a skill's) effects on the hero (RPG::UsableItem::Effect): 11 HP (rate, + points), 12 MP, 21 adds a
     * state (chance), 22 removes a state, 44 runs a
     * common event of the game (the coloured souls: how many to use, then the parameter up; the dead men's souls).
     */
    static boolean applyEffects(ServerPlayer p, RObject item) {
        if (item == null) return false;
        boolean did = false;
        int mhp = Hero.params(p)[0];
        for (Object eo : item.list("effects")) {
            if (!(eo instanceof RObject ef)) continue;
            switch (ef.i("code")) {
                case 11 -> {
                    double hp = ef.d("value1") * mhp + ef.d("value2");
                    if (hp > 0) { p.heal((float) (hp * Hero.pharmacology(p) / mhp * p.getMaxHealth())); did = true; }
                }
                case 12 -> {
                    int mp = (int) Math.round(ef.d("value1") * Hero.params(p)[1] + ef.d("value2"));
                    if (mp > 0) { Hero.addMp(p, mp); did = true; }
                }
                case 21 -> {
                    var st = dev.bs2mc.data.Bs2Game.state(ef.i("data_id"));
                    if (st != null && ef.i("data_id") > 1 && p.getRandom().nextDouble() < ef.d("value1")) {
                        dev.bs2mc.combat.PlayerStates.add((net.minecraft.server.level.ServerLevel) p.level(), p, st, p.getRandom());
                        did = true;
                    }
                }
                case 22 -> {
                    if (dev.bs2mc.combat.PlayerStates.has(p, ef.i("data_id"))) {
                        dev.bs2mc.combat.PlayerStates.remove(p, ef.i("data_id"), p.level().getGameTime());
                        did = true;
                    }
                }
                case 31, 32 -> {                            // a buff / debuff: ±25% of a parameter for value1 turns (VX Ace)
                    int k = ef.i("data_id"), turns = Math.max(1, (int) Math.round(ef.d("value1")));
                    boolean up = ef.i("code") == 31;
                    String name = new String[] {"HP", "MP", "ATK", "DEF", "MAT", "MDF", "AGI", "LUK"}[Math.clamp(k, 0, 7)] + (up ? " ↑" : " ↓");
                    var buff = new dev.bs2mc.data.StateData(9000 + (up ? 0 : 10) + k, name, 0, turns, turns, 2, false, 100, "", "",
                            java.util.List.of(new dev.bs2mc.data.StateData.Feature(21, k, up ? 1.25 : 0.75)));
                    dev.bs2mc.combat.PlayerStates.add((net.minecraft.server.level.ServerLevel) p.level(), p, buff, p.getRandom());
                    did = true;
                }
                case 42 -> {                                // grow: a parameter up for good (the coloured souls)
                    Hero.addParam(p, ef.i("data_id"), (int) Math.round(ef.d("value1")));
                    p.sendSystemMessage(Component.translatable("message.bs2mc.grow." + ef.i("data_id"), (int) Math.round(ef.d("value1"))), true);
                    did = true;
                }
                case 43 -> { Hero.learn(p, ef.i("data_id"), true); did = true; }   // learn a skill
                case 44 -> did = true; // already queued by reserveEvents
                default -> {}
            }
        }
        if (did) p.level().playSound(null, p.blockPosition(), SoundEvents.GENERIC_DRINK.value(), SoundSource.PLAYERS, 0.8F, 1.1F);
        return did;
    }

    private static String description(RObject o) {
        return o.s("description").replace("\r", "").replace('\n', ' ');
    }

    private static final String[] PARAMS = {"HP", "MP", "ATK", "DEF", "MAT", "MDF", "AGI", "LUK"};

    static String changes(int[] before, int[] after) {
        StringJoiner line = new StringJoiner("  ");
        for (int i = 0; i < PARAMS.length; i++)
            if (before[i] != after[i]) line.add(PARAMS[i] + " " + before[i] + " → " + after[i]);
        return line.length() == 0 ? Component.translatable("screen.bs2mc.stats_unchanged").getString() : line.toString();
    }

    // ---- picks from the client -------------------------------------------------------------------------------------

    public static void pick(ServerPlayer p, String kind, int index) {
        switch (kind) {
            case "shop" -> {
                if (index < 0) SHOPS.remove(p.getUUID());
                else buy(p, index);
            }
            case "synth" -> Synthesis.pick(p, index);
            case "skills" -> Skills.pick(p, index);
            case "skillcast" -> Skills.castQuick(p);
            case "skillnext" -> Skills.cycle(p, index);
            case "hero" -> {
                if (index == -2) openHero(p);
            }
            default -> {
                if (kind.startsWith("hero#")) heroPick(p, kind, index);
            }
        }
    }

    public static void reset() {
        SHOPS.clear();
        Synthesis.reset();
        Skills.reset();
        HERO.clear();
    }
}
