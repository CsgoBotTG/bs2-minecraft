package dev.bs2mc.rpg;

import dev.bs2mc.combat.Formula;
import dev.bs2mc.combat.PlayerStates;
import dev.bs2mc.data.Bs2Game;
import dev.bs2mc.data.GameFiles;
import dev.bs2mc.data.RObject;
import dev.bs2mc.data.SkillData;
import dev.bs2mc.entity.Bs2Enemy;
import dev.bs2mc.net.MenuPayload;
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
    private static final Map<UUID, List<Integer>> OPEN = new HashMap<>();
    private static final Map<UUID, Map<Integer, Long>> COOLING = new HashMap<>();
    private record Armed(int skill, long until) {}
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
        TreeSet<Integer> out = new TreeSet<>();
        RObject cls = Hero.dbClass(d.actor());
        if (cls != null) for (Object o : cls.list("learnings"))
            if (o instanceof RObject l && l.i("level") <= d.level()) out.add(l.i("skill_id"));
        for (RObject s : sources(p)) if (s != null) for (Object o : s.list("features"))
            if (o instanceof RObject f && f.i("code") == 43) out.add(f.i("data_id"));
        out.addAll(d.learned());
        out.removeAll(d.forgotten());
        out.remove(EVADE);
        out.removeIf(id -> { RObject s = raw(id); return s == null || s.i("stype_id") <= 0 || s.s("name").isBlank(); });
        return List.copyOf(out);
    }

    /** What gives the hero features: actor, class, the equipment, the covenant's spirit (VX Ace feature_objects). */
    static List<RObject> sources(ServerPlayer p) {
        Hero.Data d = Hero.of(p);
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
    static boolean weaponArt(RObject s) {
        int scope = s.i("scope");
        if (scope != 1 && scope != 3) return false;
        for (Object o : s.list("effects"))
            if (o instanceof RObject e && e.i("code") == 21 && (e.i("data_id") == 7 || e.i("data_id") == 8)) return true;
        RObject dmg = s.o("damage");
        int type = dmg == null ? 0 : dmg.i("type");
        if (type != 1 && type != 5) return false;
        if (s.i("hit_type") == 1) return true;
        return s.i("hit_type") == 0 && dmg.s("formula").matches(".*\\b(a\\.atk|b\\.def)\\b.*");
    }

    static boolean onEnemies(RObject s) {
        int scope = s.i("scope");
        return scope >= 1 && scope <= 6;
    }

    // ---- the menu ---------------------------------------------------------------------------------------------------

    public static void open(ServerPlayer p) {
        OPEN.put(p.getUUID(), known(p));
        send(p);
    }

    private static void send(ServerPlayer p) {
        List<Integer> list = OPEN.get(p.getUUID());
        if (list == null) return;
        int mp = Hero.mp(p);
        Armed armed = ARMED.get(p.getUUID());
        List<MenuPayload.Entry> e = new ArrayList<>();
        for (int id : list) {
            RObject s = raw(id);
            double cd = cooling(p, id);
            int cost = s.i("mp_cost");
            String right = (cost > 0 ? cost + " MP" : "") + (cd > 0 ? String.format("  %.1fs", cd) : "")
                    + (armed != null && armed.skill == id ? "  ⚔" : "");
            boolean ok = s.i("occasion") != 3 && mp >= cost && cd <= 0;
            e.add(new MenuPayload.Entry(s.s("name"), s.s("description").replace("\r", "").replace('\n', ' '), right.trim(), ok, false));
        }
        if (e.isEmpty()) e.add(new MenuPayload.Entry(Component.translatable("screen.bs2mc.skills_none").getString(), "", "", false, false));
        int[] ps = Hero.params(p);
        PacketDistributor.sendToPlayer(p, new MenuPayload("skills", Component.translatable("screen.bs2mc.skills").getString(),
                "MP " + mp + " / " + ps[1], e));
    }

    /** A pick: index in the list, -2 opens, below 0 closes. Using a skill closes the menu (it is used in the world). */
    public static void pick(ServerPlayer p, int index) {
        if (index == -2) { open(p); return; }
        List<Integer> list = OPEN.get(p.getUUID());
        if (list == null) return;
        if (index < 0 || index >= list.size()) { OPEN.remove(p.getUUID()); return; }
        setQuick(p, list.get(index));                   // (the one picked is the quick spell from now on)
        if (use(p, list.get(index))) {
            OPEN.remove(p.getUUID());
            PacketDistributor.sendToPlayer(p, new MenuPayload("close", "", "", List.of()));
        } else {
            send(p);
        }
    }

    // ---- the quick spell (keys Z: use, X: the next one) - as a souls game's attuned spell, no menu in a fight ----------

    private static final String QUICK = "bs2mc_quick_skill";
    private static final Map<UUID, String> SHOWN = new HashMap<>();

    /** The quick spell: the one set, if still known; else the first known; 0 none. */
    public static int quick(ServerPlayer p) {
        List<Integer> k = known(p);
        int id = p.getPersistentData().getIntOr(QUICK, 0);
        return k.contains(id) ? id : k.isEmpty() ? 0 : k.get(0);
    }

    static void setQuick(ServerPlayer p, int id) {
        p.getPersistentData().putInt(QUICK, id);
        sendQuick(p);
    }

    /** Key X: the next known skill (dir +1) or the one before (-1). */
    public static void cycle(ServerPlayer p, int dir) {
        List<Integer> k = known(p);
        if (k.isEmpty()) { p.sendSystemMessage(Component.translatable("screen.bs2mc.skills_none"), true); return; }
        int at = Math.max(0, k.indexOf(quick(p)));
        setQuick(p, k.get(Math.floorMod(at + (dir < 0 ? -1 : 1), k.size())));
        p.level().playSound(null, p.blockPosition(), SoundEvents.UI_BUTTON_CLICK.value(), SoundSource.PLAYERS, 0.3F, 1.6F);
    }

    /** Key Z: the quick spell, now. */
    public static void castQuick(ServerPlayer p) {
        int id = quick(p);
        if (id == 0) { p.sendSystemMessage(Component.translatable("screen.bs2mc.skills_none"), true); return; }
        use(p, id);
        sendQuick(p);
    }

    /** The quick spell on the HUD: name, MP cost, cool-down left (tenths of a second), usable now; sent when it changes. */
    public static void sendQuick(ServerPlayer p) {
        if (!p.connection.hasChannel(dev.bs2mc.net.ScreenPayload.TYPE)) return;
        int id = quick(p);
        RObject s = id == 0 ? null : raw(id);
        String name = s == null ? "" : s.s("name");
        int cost = s == null ? 0 : s.i("mp_cost");
        int cd = s == null ? 0 : (int) Math.ceil(cooling(p, id) * 10);
        boolean ok = s != null && s.i("occasion") != 3 && Hero.mp(p) >= cost && cd <= 0;
        Armed armed = ARMED.get(p.getUUID());
        boolean on = armed != null && armed.skill == id && armed.until > p.level().getGameTime();
        String key = name + "|" + cost + "|" + cd + "|" + ok + "|" + on;
        if (key.equals(SHOWN.get(p.getUUID()))) return;
        SHOWN.put(p.getUUID(), key);
        PacketDistributor.sendToPlayer(p, new dev.bs2mc.net.ScreenPayload("quickskill", List.of(cost, cd, ok ? 1 : 0, on ? 1 : 0), name, false));
    }

    public static void reset() {
        SHOWN.clear();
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
        if (s == null || !known(p).contains(id)) return false;
        if (s.i("occasion") == 3) return fail(p, s, "message.bs2mc.skill_never");
        if (Hero.mp(p) < s.i("mp_cost")) return fail(p, s, "message.bs2mc.skill_no_mp");
        double cd = cooling(p, id);
        if (cd > 0) return fail(p, s, "message.bs2mc.skill_cooling", String.format("%.1f", cd));
        ServerLevel level = (ServerLevel) p.level();
        if (onEnemies(s) && weaponArt(s)) {
            ARMED.put(p.getUUID(), new Armed(id, level.getGameTime() + Math.round(ARMED_SECONDS * 20)));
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
        Armed a = ARMED.remove(p.getUUID());
        if (a == null || p.level().getGameTime() > a.until) return null;
        RObject s = raw(a.skill);
        if (s == null || Hero.mp(p) < s.i("mp_cost")) return null;
        pay(p, s);
        return s;
    }
}
