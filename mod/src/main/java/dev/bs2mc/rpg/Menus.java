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
 * The list menus: the game's shop (Shop Processing 302 - the event can forbid selling; purchases go to the bag, as the
 * story counts items) and the hero's menu (B: the equipment, the bag's weapons and armour to put on, its items to use).
 * The bag is the party's (the story's item counts: keys, flags), the equipment and the souls each player's own.
 */
public final class Menus {
    private Menus() {}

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
        String preview(Hero.Data d, int[] before, RObject o, MenuText ui) {
            int[] projected = d.equips().clone();
            projected[slot] = id;
            String delta = changes(before, Hero.params(d, projected), ui);
            if (id != 0 && slot >= 4) delta = slotName(ui, slot) + "  " + delta;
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

    private record Session(Shop shop, BooleanSupplier active) {}
    private static final Map<UUID, Session> SHOPS = new HashMap<>();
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

    /** Hold 302 until this player's entire shop closes, including nested quantity and list screens. */
    public static BooleanSupplier openShop(ServerPlayer p, List<int[]> goods, boolean purchaseOnly, BooleanSupplier active) {
        StoryState bag = StoryState.get(p.level().getServer());
        Shop shop = new Shop(goods, purchaseOnly, bag, MenuText.forPlayer(p));
        Session session = new Session(shop, active);
        UUID id = p.getUUID();
        SHOPS.put(id, session);
        PacketDistributor.sendToPlayer(p, shop.open(bag, Hero.of(p), Hero.ownsBag(p)));
        return () -> {
            if (SHOPS.get(id) != session) return true;
            if (active.getAsBoolean()) return false;
            SHOPS.remove(id);
            PacketDistributor.sendToPlayer(p, Shop.closed());
            return true;
        };
    }

    private static void shopPick(ServerPlayer p, Session session, String token, int index) {
        MenuPayload next = session.shop.pick(token, index, StoryState.get(p.level().getServer()),
                Hero.of(p), Hero.ownsBag(p), amount -> {
                    Hero.addGold(p, amount);
                    p.level().playSound(null, p.blockPosition(), SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.PLAYERS, 0.6F, 1.0F);
                });
        if (next == null) return;
        if (next.entries().isEmpty()) SHOPS.remove(p.getUUID());
        PacketDistributor.sendToPlayer(p, next);
    }

    // ---- the hero's menu -----------------------------------------------------------------------------------------

    private static final String[] SLOTS = {"slot.bs2mc.weapon", "slot.bs2mc.shield", "slot.bs2mc.head", "slot.bs2mc.body"};

    private static String slotName(MenuText ui, int slot) {
        return slot >= 4 ? ui.get("slot.bs2mc.accessory", slot - 3)
                : ui.get(SLOTS[slot]);
    }

    private static boolean menusAllowed(ServerPlayer p) {
        return p.isAlive() && !p.isSpectator() && !PartyDeath.ghost(p) && !PartyDeath.downed(p)
                && StoryState.get(p.level().getServer()).flag("noMenu") == null;
    }

    static boolean heroAllowed(ServerPlayer p) {
        return menusAllowed(p) && !StoryRunner.busy();
    }

    static boolean combatItemsAllowed(ServerPlayer p) {
        return menusAllowed(p) && StoryRunner.combatItemsAllowed(p);
    }

    /** A selection made before the party started an event must not outlive that event. */
    public static void closeHeroes(net.minecraft.server.MinecraftServer server) {
        if (HERO.isEmpty()) return;
        for (ServerPlayer p : server.getPlayerList().getPlayers()) closeHero(p);
        HERO.clear();
    }

    private static void closeHero(ServerPlayer p) {
        View<Act> view = HERO.remove(p.getUUID());
        if (view != null && p.connection != null && p.connection.hasChannel(MenuPayload.TYPE))
            PacketDistributor.sendToPlayer(p, new MenuPayload(view.token(), "", "", List.of()));
    }

    public static void leave(ServerPlayer p) {
        HERO.remove(p.getUUID());
        SHOPS.remove(p.getUUID());
        Synthesis.pick(p, -1);
        Skills.leave(p);
    }

    static void openHero(ServerPlayer p) {
        if (combatItemsAllowed(p)) openCombatItems(p);
        else openHero(p, -1);
    }

    private static void openCombatItems(ServerPlayer p) {
        var ui = MenuText.forPlayer(p);
        StoryState bag = StoryState.get(p.level().getServer());
        List<MenuPayload.Entry> entries = new ArrayList<>();
        List<Act> actions = new ArrayList<>();
        flask(p, entries, actions);
        for (int id : bag.owned('i')) {
            if (id == 1) continue;
            RObject item = Hero.dbItem('i', id);
            if (!canUseInBattle(item)) continue;
            boolean usable = combatItemWouldHelp(p, item);
            entries.add(new MenuPayload.Entry(item.s("name"), description(item), "×" + bag.count('i', id),
                    usable, false, item.i("icon_index"), Shortcuts.code('i', id)));
            actions.add(usable ? new Act("use", id) : null);
        }
        if (entries.isEmpty()) {
            entries.add(header(ui, "screen.bs2mc.no_combat_items"));
            actions.add(null);
        }
        var view = View.create("combat_items", actions);
        HERO.put(p.getUUID(), view);
        String title = ui.get("screen.bs2mc.combat_items");
        PacketDistributor.sendToPlayer(p, new MenuPayload(view.token(), title, "", entries));
    }

    private static void combatItemPick(ServerPlayer p, String token, int index) {
        var view = HERO.get(p.getUUID());
        if (view == null || !view.token().equals(token)) return;
        if (index == -1 || !combatItemsAllowed(p)) {
            closeHero(p);
            return;
        }
        Act action = view.pick(token, index);
        if (action == null) return;
        if (useItem(p, action.id)) closeHero(p);
        else if (combatItemsAllowed(p)) openCombatItems(p);
        else closeHero(p);
    }

    static boolean fitsSlot(int slot, char kind, int equipmentType) {
        return slot >= 0 && slot < Hero.SLOTS && (slot == 0 ? kind == 'w'
                : kind == 'a' && equipmentType == Hero.SLOT_ETYPE[slot]);
    }

    private static void openHero(ServerPlayer p, int filter) {
        var ui = MenuText.forPlayer(p);
        if (!heroAllowed(p)) return;
        StoryState s = StoryState.get(p.level().getServer());
        Hero.Data d = Hero.of(p);
        int[] ps = Hero.params(p);
        List<MenuPayload.Entry> e = new ArrayList<>();
        List<Act> acts = new ArrayList<>();
        e.add(header(ui, "screen.bs2mc.equipment")); acts.add(null);
        for (int k = 0; k < Hero.SLOTS; k++) {
            RObject o = Hero.dbItem(k == 0 ? 'w' : 'a', d.equip(k));
            e.add(new MenuPayload.Entry(slotName(ui, k) + ": " + (o == null ? "—" : o.s("name")),
                    o == null ? "" : description(o), k == filter ? "▶" : "", true, false, o == null ? 0 : o.i("icon_index")));
            acts.add(new Act("slot", k == filter ? -1 : k, k, d.equip(k)));
        }
        if (filter >= 0) {
            char kind = filter == 0 ? 'w' : 'a';
            e.add(new MenuPayload.Entry(slotName(ui, filter), "", "", false, true));
            acts.add(null);
            for (int id : s.owned(kind)) {
                RObject o = Hero.dbItem(kind, id);
                if (o == null || !fitsSlot(filter, kind, o.i("etype_id"))) continue;
                Act on = new Act(d, filter, id);
                boolean enabled = on.canEquip(s, d);
                e.add(new MenuPayload.Entry(o.s("name"), on.preview(d, ps, o, ui), "×" + s.count(kind, id),
                        enabled, false, o.i("icon_index"), Shortcuts.code(kind, id)));
                acts.add(enabled ? on : null);
            }
            RObject old = Hero.dbItem(kind, d.equip(filter));
            if (old != null) {
                Act off = new Act(d, filter, 0);
                boolean enabled = off.canEquip(s, d);
                e.add(new MenuPayload.Entry(ui.get("screen.bs2mc.unequip"),
                        off.preview(d, ps, old, ui), "", enabled, false));
                acts.add(enabled ? off : null);
            }
            e.add(new MenuPayload.Entry(ui.get("screen.bs2mc.bag"), "", "", true, false));
            acts.add(new Act("slot", -1));
        } else {
            bag(p, s, d, e, acts);
        }
        var view = View.create("hero", acts);
        HERO.put(p.getUUID(), view);
        String footer = ui.get("screen.bs2mc.hero_line", d.level(), Hero.hp(p), ps[0], ps[2], ps[3], ps[6], d.gold())
                + "   SEN " + s.var(38);
        String title = ui.get("screen.bs2mc.hero") + "   ·   "
                + ui.get("screen.bs2mc.covenant") + "  "
                + (d.partner() > 0 ? Hero.spiritName(d.partner()) : "—");
        PacketDistributor.sendToPlayer(p, new MenuPayload(view.token(), title, footer, e));
    }

    private static void flask(ServerPlayer p, List<MenuPayload.Entry> entries, List<Act> acts) {
        RObject flask = Hero.dbItem('i', 1);
        if (flask == null) return;
        entries.add(new MenuPayload.Entry(flask.s("name"), description(flask), "×" + Hero.flasks(p),
                Hero.flasks(p) > 0, false, flask.i("icon_index"), Shortcuts.FLASK));
        acts.add(new Act("use", 1));
    }

    private static void bag(ServerPlayer p, StoryState s, Hero.Data d, List<MenuPayload.Entry> e, List<Act> acts) {
        var ui = MenuText.forPlayer(p);
        e.add(header(ui, "screen.bs2mc.items")); acts.add(null);
        flask(p, e, acts);
        for (int id : s.owned('i')) {
            if (id == 1) continue;
            RObject o = Hero.dbItem('i', id);
            if (o == null) continue;
            boolean usable = canUseFromMenu(o);
            e.add(new MenuPayload.Entry(o.s("name"), description(o), "×" + s.count('i', id), usable, false, o.i("icon_index"), Shortcuts.code('i', id)));
            acts.add(new Act("use", id));
        }
        e.add(new MenuPayload.Entry(ui.get("screen.bs2mc.magic"), "", "magic", false, true));
        acts.add(null);
        for (int id : Skills.known(p)) {
            RObject magic = Skills.raw(id);
            if (Skills.grant(d, id) != null || magic.i("occasion") == 3) continue;
            e.add(new MenuPayload.Entry(magic.s("name"), description(magic), Skills.mpCost(p, magic) + " MP",
                    true, false, magic.i("icon_index"), Shortcuts.code('m', id)));
            acts.add(new Act("magic", id));
        }
        e.add(header(ui, "screen.bs2mc.gear_bag")); acts.add(null);
        for (char kind : new char[]{'w', 'a'}) for (int id : s.owned(kind)) {
            RObject gear = Hero.dbItem(kind, id);
            if (gear == null) continue;
            Act equip = Act.putOn(d, kind, id, gear);
            e.add(new MenuPayload.Entry(gear.s("name"), equip.preview(d, Hero.params(p), gear, ui),
                    "×" + s.count(kind, id), true, false, gear.i("icon_index"), Shortcuts.code(kind, id)));
            acts.add(new Act("slot", equip.slot));
        }
        List<Integer> spirits = s.owned('s');
        if (!spirits.isEmpty()) {
            e.add(header(ui, "screen.bs2mc.covenant")); acts.add(null);
            for (int n : spirits) {
                RObject spirit = Hero.spirit(n);
                if (spirit == null || spirit.s("name").isEmpty()) continue;
                boolean mine = d.partner() == n;
                String level = spirit.s("description").lines().findFirst().orElse("").strip();
                // In the covenant tab a negative icon selects a portrait instead of IconSet.
                e.add(new MenuPayload.Entry((mine ? "▶ " : "") + spirit.s("name"), oathPreview(d, n, ui),
                        level, true, false, -n));
                acts.add(new Act("pledge", n));
            }
        }
    }

    /** Compare only the rates consumed by the runtime. Never pledge temporarily to get a preview. */
    static String oathPreview(Hero.Data d, int spirit, MenuText ui) {
        int current = d.partner(), next = current == spirit ? 0 : spirit;
        var lines = new StringJoiner("\n");
        lines.add(changes(Hero.params(d, d.equips()), Hero.params(d, d.equips(), next), ui));
        oathRate(lines, ui, "oath_heal", current, next, 23, 3);
        oathRate(lines, ui, "oath_recovery", current, next, 23, 2);
        // All four ranks of the elemental covenant apply the same rate to 3, 4, 5, 9 and 10.
        oathRate(lines, ui, "oath_elements", current, next, 11, 3);
        int oldDrop = oathDropRate(current), newDrop = oathDropRate(next);
        if (oldDrop != newDrop) lines.add(ui.get("screen.bs2mc.oath_bonus", oldDrop, newDrop));
        return lines.add(ui.get(next == 0 ? "screen.bs2mc.covenant_off" : "screen.bs2mc.covenant_on")).toString();
    }

    private static int oathDropRate(int spirit) {
        var actor = Hero.spirit(spirit);
        if (actor != null) for (Object feature : actor.list("features"))
            if (feature instanceof RObject f && f.i("code") == 64 && f.i("data_id") == 5) return 2;
        return 1;
    }

    private static void oathRate(StringJoiner lines, MenuText ui, String key, int current, int next, int code, int data) {
        long before = Math.round(Hero.partnerRate(current, code, data)*100);
        long after = Math.round(Hero.partnerRate(next, code, data)*100);
        if (before != after) lines.add(ui.get("screen.bs2mc." + key, before, after));
    }

    private static MenuPayload.Entry header(MenuText ui, String key) {
        return new MenuPayload.Entry(ui.get(key), "", "", false, true);
    }

    /** Both one-based rows must still show the same equipped rings. No detour through the shared bag. */
    static boolean moveRing(View<Act> view, String token, int from, int to, Hero.Data hero) {
        if (from < 5 || from > Hero.SLOTS || to < 5 || to > Hero.SLOTS || from == to) return false;
        Act source = view.pick(token, from), target = view.pick(token, to);
        if (source == null || target == null || !source.what.equals("slot") || !target.what.equals("slot")
                || source.slot != from - 1 || target.slot != to - 1 || source.worn <= 0 || source.worn == target.worn
                || hero.equip(source.slot) != source.worn || hero.equip(target.slot) != target.worn) return false;
        hero.equips()[source.slot] = target.worn;
        hero.equips()[target.slot] = source.worn;
        return true;
    }

    private static void moveRing(ServerPlayer p, String token, int from, int to) {
        var view = HERO.get(p.getUUID());
        if (view == null || !view.token().equals(token) || !heroAllowed(p)) return;
        if (moveRing(view, token, from, to, Hero.of(p))) {
            Hero.get(p.level().getServer()).setDirty();
            Hero.sync(p);
            p.level().playSound(null, p.blockPosition(), SoundEvents.ARMOR_EQUIP_IRON.value(), SoundSource.PLAYERS, 0.8F, 1.0F);
        }
        openHero(p);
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
            case "slot" -> { openHero(p, a.id); return; }
            case "equip" -> {
                if (!a.exchange(s, d, id -> Hero.equip(p, a.slot, id))) {
                    // Someone took the last copy, filled the old stack or changed this slot.
                    openHero(p, a.slot);
                    return;
                }
                if (a.id != 0)
                    p.level().playSound(null, p.blockPosition(), SoundEvents.ARMOR_EQUIP_IRON.value(), SoundSource.PLAYERS, 0.8F, 1.0F);
            }
            case "magic" -> {
                if (!Skills.use(p, a.id) || StoryRunner.busy()) return;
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

    /** The combat bag exposes consumable recovery for the player holding it. */
    static boolean canUseInBattle(RObject item) {
        if (item == null || !item.b("consumable") || item.list("effects").isEmpty()) return false;
        int occasion = item.i("occasion"), scope = item.i("scope");
        if ((occasion != 0 && occasion != 1) || (scope != 7 && scope != 11)) return false;
        if (item.get("damage") instanceof RObject damage && damage.i("type") != 0) return false;
        for (Object effect : item.list("effects")) {
            if (!(effect instanceof RObject e) || (e.i("code") != 11 && e.i("code") != 12 && e.i("code") != 22)) return false;
        }
        return true;
    }

    static boolean combatItemWouldHelp(ServerPlayer p, RObject item) {
        for (Object effect : item.list("effects")) {
            if (!(effect instanceof RObject e)) continue;
            switch (e.i("code")) {
                case 11 -> {
                    if (p.getHealth() < p.getMaxHealth() && e.d("value1") * Hero.params(p)[0] + e.d("value2") > 0) return true;
                }
                case 12 -> {
                    int cap = Hero.params(p)[1];
                    if (Hero.mp(p) < cap && Math.round(e.d("value1") * cap + e.d("value2")) > 0) return true;
                }
                case 22 -> {
                    if (dev.bs2mc.combat.PlayerStates.has(p, e.i("data_id"))) return true;
                }
                default -> { }
            }
        }
        return false;
    }

    private static boolean useInBattle(ServerPlayer p, int id) {
        if (!combatItemsAllowed(p)) return false;
        StoryState bag = StoryState.get(p.level().getServer());
        RObject item = Hero.dbItem('i', id);
        if (bag.count('i', id) <= 0 || !canUseInBattle(item) || !combatItemWouldHelp(p, item) || !applyEffects(p, item, true))
            return false;
        bag.add('i', id, -1);
        Hero.itemUsed(p, 'i', id, 1);
        return true;
    }

    /** The hero of {@code p} uses item {@code id} from the party's bag, as from the menu. */
    public static boolean useItem(ServerPlayer p, int id) {
        if (id == 1) {
            if ((!heroAllowed(p) && !combatItemsAllowed(p)) || p.getHealth() >= p.getMaxHealth()) return false;
            int before = Hero.flasks(p);
            Hero.use(p, 1);
            return Hero.flasks(p) < before;
        }
        if (!heroAllowed(p)) return useInBattle(p, id);
        StoryState s = StoryState.get(p.level().getServer());
        RObject o = Hero.dbItem('i', id);
        if (!canUseFromMenu(o) || s.count('i', id) <= 0 || !reserveEvents(p, o) || !applyEffects(p, o)) return false;
        if (o.b("consumable")) {
            s.add('i', id, -1);
            // CE3 refunds the bone on either refusal. Wait for its transfer.
            if (id != 18) Hero.itemUsed(p, 'i', id, 1);
        } else if (o.list("effects").stream().noneMatch(v -> v instanceof RObject e && e.i("code") == 44)) {
            Hero.itemUsed(p, 'i', id, 1);
        }
        return true;
    }

    /** No healing, MP cost or item consumption if an accompanying common event cannot be started. */
    static boolean reserveEvents(ServerPlayer p, RObject item) {
        List<Integer> events = new ArrayList<>();
        for (Object eo : item.list("effects"))
            if (eo instanceof RObject ef && ef.i("code") == 44) events.add(ef.i("data_id"));
        return events.isEmpty() || StoryRunner.queueItem(p, events, item.i("id"));
    }

    /**
     * An item's (or a skill's) effects on the hero (RPG::UsableItem::Effect): 11 HP (rate, + points), 12 MP, 21 adds a
     * state (chance), 22 removes a state, 44 runs a
     * common event of the game (the coloured souls: how many to use, then the parameter up; the dead men's souls).
     */
    static boolean applyEffects(ServerPlayer p, RObject item) {
        return applyEffects(p, item, false);
    }

    static boolean applyEffects(ServerPlayer p, RObject item, boolean actualRecovery) {
        if (item == null) return false;
        boolean did = false;
        boolean skill = "RPG::Skill".equals(item.className);
        int mhp = Hero.params(p)[0];
        for (Object eo : item.list("effects")) {
            if (!(eo instanceof RObject ef)) continue;
            switch (ef.i("code")) {
                case 11 -> {
                    double hp = ef.d("value1") * mhp + ef.d("value2");
                    if (hp > 0) {
                        float before = p.getHealth();
                        p.heal((float) (hp * (skill ? Skills.recoveryRate(p) : Hero.pharmacology(p)) / mhp * p.getMaxHealth()));
                        did |= !actualRecovery || p.getHealth() > before;
                    }
                }
                case 12 -> {
                    double base = ef.d("value1") * Hero.params(p)[1] + ef.d("value2");
                    int mp = skill ? (int) Math.floor(base * Skills.recoveryRate(p)) : (int) Math.round(base);
                    if (mp > 0) {
                        int before = Hero.mp(p);
                        Hero.addMp(p, mp);
                        did |= !actualRecovery || Hero.mp(p) > before;
                    }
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
        if (did && !skill) p.level().playSound(null, p.blockPosition(), SoundEvents.GENERIC_DRINK.value(), SoundSource.PLAYERS, 0.8F, 1.1F);
        return did;
    }

    static String description(RObject o) {
        return o.s("description").replace("\r", "").replace('\n', ' ');
    }

    private static final String[] PARAMS = {"HP", "MP", "ATK", "DEF", "MAT", "MDF", "AGI", "LUK"};

    static String changes(int[] before, int[] after, MenuText ui) {
        StringJoiner line = new StringJoiner("  ");
        for (int i = 0; i < PARAMS.length; i++)
            if (before[i] != after[i]) line.add(PARAMS[i] + " " + before[i] + " → " + after[i]);
        return line.length() == 0 ? ui.get("screen.bs2mc.stats_unchanged") : line.toString();
    }

    // ---- picks from the client -------------------------------------------------------------------------------------

    public static void saveOrder(ServerPlayer p, String token, List<Integer> rows) {
        var session = SHOPS.get(p.getUUID());
        if (session == null || !session.active.getAsBoolean()) Skills.saveOrder(p, token, rows);
    }

    public static void pick(ServerPlayer p, String kind, int index) {
        Session session = SHOPS.get(p.getUUID());
        if (session != null) {
            // Other menus must not cover an active shop and strand the interpreter.
            if (session.active.getAsBoolean()) {
                shopPick(p, session, kind, index);
                return;
            }
            SHOPS.remove(p.getUUID());
            PacketDistributor.sendToPlayer(p, Shop.closed());
        }
        switch (kind) {
            case "synth" -> Synthesis.pick(p, index);
            case "skills" -> { if (index == -2) Skills.open(p); }
            case "hero" -> {
                if (index == -2) openHero(p);
            }
            default -> {
                if (kind.startsWith("hero#")) heroPick(p, kind, index);
                else if (kind.startsWith("ring") && kind.startsWith(":hero#", 5))
                    moveRing(p, kind.substring(6), kind.charAt(4) - '0', index);
                else if (kind.startsWith("combat_items#")) combatItemPick(p, kind, index);
                else if (kind.startsWith("skills#")) Skills.pick(p, kind, index);
                else if (kind.startsWith("artcast#") || kind.startsWith("artpick#")) Skills.ringAction(p, kind, index);
                else if (kind.startsWith("up:skills#")) Skills.moveArt(p, kind.substring(3), index, -1);
                else if (kind.startsWith("down:skills#")) Skills.moveArt(p, kind.substring(5), index, 1);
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
