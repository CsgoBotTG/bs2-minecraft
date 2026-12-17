package dev.bs2mc.rpg;

import dev.bs2mc.combat.Formula;
import dev.bs2mc.combat.PlayerStates;
import dev.bs2mc.data.Bs2Game;
import dev.bs2mc.data.GameFiles;
import dev.bs2mc.data.RObject;
import dev.bs2mc.data.SkillData;
import dev.bs2mc.data.StateData;
import dev.bs2mc.entity.Bs2Enemy;
import dev.bs2mc.item.KnightSwordItem;
import dev.bs2mc.net.MenuPayload;
import dev.bs2mc.story.PartyDeath;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The hero's skills (the game's スキル, used in real time as the VR mod does - combat/items.js useQuickEntry):
 * <ul>
 * <li>which: the class's learnings up to the hero's level, the "add skill" feature (43) of the actor, class, equipment
 * and covenant partner, and what the story taught (318) less what it took away; only those with a skill type (the
 * plain attack and guard have none). Evade (12) is the evade key here, so it is left out.</li>
 * <li>a blow on one enemy (a weapon art: physical, or by ATK / DEF; Break, which adds state 7/8): armed on the weapon,
 * it comes out with the next blow that lands within {@link #ARMED_SECONDS} - its formula then, its states on the enemy,
 * MP paid then;</li>
 * <li>a spell on enemies (anything else aimed at them): at the enemy under the crosshair (or the nearest in front)
 * within {@link #RANGE} blocks, on all enemies near it for the "all" scopes;</li>
 * <li>on the hero (allies / user, or none): its recovery formula and effects at once (HP, MP, states, common event).</li>
 * </ul>
 * Cost: MP (the hero's, {@link Hero#mp}); cool-down: the note's {@code <クールタイム:n>} turns × 1.5 s (COOL_TURN).
 * Menu: key V (MenuPayload "skills").
 */
public final class Skills {
    private Skills() {}

    public static final double RANGE = 24, ARMED_SECONDS = 3, COOL_TURN = 1.5, ALL_RADIUS = 6;
    /** The game's evade (12): the evade key in real time, not a skill to pick. */
    private static final int EVADE = 12;
    private static final Pattern COOL = Pattern.compile("<クールタイム:(\\d+)>");

    private static List<?> raw;
    private static final Map<UUID, Open> OPEN = new HashMap<>();
    private static final Map<UUID, Map<Integer, Long>> COOLING = new HashMap<>();
    record Armed(int skill, long until, int main, int off) {
        static Armed on(Hero.Data d, int id, long now) {
            return new Armed(id, now + Math.round(ARMED_SECONDS * 20), d.weapon(), d.equip(1));
        }

        boolean valid(Hero.Data d, List<Integer> available, long now) {
            return now < until && main == d.weapon() && off == d.equip(1) && available.contains(skill);
        }
    }
    private static final Map<UUID, Armed> ARMED = new HashMap<>();

    /** The game's skill {@code id} as it is in the database (mp_cost, stype_id, occasion...), or null. */
    public static synchronized RObject raw(int id) {
        if (raw == null) {
            GameFiles f = Bs2Game.files();
            try {
                raw = f != null && f.loadData("Skills") instanceof List<?> l ? l : List.of();
            } catch (Exception e) {
                raw = List.of();
            }
        }
        return id > 0 && id < raw.size() && raw.get(id) instanceof RObject o ? o : null;
    }

    /** For a fresh database. */
    public static synchronized void reload() {
        raw = null;
    }

    /** The ids of the skills {@code p}'s hero has now, in id order. */
    public static List<Integer> known(ServerPlayer p) {
        Hero.Data d = Hero.of(p);
        return known(d, sources(d));
    }

    private static List<Integer> known(Hero.Data d, List<RObject> sources) {
        TreeSet<Integer> out = new TreeSet<>();
        RObject cls = Hero.dbClass(d.actor());
        if (cls != null) for (Object o : cls.list("learnings"))
            if (o instanceof RObject l && l.i("level") <= d.level()) out.add(l.i("skill_id"));
        for (RObject s : sources) if (s != null) for (Object o : s.list("features"))
            if (o instanceof RObject f && f.i("code") == 43) out.add(f.i("data_id"));
        out.addAll(d.learned());
        out.removeAll(d.forgotten());
        out.remove(EVADE);
        out.removeIf(id -> { RObject s = raw(id); return s == null || s.i("stype_id") <= 0 || s.s("name").isBlank(); });
        return List.copyOf(out);
    }

    /** A sealed skill is still learned, but must not be cast via either the menu or the quick key.
     * E.g. the hunter's silver pistol grants 20 and seals 13 and 16. VX Ace features 42 (type) and 44 (skill). */
    static List<Integer> available(Hero.Data d, Collection<StateData> states) {
        var sources = sources(d);
        var sealed = new TreeSet<Integer>();
        var types = new TreeSet<Integer>();
        for (RObject source : sources) if (source != null) for (Object o : source.list("features")) {
            if (!(o instanceof RObject f)) continue;
            if (f.i("code") == 44) sealed.add(f.i("data_id"));
            if (f.i("code") == 42) types.add(f.i("data_id"));
        }
        for (var state : states) for (var f : state.features()) {
            if (f.code() == 44) sealed.add(f.dataId());
            if (f.code() == 42) types.add(f.dataId());
        }
        return known(d, sources).stream().filter(id -> !sealed.contains(id) && !types.contains(raw(id).i("stype_id"))
                && raw(id).i("occasion") != 3).toList();
    }

    private static List<Integer> available(ServerPlayer p) {
        return available(Hero.of(p), PlayerStates.states(p));
    }

    /** What gives the hero features: actor, class, the equipment, the covenant's spirit (VX Ace feature_objects). */
    static List<RObject> sources(ServerPlayer p) {
        return sources(Hero.of(p));
    }

    private static List<RObject> sources(Hero.Data d) {
        List<RObject> sources = new ArrayList<>();
        sources.add(Hero.dbActor(d.actor()));
        sources.add(Hero.dbClass(d.actor()));
        for (int k = 0; k < Hero.SLOTS; k++) sources.add(Hero.dbItem(k == 0 ? 'w' : 'a', d.equips()[k]));
        if (d.partner() > 0) sources.add(Hero.dbActor(Hero.spiritActor(d.partner())));
        return sources;
    }

    /** Party ability 5 (feature 64): multiple sources still only double the chance once. */
    public static boolean doubleDrops(ServerPlayer p) {
        for (RObject src : sources(p)) if (src != null) for (Object o : src.list("features"))
            if (o instanceof RObject f && f.i("code") == 64 && f.i("data_id") == 5) return true;
        for (var st : dev.bs2mc.combat.PlayerStates.states(p))
            for (var f : st.features()) if (f.code() == 64 && f.dataId() == 5) return true;
        return false;
    }

    /** The elements of the hero's plain attack (features code 31: the weapon's fire, light...). */
    public static java.util.Set<Integer> attackElements(ServerPlayer p) {
        java.util.Set<Integer> out = new java.util.TreeSet<>();
        for (RObject s : sources(p)) if (s != null) for (Object o : s.list("features"))
            if (o instanceof RObject f && f.i("code") == 31) out.add(f.i("data_id"));
        return out;
    }

    /** The elements a skill hits with (-1 in the database: the plain attack's; 0: none). */
    public static java.util.Collection<Integer> elementsOf(ServerPlayer p, int skillId) {
        RObject s = raw(skillId), dmg = s == null ? null : s.o("damage");
        int el = dmg == null ? 0 : dmg.i("element_id");
        return el < 0 ? attackElements(p) : el == 0 ? java.util.List.of() : java.util.List.of(el);
    }

    /**
     * How much an enemy's skill hurts the hero by its element (VX Ace element_rate: features code 11 of the hero's
     * actor, class, equipment, covenant and states - poison makes "poison-special" blows hurt more). The enemy's plain
     * attack (-1) counts as physical (element 1).
     */
    public static double heroElementRate(net.minecraft.world.entity.player.Player pl, int skillId) {
        RObject s = raw(skillId), dmg = s == null ? null : s.o("damage");
        int el = dmg == null ? 0 : dmg.i("element_id");
        if (el < 0) el = 1;
        if (el == 0 || !(pl instanceof ServerPlayer p) || p.level().getServer() == null) return 1.0;
        double r = 1.0;
        for (RObject src : sources(p)) if (src != null) for (Object o : src.list("features"))
            if (o instanceof RObject f && f.i("code") == 11 && f.i("data_id") == el) r *= f.d("value");
        for (var st : dev.bs2mc.combat.PlayerStates.states(p))
            for (var f : st.features()) if (f.code() == 11 && f.dataId() == el) r *= f.value();
        return r;
    }

    /** Seconds before skill {@code id} can be used again by {@code p} (0: ready). */
    public static double cooling(ServerPlayer p, int id) {
        Long until = COOLING.getOrDefault(p.getUUID(), Map.of()).get(id);
        return until == null ? 0 : Math.max(0, (until - p.level().getGameTime()) / 20.0);
    }

    static double coolSeconds(RObject s) {
        Matcher m = COOL.matcher(s.s("note"));
        return m.find() ? Integer.parseInt(m.group(1)) * COOL_TURN : 0;
    }

    /** Is it a blow on one enemy that rides on the weapon (VR isWeaponArt), or Break (adds state 7 or 8)? */
    static boolean weaponArt(RObject s, Hero.Data d) {
        int scope = s.i("scope");
        if (scope != 1 && scope != 3) return false;
        for (Object o : s.list("effects"))
            if (o instanceof RObject e && e.i("code") == 21 && (e.i("data_id") == 7 || e.i("data_id") == 8)) return true;
        RObject dmg = s.o("damage");
        int type = dmg == null ? 0 : dmg.i("type");
        if (type != 1 && type != 5) return false;
        if (s.i("hit_type") == 1) return true;
        // A sure hit may have a fixed value instead of an ATK formula (e.g. skills 343–345).
        return s.i("hit_type") == 0 && (dmg.s("formula").matches(".*\\b(a\\.atk|b\\.def)\\b.*")
                || grant(d, s.i("id")) != null);
    }

    /** VX Ace feature 43 on the currently equipped weapon or off hand. */
    static RObject grant(Hero.Data d, int id) {
        for (int k = 0; k < 2; k++) {
            RObject item = Hero.dbItem(k == 0 ? 'w' : 'a', d.equip(k));
            if (item != null) for (Object o : item.list("features"))
                if (o instanceof RObject f && f.i("code") == 43 && f.i("data_id") == id) return item;
        }
        return null;
    }

    static boolean onEnemies(RObject s) {
        int scope = s.i("scope");
        return scope >= 1 && scope <= 6;
    }

    // ---- the menu ---------------------------------------------------------------------------------------------------

    private static final int EDIT = -1, SAVE = -2, AUTO = -3;
    private record Open(Menus.View<Integer> view, List<Integer> available, List<Integer> draft) {}

    private static boolean canAct(ServerPlayer p) {
        return p.isAlive() && !p.isSpectator() && !PartyDeath.ghost(p) && !PartyDeath.downed(p);
    }

    public static void open(ServerPlayer p) {
        if (canAct(p)) send(p, available(p), null);
    }

    /** Null draft means normal casting. An editor only becomes persistent on Save or Default. */
    private static void send(ServerPlayer p, List<Integer> available, List<Integer> draft) {
        var ui = MenuText.forPlayer(p);
        boolean edit = draft != null;
        var data = p.getPersistentData();
        List<Integer> arts = arts(Hero.of(p), available);
        List<Integer> order = edit ? draft : SkillOrder.choices(data, arts);
        List<MenuPayload.Entry> rows = new ArrayList<>();
        List<Integer> actions = new ArrayList<>();
        if (edit) {
            rows.add(new MenuPayload.Entry(ui.get("screen.bs2mc.skills_save"), ui.get("screen.bs2mc.skills_edit_help"), Integer.toString(order.size()), !order.isEmpty(), false));
            actions.add(order.isEmpty() ? null : SAVE);
            rows.add(new MenuPayload.Entry(ui.get("screen.bs2mc.skills_auto"), ui.get("screen.bs2mc.skills_auto_help"), "", true, false));
            actions.add(AUTO);
        } else {
            rows.add(new MenuPayload.Entry(ui.get("screen.bs2mc.skills_edit"), ui.get("screen.bs2mc.skills_edit_help"),
                    SkillOrder.custom(data) ? Integer.toString(order.size()) : ui.get("screen.bs2mc.skills_all"), true, false));
            actions.add(EDIT);
        }
        int mp = Hero.mp(p);
        Armed armed = currentArm(p, available);
        for (int id : (edit ? arts : available)) {
            RObject s = raw(id);
            double cd = cooling(p, id);
            int cost = s.i("mp_cost");
            int slot = edit || SkillOrder.custom(data) ? order.indexOf(id) + 1 : 0;
            String name = (slot > 0 ? slot + ". " : "") + s.s("name");
            String right = (cost > 0 ? cost + " MP" : "") + (cd > 0 ? String.format("  %.1fs", cd) : "")
                    + (armed != null && armed.skill == id ? "  ⚔" : "");
            RObject source = grant(Hero.of(p), id);
            String about = (source == null ? "" : source.s("name") + " • ")
                    + (weaponArt(s, Hero.of(p)) ? ui.get("screen.bs2mc.skills_blade") + " • " : "")
                    + s.s("description").replace("\r", "").replace('\n', ' ');
            boolean ok = edit || (mp >= cost && cd <= 0);
            rows.add(new MenuPayload.Entry(name, about, right.trim(), ok, false, s.i("icon_index"),
                    !edit && source == null ? Shortcuts.code('m', id) : 0));
            actions.add(ok ? id : null);
        }
        if (edit ? arts.isEmpty() : available.isEmpty()) {
            rows.add(new MenuPayload.Entry(ui.get("screen.bs2mc.skills_none"), "", "", false, false));
            actions.add(null);
        }
        var view = Menus.View.create("skills", actions);
        OPEN.put(p.getUUID(), new Open(view, available, draft));
        String title = edit ? ui.get("screen.bs2mc.skills_edit") : ui.get("screen.bs2mc.skills");
        String footer = edit ? "↕ " + ui.get("screen.bs2mc.skills_edit_hint") : "MP " + mp + " / " + Hero.params(p)[1];
        PacketDistributor.sendToPlayer(p, new MenuPayload(view.token(), title, footer, rows));
    }

    static void leave(ServerPlayer p) {
        OPEN.remove(p.getUUID());
        ARMED.remove(p.getUUID());
        SHOWN.remove(p.getUUID());
        RINGS.remove(p.getUUID());
    }

    /** A replayed index must not apply a different skill, commit a draft or close a newer menu. */
    static void pick(ServerPlayer p, String kind, int index) {
        var menu = OPEN.get(p.getUUID());
        if (menu == null || !menu.view.token().equals(kind)) return;
        if (index < 0 || !canAct(p)) { OPEN.remove(p.getUUID()); return; }
        Integer action = menu.view.pick(kind, index);
        if (action == null) return;
        var data = p.getPersistentData();
        var available = available(p);
        if (!menu.available.equals(available)) { send(p, available, null); return; }
        if (action == EDIT) {
            send(p, available, SkillOrder.choices(data, arts(Hero.of(p), available)));
            return;
        }
        if (menu.draft != null) {
            if (action == AUTO) SkillOrder.automatic(data);
            else if (action == SAVE) {
                if (!SkillOrder.save(data, menu.draft, arts(Hero.of(p), available))) return;
            } else {
                send(p, available, SkillOrder.toggle(menu.draft, action));
                return;
            }
            sendQuick(p);
            send(p, available, null);
            return;
        }
        if (SkillOrder.choices(data, arts(Hero.of(p), available)).contains(action)) SkillOrder.select(data, action);
        if (use(p, action)) {
            OPEN.remove(p.getUUID());
            PacketDistributor.sendToPlayer(p, new MenuPayload("skills", "", "", List.of()));
        } else {
            open(p);
        }
        sendQuick(p);
    }

    static void moveArt(ServerPlayer p, String token, int index, int direction) {
        Open menu = OPEN.get(p.getUUID());
        if (menu == null || menu.draft == null || !canAct(p)) return;
        Integer id = menu.view.pick(token, index);
        if (id == null || !menu.draft.contains(id)) return;
        var available = available(p);
        if (!menu.available.equals(available)) { open(p); return; }
        send(p, available, SkillOrder.move(menu.draft, id, direction));
    }

    // Only the two equipped hands feed the ring. Include buffs and counters granted by those items.
    static List<Integer> arts(Hero.Data d, List<Integer> available) {
        return available.stream().filter(id -> grant(d, id) != null).toList();
    }

    private record Ring(int main, int off, List<Integer> choices, int revision) {}
    private static final Map<UUID, Ring> RINGS = new HashMap<>();
    private static final Map<UUID, dev.bs2mc.net.ScreenPayload> SHOWN = new HashMap<>();
    private static int revision;

    private static Ring ring(ServerPlayer p, List<Integer> available) {
        var d = Hero.of(p);
        var choices = SkillOrder.choices(p.getPersistentData(), arts(d, available));
        var last = RINGS.get(p.getUUID());
        if (last == null || last.main != d.weapon() || last.off != d.equip(1) || !last.choices.equals(choices)) {
            last = new Ring(d.weapon(), d.equip(1), choices, ++revision);
            RINGS.put(p.getUUID(), last);
        }
        return last;
    }

    static void ringAction(ServerPlayer p, String kind, int id) {
        if (!canAct(p) || p.level().dimension() != dev.bs2mc.map.MapWorld.WONDERLAND) return;
        var ring = ring(p, available(p));
        boolean casting = kind.equals("artcast#" + ring.revision);
        if (!ring.choices.contains(id) || !(casting || kind.equals("artpick#" + ring.revision))) {
            SHOWN.remove(p.getUUID());
        } else if (casting) {
            if (SkillOrder.at(p.getPersistentData(), ring.choices, 0) == id) use(p, id);
        } else {
            SkillOrder.select(p.getPersistentData(), id);
            p.level().playSound(null, p.blockPosition(), SoundEvents.UI_BUTTON_CLICK.value(), SoundSource.PLAYERS, 0.3F, 1.6F);
        }
        sendQuick(p);
    }

    private static Armed currentArm(ServerPlayer p, List<Integer> available) {
        Armed armed = ARMED.get(p.getUUID());
        if (armed != null && (!canAct(p) || !armed.valid(Hero.of(p), available, p.level().getGameTime()))) {
            ARMED.remove(p.getUUID());
            return null;
        }
        return armed;
    }

    /** Header: loadout revision and selected ID. Each row: ID, icon, MP, remaining tenths, flags. */
    public static void sendQuick(ServerPlayer p) {
        if (!p.connection.hasChannel(dev.bs2mc.net.ScreenPayload.TYPE)) return;
        var available = available(p);
        var ring = ring(p, available);
        var args = new ArrayList<Integer>();
        args.add(ring.revision);
        args.add(SkillOrder.at(p.getPersistentData(), ring.choices, 0));
        var names = new java.util.StringJoiner("\n");
        var armed = currentArm(p, available);
        int mp = Hero.mp(p);
        for (int id : ring.choices) {
            var skill = raw(id);
            int cost = skill.i("mp_cost");
            int cd = (int) Math.ceil(cooling(p, id) * 10);
            int flags = canAct(p) && mp >= cost && cd == 0 ? 1 : 0;
            if (armed != null && armed.skill == id) flags |= 2;
            args.addAll(List.of(id, skill.i("icon_index"), cost, cd, flags));
            names.add(skill.s("name").replace('\n', ' '));
        }
        var packet = new dev.bs2mc.net.ScreenPayload("skillring", args, names.toString(), false);
        if (!packet.equals(SHOWN.put(p.getUUID(), packet))) PacketDistributor.sendToPlayer(p, packet);
    }

    public static void reset() {
        SHOWN.clear();
        RINGS.clear();
        OPEN.clear();
        COOLING.clear();
        ARMED.clear();
    }

    // ---- use ----------------------------------------------------------------------------------------------------------

    private static boolean fail(ServerPlayer p, RObject s, String key, Object... args) {
        com.mojang.logging.LogUtils.getLogger().info("BS2 skill {} '{}' not used: {}", s.i("id"), s.s("name"), key);
        p.sendSystemMessage(Component.literal(s.s("name") + ": ").append(Component.translatable(key, args)), true);
        p.level().playSound(null, p.blockPosition(), SoundEvents.VILLAGER_NO, SoundSource.PLAYERS, 0.5F, 1.2F);
        return false;
    }

    private static void pay(ServerPlayer p, RObject s) {
        if (s.i("mp_cost") > 0) Hero.addMp(p, -s.i("mp_cost"));
        double cd = coolSeconds(s);
        if (cd > 0) COOLING.computeIfAbsent(p.getUUID(), k -> new HashMap<>())
                .put(s.i("id"), p.level().getGameTime() + Math.round(cd * 20));
    }

    /** Use skill {@code id} now: arm it, cast it, or apply it to the hero. */
    public static boolean use(ServerPlayer p, int id) {
        RObject s = raw(id);
        if (s == null || !canAct(p)) return false;
        if (s.i("occasion") == 3) return fail(p, s, "message.bs2mc.skill_never");
        if (!available(p).contains(id)) return false;
        if (Hero.mp(p) < s.i("mp_cost")) return fail(p, s, "message.bs2mc.skill_no_mp");
        double cd = cooling(p, id);
        if (cd > 0) return fail(p, s, "message.bs2mc.skill_cooling", String.format("%.1f", cd));
        ServerLevel level = (ServerLevel) p.level();
        if (onEnemies(s) && weaponArt(s, Hero.of(p))) {
            ARMED.put(p.getUUID(), Armed.on(Hero.of(p), id, level.getGameTime()));
            level.playSound(null, p.blockPosition(), SoundEvents.BEACON_POWER_SELECT, SoundSource.PLAYERS, 0.6F, 1.6F);
            p.sendSystemMessage(Component.translatable("message.bs2mc.skill_armed", s.s("name")), true);
            return true;
        }
        if (onEnemies(s)) {
            List<Bs2Enemy> targets = targets(p, s);
            if (targets.isEmpty()) return fail(p, s, "message.bs2mc.skill_no_target");
            pay(p, s);
            SkillData sd = Bs2Game.skill(id);
            Vec3 from = p.getEyePosition();
            for (Bs2Enemy e : targets) {
                Vec3 to = e.position().add(0, e.getBbHeight() * 0.5, 0);
                Vec3 step = to.subtract(from);
                int n = (int) Math.ceil(step.length() * 2);
                for (int k = 0; k <= n; k++) {
                    Vec3 at = from.add(step.scale(k / (double) n));
                    level.sendParticles(s.i("hit_type") == 2 ? ParticleTypes.ENCHANTED_HIT : ParticleTypes.CRIT, at.x, at.y, at.z, 1, 0, 0, 0, 0);
                }
                float before = e.getHealth();
                e.skillHit(level, p, sd, s);
                com.mojang.logging.LogUtils.getLogger().info("BS2 skill {} '{}' on {}: health {} -> {}", id, s.s("name"),
                        e.getDisplayName().getString(), before, e.getHealth());
            }
            level.playSound(null, p.blockPosition(), SoundEvents.EVOKER_CAST_SPELL, SoundSource.PLAYERS, 0.8F, 1.2F);
            return true;
        }
        // on the hero
        if (!Menus.reserveEvents(p, s)) return false;
        boolean did = false;
        RObject dmg = s.o("damage");
        if (dmg != null && (dmg.i("type") == 3 || dmg.i("type") == 4)) {
            Formula f = Formula.parse(dmg.s("formula"));
            int[] me = PlayerStates.withRates(Hero.params(p), p);
            double v = f == null ? 0 : Math.max(0, f.eval(me, me)) * Hero.pharmacology(p);
            if (v > 0) {
                if (dmg.i("type") == 3) p.heal((float) (v / Math.max(1, me[0]) * p.getMaxHealth()));
                else Hero.addMp(p, (int) Math.round(v));
                did = true;
            }
        }
        did |= Menus.applyEffects(p, s);
        if (!did && !hasEffects(s)) return fail(p, s, "message.bs2mc.skill_nothing");
        pay(p, s);
        level.sendParticles(ParticleTypes.HAPPY_VILLAGER, p.getX(), p.getY() + 1, p.getZ(), 12, 0.4, 0.6, 0.4, 0);
        level.playSound(null, p.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 0.8F, 1.0F);
        return true;
    }

    private static boolean hasEffects(RObject s) {
        return !s.list("effects").isEmpty();
    }

    /** The enemies a spell goes at: the one under the crosshair (else the nearest in front), and those near it for "all". */
    static List<Bs2Enemy> targets(ServerPlayer p, RObject s) {
        ServerLevel level = (ServerLevel) p.level();
        Vec3 eye = p.getEyePosition(), look = p.getLookAngle();
        List<Bs2Enemy> near = level.getEntitiesOfClass(Bs2Enemy.class, new AABB(p.blockPosition()).inflate(RANGE), Bs2Enemy::isAlive);
        Bs2Enemy best = null;
        double bestScore = Double.MAX_VALUE;
        for (Bs2Enemy e : near) {
            Vec3 to = e.position().add(0, e.getBbHeight() * 0.5, 0).subtract(eye);
            double d = to.length();
            if (d > RANGE || d < 1e-3) continue;
            double cos = to.dot(look) / d;
            if (cos < 0.8) continue;                          // (about 37° either side of the crosshair)
            if (!p.hasLineOfSight(e)) continue;
            double score = (1 - cos) * 40 + d;               // nearer the crosshair first, then nearer
            if (score < bestScore) { bestScore = score; best = e; }
        }
        if (best == null) return List.of();
        int scope = s.i("scope");
        if (scope == 1 || scope == 3) return List.of(best);
        List<Bs2Enemy> out = new ArrayList<>();
        out.add(best);
        for (Bs2Enemy e : near) if (e != best && e.distanceTo(best) <= ALL_RADIUS) out.add(e);
        if (scope >= 3 && scope <= 6) {                       // random enemies: that many picks
            int n = scope - 2;
            java.util.Collections.shuffle(out, new java.util.Random(p.getRandom().nextLong()));
            return out.subList(0, Math.min(n, out.size()));
        }
        return out;
    }

    /** The blow that lands with a weapon art armed: that skill, paid for now (or null: a plain blow). */
    public static RObject takeArmed(ServerPlayer p) {
        // An empty-hand hit cannot spend the charge. The original three-second window still applies.
        if (!(p.getMainHandItem().getItem() instanceof KnightSwordItem)) return null;
        Armed a = ARMED.remove(p.getUUID());
        if (a == null || !canAct(p) || !a.valid(Hero.of(p), available(p), p.level().getGameTime())
                || cooling(p, a.skill) > 0) return null;
        RObject s = raw(a.skill);
        if (s == null || Hero.mp(p) < s.i("mp_cost")) return null;
        pay(p, s);
        return s;
    }
}
