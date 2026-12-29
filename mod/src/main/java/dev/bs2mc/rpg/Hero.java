package dev.bs2mc.rpg;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.bs2mc.combat.progression.ArmorEffects;
import dev.bs2mc.Bs2Mc;
import dev.bs2mc.data.Bs2Game;
import dev.bs2mc.data.GameFiles;
import dev.bs2mc.data.RObject;
import dev.bs2mc.data.RTable;
import dev.bs2mc.net.HeroProfilePayload;
import dev.bs2mc.story.StoryState;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Each player's hero (CLAUDE.md 9.4, 9.7): one of the game's actors (the prologue's statues choose it - Change Party
 * Member 129 adds actor 2-10, each a class of its own), its level and EXP (the class's EXP curve), souls (the game's
 * gold) and equipment (weapon, shield, head, body, accessory - weapon/armour ids of the database). Its eight parameters
 * are the class's at that level plus the equipment's (VX Ace param_base + equips), and the enemies and the player's
 * blows use them. HP itself stays the player's Minecraft health, as a share: the hero's HP = health / max * MHP.
 * Kept with the world (SavedData), by player.
 */
public final class Hero extends SavedData {
    static final int MAX_GOLD = 99_999_999;

    /** What one player's hero is. */
    /** Equipment slots, and the equipment type (etype) each takes: weapon, shield/gun, head, body, ring x4. */
    public static final int SLOTS = 8;
    public static final int[] SLOT_ETYPE = {0, 1, 2, 3, 4, 4, 4, 4};

    public static final class Data {
        int actor, level, exp, gold;
        /** By slot: weapon, shield/gun, head, body, four rings (the game's script 装備拡張: [0, 1, 2, 3, 4, 4, 4, 4]). */
        final int[] equips = new int[SLOTS];
        /** What the story added to the eight parameters for good (Ruby add_param: the coloured souls...). */
        final int[] plus = new int[8];
        /** Herbal flasks left (item 1 of the game: 50% HP); -1 until the first refill. */
        int flasks = -1;
        long lastShortcutTick = Long.MIN_VALUE; // only guard against two inputs in the same tick
        final int[] shortcuts = new int[9];
        { shortcuts[8] = Shortcuts.FLASK; }
        /** The covenant: the spirit this hero is pledged to (the game's 誓約 partner; 0: none). Each player's own. */
        int partner;
        /** MP left (-1: full); skills the story taught (318) or took away, beyond the class's at its level. */
        int mp = -1;
        final java.util.Set<Integer> learned = new java.util.TreeSet<>(), forgotten = new java.util.TreeSet<>();

        static final Codec<Data> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.INT.fieldOf("actor").forGetter(d -> d.actor),
                Codec.INT.fieldOf("level").forGetter(d -> d.level),
                Codec.INT.optionalFieldOf("exp", 0).forGetter(d -> d.exp),
                Codec.INT.optionalFieldOf("gold", 0).forGetter(d -> d.gold),
                Codec.INT.listOf().optionalFieldOf("equips", List.of()).forGetter(d -> java.util.Arrays.stream(d.equips).boxed().toList()),
                Codec.INT.optionalFieldOf("flasks", -1).forGetter(d -> d.flasks),
                Codec.INT.listOf().optionalFieldOf("plus", List.of()).forGetter(d -> java.util.Arrays.stream(d.plus).boxed().toList()),
                Codec.INT.optionalFieldOf("partner", 0).forGetter(d -> d.partner),
                Codec.INT.optionalFieldOf("mp", -1).forGetter(d -> d.mp),
                Codec.INT.listOf().optionalFieldOf("learned", List.of()).forGetter(d -> List.copyOf(d.learned)),
                Codec.INT.listOf().optionalFieldOf("forgotten", List.of()).forGetter(d -> List.copyOf(d.forgotten)),
                Codec.INT.listOf().optionalFieldOf("shortcuts", List.of()).forGetter(d -> java.util.Arrays.stream(d.shortcuts).boxed().toList())
        ).apply(i, (a, l, e, g, eq, fl, pl, pa, mp, le, fo, bar) -> {
            Data d = new Data();
            d.actor = a; d.level = l; d.exp = e; d.gold = g; d.flasks = fl; d.partner = pa; d.mp = mp;
            if (bar.size() == 9) {
                java.util.Arrays.fill(d.shortcuts, 0);
                for (int k = 0; k < 9; k++) if (bar.get(k) > 0) Shortcuts.assign(d.shortcuts, k, bar.get(k));
            }
            d.learned.addAll(le);
            d.forgotten.addAll(fo);
            for (int k = 0; k < Math.min(SLOTS, eq.size()); k++) d.equips[k] = eq.get(k);
            for (int k = 0; k < Math.min(8, pl.size()); k++) d.plus[k] = pl.get(k);
            return d;
        }));

        public int actor() { return actor; }
        public int level() { return level; }
        public int[] equips() { return equips; }
        public int exp() { return exp; }
        public int gold() { return gold; }
        public int weapon() { return equips[0]; }
        public int equip(int slot) { return equips[slot]; }
        public int partner() { return partner; }
        public java.util.Set<Integer> learned() { return learned; }
        public java.util.Set<Integer> forgotten() { return forgotten; }
    }

    /** The hero's MP now (full until something spent it). */
    public static int mp(ServerPlayer p) {
        int max = params(p)[1];
        int mp = of(p).mp;
        return mp < 0 ? max : Math.min(mp, max);
    }

    /** MP up or down (spent by a skill, back from an item), kept within 0..MMP. */
    public static void addMp(ServerPlayer p, int n) {
        Data d = of(p);
        int max = params(p)[1];
        if (max == 0) return; // A113: a zero gain must not turn a partly spent reserve into the "full" sentinel.
        int now = Math.clamp((long) mp(p) + n, 0, max);
        d.mp = now >= max ? -1 : now;
        get(p.level().getServer()).setDirty();
        sync(p);
    }

    /** The story teaches the hero skill {@code id} (318) or takes it away. */
    public static void learn(ServerPlayer p, int id, boolean learn) {
        Data d = of(p);
        if (learn) { d.learned.add(id); d.forgotten.remove(id); }
        else { d.learned.remove(id); d.forgotten.add(id); }
        get(p.level().getServer()).setDirty();
    }

    /** The database's actor / class / weapon or armour of the hero (for the skills: learnings and features). */
    static RObject dbActor(int id) { return Db.actor(id); }
    static RObject dbClass(int actor) { return Db.cls(actor); }

    // ---- the covenant (the game's scripts 誓約 / 誓約データベース) -----------------------------------------------------
    // Spirit n is actor SPIRIT_ACTOR[n] of the database (the first 32: actors 17-48, then 72-99, 102-105, 115-118); the hero
    // takes on its features - parameter rates (21), special parameters (23: 3 = pharmacology, what healing heals) - at
    // affinity 3 (x 1.0, as every pair in BS2). One partner at a time (MAX[1] = 1). Which spirits there are, the story says
    // ($game_party.add_spirit - the party's, in the story's flags 's'); whom to pledge to, each player chooses.

    private static final int[] SPIRIT_ACTOR = new int[69];
    static {
        for (int n = 1; n <= 32; n++) SPIRIT_ACTOR[n] = 16 + n;
        for (int n = 33; n <= 60; n++) SPIRIT_ACTOR[n] = 39 + n;
        for (int n = 61; n <= 64; n++) SPIRIT_ACTOR[n] = 41 + n;
        for (int n = 65; n <= 68; n++) SPIRIT_ACTOR[n] = 50 + n;
    }

    /** The database actor of spirit {@code n}, or 0. */
    public static int spiritActor(int n) {
        return n > 0 && n < SPIRIT_ACTOR.length ? SPIRIT_ACTOR[n] : 0;
    }

    public static RObject spirit(int n) { return Db.actor(spiritActor(n)); }

    /** The name of spirit {@code n} (its actor's), or "". */
    public static String spiritName(int n) {
        RObject a = spirit(n);
        return a == null ? "" : a.s("name");
    }

    /** {@code p}'s hero pledges to spirit {@code n} (0: to none). */
    public static void pledge(ServerPlayer p, int n) {
        Data d = of(p);
        if (d.partner == n) return;
        d.partner = n;
        get(p.level().getServer()).setDirty();
        sync(p);
    }

    /** The story took spirit {@code n} away (remove_spirit / Spirits.remove_partner): no one is pledged to it any more. */
    public static void forsake(net.minecraft.server.MinecraftServer server, int n) {
        String name = spiritName(n);
        for (ServerPlayer p : server.getPlayerList().getPlayers()) if (of(p).partner == n) { pledge(p, 0); if (!name.isEmpty()) GROWN.put(p.getUUID(), name); }
        Hero h = get(server);
        for (Data d : h.heroes.values()) if (d.partner == n) { d.partner = 0; h.setDirty(); }
    }

    /** Who lost a covenant just now, by the spirit's name: the story's next spirit of that name (Nod's, grown) takes it on. */
    private static final Map<java.util.UUID, String> GROWN = new java.util.HashMap<>();

    /** The story gave spirit {@code n} (add_spirit): those whose covenant of that name it just ended are pledged to it. */
    public static void spiritAdded(net.minecraft.server.MinecraftServer server, int n) {
        String name = spiritName(n);
        for (ServerPlayer p : server.getPlayerList().getPlayers())
            if (!name.isEmpty() && name.equals(GROWN.remove(p.getUUID()))) pledge(p, n);
    }

    /** The partner's features of a code (21: rate of parameter data, 23: special parameter data), multiplied. */
    static double partnerRate(int partner, int code, int data) {
        RObject a = spirit(partner);
        double r = 1;
        if (a != null) for (Object o : a.list("features"))
            if (o instanceof RObject f && f.i("code") == code && f.i("data_id") == data) r *= f.d("value");
        return r;
    }

    public static double criticalRate(ServerPlayer p) {
        return dev.bs2mc.combat.progression.WeaponCritical.cri(Skills.sources(p),
                dev.bs2mc.combat.PlayerStates.states(p));
    }

    /** VX Ace state susceptibility for hostile effects only. Death remains an execution in PlayerCombat. */
    public static double stateRate(Player player, int stateId) {
        if (!ArmorEffects.ENABLED || stateId <= 1 || !(player instanceof ServerPlayer p) || p.level().getServer() == null) return 1;
        return stateRate(Skills.sources(p), dev.bs2mc.combat.PlayerStates.states(p), stateId);
    }

    static double stateRate(List<RObject> sources, java.util.Collection<dev.bs2mc.data.StateData> active, int stateId) {
        double rate = 1;
        for (RObject source : sources) if (source != null) for (Object o : source.list("features")) {
            if (!(o instanceof RObject f) || f.i("data_id") != stateId) continue;
            if (f.i("code") == 14) return 0;
            if (f.i("code") == 13) rate *= f.d("value");
        }
        for (var state : active) for (var f : state.features()) {
            if (f.dataId() != stateId) continue;
            if (f.code() == 14) return 0;
            if (f.code() == 13) rate *= f.value();
        }
        return Math.max(0, rate);
    }

    /** HP recovery from items uses both the recipient's REC and item-only PHA (rings and covenant). */
    public static double pharmacology(Player p) {
        if (!(p instanceof ServerPlayer sp) || sp.level().getServer() == null) return 1;
        if (!ArmorEffects.ENABLED) return partnerRate(of(sp).partner, 23, 3);
        return itemRecovery(Skills.sources(sp), Skills.recoveryRate(sp));
    }

    static double itemRecovery(List<RObject> sources, double recovery) {
        for (RObject source : sources) if (source != null) for (Object o : source.list("features"))
            if (o instanceof RObject f && f.i("code") == 23 && f.i("data_id") == 3) recovery *= f.d("value");
        return Math.max(0, recovery);
    }

    private static final Codec<Hero> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.unboundedMap(Codec.STRING, Data.CODEC).optionalFieldOf("heroes", Map.of()).forGetter(h -> Map.copyOf(h.heroes)),
            Codec.INT.optionalFieldOf("last_actor", 0).forGetter(h -> h.lastActor)
    ).apply(i, Hero::new));
    static final SavedDataType<Hero> TYPE = new SavedDataType<>(Identifier.fromNamespaceAndPath(Bs2Mc.MODID, "heroes"), Hero::new, CODEC);

    private final Map<String, Data> heroes = new HashMap<>();
    /** The actor the story chose last (a player without a hero of their own takes it: one who joins later). */
    private int lastActor;

    public Hero() {}

    private Hero(Map<String, Data> heroes, int lastActor) {
        this.heroes.putAll(heroes);
        this.lastActor = lastActor;
    }

    static Hero get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(TYPE);
    }

    /** Shared bag stacks have no owner. An offline companion's equipment must not become saleable. */
    static boolean ownsBag(ServerPlayer player) {
        MinecraftServer server = player.level().getServer();
        var heroes = get(server).heroes;
        return server.getPlayerList().getPlayerCount() == 1 && heroes.size() == 1
                && heroes.containsKey(player.getUUID().toString());
    }

    /** The hero the game starts with before the prologue chooses one (actor 2: the first statue). */
    static final int DEFAULT_ACTOR = 2;

    /** Does {@code p}'s hero wear weapon ('w') or armour ('a') {@code id}? (Slot 0 the weapon, slot 1 either.) */
    public static boolean wears(ServerPlayer p, char kind, int id) {
        int[] e = of(p).equips;
        for (int k = 0; k < SLOTS; k++)
            if (e[k] == id && (k == 1 || (kind == 'w') == (k == 0))) return true;
        return false;
    }

    /** CE77 and T174 test each possible protagonist separately. Another player's gear never counts. */
    public static boolean actorCondition(ServerPlayer p, int actor, int test, int value) {
        return actorCondition(of(p), actor, test, value, id -> dev.bs2mc.combat.PlayerStates.has(p, id));
    }

    static boolean actorCondition(Data d, int actor, int test, int value, java.util.function.IntPredicate hasState) {
        if (actor <= 0 || d.actor != actor) return false;
        return switch (test) {
            case 0 -> true;
            case 2 -> {
                RObject a = Db.actor(actor);
                yield a != null && a.i("class_id") == value;
            }
            case 3 -> {
                if (d.forgotten.contains(value)) yield false;
                if (d.learned.contains(value)) yield true;
                RObject cls = Db.cls(actor);
                yield cls != null && cls.list("learnings").stream().anyMatch(o -> o instanceof RObject l
                        && l.i("skill_id") == value && l.i("level") <= d.level);
            }
            case 4 -> value > 0 && d.weapon() == value;
            case 5 -> value > 0 && java.util.Arrays.stream(d.equips, 1, SLOTS).anyMatch(id -> id == value);
            case 6 -> hasState.test(value);
            default -> false;
        };
    }

    /** {@code p}'s hero (made from the story's last chosen actor, or the default, the first time). */
    public static Data of(ServerPlayer p) {
        Hero h = get(p.level().getServer());
        Data d = h.heroes.get(p.getUUID().toString());
        if (d == null) {
            d = new Data();
            become(d, h.lastActor > 0 ? h.lastActor : DEFAULT_ACTOR);
            h.heroes.put(p.getUUID().toString(), d);
            h.setDirty();
        }
        return d;
    }

    private static void become(Data d, int actor) {
        RObject a = Db.actor(actor);
        d.actor = actor;
        d.level = a == null ? 1 : Math.max(1, a.i("initial_level"));
        d.exp = expFor(actor, d.level);
        List<Object> eq = a == null ? List.of() : a.list("equips");
        for (int k = 0; k < SLOTS; k++) d.equips[k] = k < eq.size() && eq.get(k) instanceof Number n ? n.intValue() : 0;
    }

    // ---- what it is ----------------------------------------------------------------------------------------------

    /** The eight parameters (mhp mmp atk def mat mdf agi luk) of {@code p}'s hero; the reference hero for others. */
    public static int[] params(Player p) {
        if (!(p instanceof ServerPlayer sp) || sp.level().getServer() == null) {
            int[] a = Bs2Game.heroParams(Bs2Game.REFERENCE_LEVEL);
            a[2] += dev.bs2mc.combat.Groggy.REFERENCE_WEAPON_ATK;
            return a;
        }
        Data d = of(sp);
        return params(d, d.equips);
    }

    /** The menu can supply a projected loadout without briefly mutating the saved hero. */
    static int[] params(Data d, int[] equips) {
        return params(d, equips, d.partner);
    }

    static int[] params(Data d, int[] equips, int partner) {
        int[] out = Db.classParams(d.actor, d.level);
        if (out == null) {                               // (no game: the reference hero)
            out = Bs2Game.heroParams(Bs2Game.REFERENCE_LEVEL);
            out[2] += dev.bs2mc.combat.Groggy.REFERENCE_WEAPON_ATK;
            return out;
        }
        // Game_BattlerBase#param applies the product of FEATURE_PARAM rates once, after all flat bonuses.
        double[] rates = {1, 1, 1, 1, 1, 1, 1, 1};
        for (int k = 0; k < SLOTS; k++) {
            RObject gear = dbItem(k == 0 ? 'w' : 'a', equips[k]);
            if (gear == null) continue;
            var flat = gear.list("params");
            for (int q = 0; q < out.length && q < flat.size(); q++)
                if (flat.get(q) instanceof Number n) out[q] += n.intValue();
            multiplyRates(gear, rates);
        }
        if (partner > 0) multiplyRates(spirit(partner), rates);
        // Game_BattlerBase#param_min: only MMP may reach zero (A113); even MAT x0 leaves one (A150).
        for (int q = 0; q < out.length; q++)
            out[q] = Math.max(q == 1 ? 0 : 1, (int) ((out[q] + d.plus[q]) * rates[q]));
        return out;
    }

    private static void multiplyRates(RObject source, double[] rates) {
        if (source == null) return;
        for (Object feature : source.list("features")) if (feature instanceof RObject f && f.i("code") == 21) {
            int param = f.i("data_id");
            if (param >= 0 && param < rates.length) rates[param] *= f.d("value");
        }
    }

    /** The hero's HP now, from the player's health as a share of MHP. */
    public static int hp(Player p) {
        return Math.round(p.getHealth() / Math.max(1, p.getMaxHealth()) * params(p)[0]);
    }

    /** VX Ace's EXP for a level (Game_Actor#exp_for_level with the class's exp_params). */
    public static int expFor(int actor, int level) {
        double[] e = Db.expParams(actor);
        if (level <= 1) return 0;
        double lv = level, basis = e[0], extra = e[1], accA = e[2], accB = e[3];
        return (int) Math.round(basis * Math.pow(lv - 1, 0.9 + accA / 250) * lv * (lv + 1) / (6 + lv * lv / 50 / accB) + (lv - 1) * extra);
    }

    // ---- what happens to it --------------------------------------------------------------------------------------

    /** Party ability 4 affects only enemy souls. Do not multiply story grants, refunds or purchases. */
    public static int enemySouls(int base, List<ServerPlayer> recipients) {
        if (base <= 0 || !ArmorEffects.ENABLED) return Math.max(0, base);
        boolean doubled = recipients.stream().anyMatch(player ->
                doubleSouls(Skills.sources(player), dev.bs2mc.combat.PlayerStates.states(player)));
        return soulReward(base, doubled);
    }

    static int soulReward(int base, boolean doubled) {
        return Math.clamp(base * (doubled ? 2L : 1L), 0, MAX_GOLD);
    }

    static boolean doubleSouls(List<RObject> sources, java.util.Collection<dev.bs2mc.data.StateData> active) {
        for (var source : sources) if (source != null) for (var obj : source.list("features"))
            if (obj instanceof RObject f && f.i("code") == 64 && f.i("data_id") == 4) return true;
        for (var state : active) for (var f : state.features())
            if (f.code() == 64 && f.dataId() == 4) return true;
        return false;
    }

    /** Souls (the game's gold) gained or lost (negative). */
    public static void addGold(ServerPlayer p, int n) {
        Data d = of(p);
        d.gold = Math.clamp((long) d.gold + n, 0, MAX_GOLD);
        get(p.level().getServer()).setDirty();
        sync(p);
    }

    /** EXP gained (enemies, the story's Change EXP): levels as the class's curve says, with the game's words. */
    public static void gainExp(ServerPlayer p, int n) {
        Data d = of(p);
        d.exp = Math.max(0, d.exp + n);
        int max = Db.maxLevel(d.actor), was = d.level;
        while (d.level < max && d.exp >= expFor(d.actor, d.level + 1)) d.level++;
        while (d.level > 1 && d.exp < expFor(d.actor, d.level)) d.level--;
        get(p.level().getServer()).setDirty();
        if (d.level > was) levelUp(p, d.level);
        sync(p);
    }

    /** Change Level (316): {@code n} levels up or down (EXP to the new level's start). */
    public static void addLevel(ServerPlayer p, int n) {
        Data d = of(p);
        int was = d.level;
        d.level = Math.clamp(d.level + n, 1, Db.maxLevel(d.actor));
        d.exp = expFor(d.actor, d.level);
        get(p.level().getServer()).setDirty();
        if (d.level > was) levelUp(p, d.level);
        sync(p);
    }

    /** Change Party Member (129) adding {@code actor}: the player who ran it becomes that hero (the prologue's class). */
    public static void becomeActor(ServerPlayer p, int actor) {
        Data d = of(p);
        int gold = d.gold;
        become(d, actor);
        d.gold = gold;
        Hero h = get(p.level().getServer());
        h.lastActor = actor;
        h.setDirty();
        p.setHealth(p.getMaxHealth());
        sync(p);
    }

    /** The highest level of actor {@code id} (the database's max_level; 99 without the game). */
    public static int maxLevel(int id) {
        RObject a = Db.actor(id);
        return a == null ? 99 : Math.max(1, a.i("max_level"));
    }

    /** Ruby add_param (k: mhp mmp atk def mat mdf agi luk): the story raises (or lowers) a parameter for good. */
    public static void addParam(ServerPlayer p, int k, int v) {
        if (k < 0 || k >= 8) return;
        Data d = of(p);
        d.plus[k] += v;
        get(p.level().getServer()).setDirty();
        sync(p);
    }

    /** Change Equipment (319): slot 0 weapon, 1-4 armour; 0 takes it off. */
    public static void equip(ServerPlayer p, int slot, int id) {
        if (slot < 0 || slot >= SLOTS) return;
        of(p).equips[slot] = id;
        get(p.level().getServer()).setDirty();
        sync(p);
    }

    /** Full recovery (bonfire, Recover All). Health is already full there; the hero's HUD follows. */
    public static void recover(ServerPlayer p) {
        of(p).mp = -1;
        get(p.level().getServer()).setDirty();
        sync(p);
    }

    // ---- the herbal flask ----------------------------------------------------------------------------------------

    /** Ticks a sip takes (docs/design/combat-design.md: 24): the player slowed meanwhile; a blow does not stop it. */
    static final int SIP_TICKS = 24;
    /** Flasks when the story has not said how many (variable 1 of the game: the flasks' maximum). */
    static final int DEFAULT_FLASKS = 3;
    // An unfinished sip belongs to this body, not another login or save with the same UUID.
    private static final Map<ServerPlayer, Long> SIPPING = new java.util.WeakHashMap<>();

    /** How many flasks a bonfire fills (the game: variable 1, as its bonfire event 1 gives item 1). */
    static int maxFlasks(ServerPlayer p) {
        int v = dev.bs2mc.story.StoryState.get(p.level().getServer()).var(1);
        return v > 0 ? v : DEFAULT_FLASKS;
    }

    public static int flasks(ServerPlayer p) {
        Data d = of(p);
        if (d.flasks < 0) d.flasks = maxFlasks(p);
        return d.flasks;
    }

    /** At a bonfire / after a wipe: the flasks full again. */
    public static void refill(ServerPlayer p) {
        SIPPING.remove(p);
        of(p).flasks = maxFlasks(p);
        of(p).mp = -1;                                   // (and MP: the bonfire recovers all)
        get(p.level().getServer()).setDirty();
        sync(p);
    }

    /** Call only at the point of use. Inventory deltas also include sales, equipment and restocking. */
    public static void itemUsed(ServerPlayer player, char kind, int id, int count) {
        if (count <= 0) return;
        var item = dbItem(kind, id);
        String name = item == null || item.s("name").isBlank() ? "#" + id : item.s("name");
        player.sendSystemMessage(Component.translatable("message.bs2mc.used_item", name, count));
    }

    /** The player uses item {@code item} (1: a sip of the herbal flask: 50% HP, as the game's item 1). */
    public static void use(ServerPlayer p, int item) {
        if (item != 1 || !canDrink(p) || SIPPING.containsKey(p)) return;
        if (flasks(p) <= 0) {
            p.sendSystemMessage(Component.translatable("message.bs2mc.no_flasks"), true);
            return;
        }
        of(p).flasks--;
        itemUsed(p, 'i', 1, 1);
        get(p.level().getServer()).setDirty();
        SIPPING.put(p, p.level().getGameTime() + SIP_TICKS);
        p.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.SLOWNESS, SIP_TICKS, 2, false, false));
        p.level().playSound(null, p.blockPosition(), SoundEvents.GENERIC_DRINK.value(), SoundSource.PLAYERS, 1.0F, 0.9F);
        sync(p);
    }

    /** One flask spent on something else (raising an ally). */
    public static void spendFlask(ServerPlayer p) {
        if (flasks(p) <= 0) return;
        of(p).flasks--;
        itemUsed(p, 'i', 1, 1);
        get(p.level().getServer()).setDirty();
        sync(p);
    }

    private static boolean canDrink(ServerPlayer p) {
        return p.isAlive() && !p.isSpectator() && !dev.bs2mc.story.PartyDeath.downed(p)
                && !dev.bs2mc.story.PartyDeath.ghost(p);
    }

    private static void sip(ServerPlayer p) {
        Long done = SIPPING.get(p);
        if (done == null) return;
        if (!canDrink(p)) {
            SIPPING.remove(p);
            return;
        }
        if (p.level().getGameTime() < done) return;
        SIPPING.remove(p);
        // The charge was spent on wind-up. Apply I1's effects once, including removal of Frailty.
        RObject flask = dbItem('i', 1);
        if (ArmorEffects.ENABLED && flask != null) Menus.applyEffects(p, flask);
        else p.heal((float) (p.getMaxHealth() * 0.5F * pharmacology(p)));
        if (p.level() instanceof net.minecraft.server.level.ServerLevel l)
            l.sendParticles(net.minecraft.core.particles.ParticleTypes.HAPPY_VILLAGER, p.getX(), p.getY() + 1.0, p.getZ(), 10, 0.3, 0.5, 0.3, 0);
    }

    private static void levelUp(ServerPlayer p, int level) {
        p.sendSystemMessage(Component.translatable("message.bs2mc.level_up", level), true);
        p.level().playSound(null, p.blockPosition(), SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 0.8F, 0.9F);
        p.setHealth(p.getMaxHealth());
    }

    /** A 322 event can replace (or deliberately remove) an actor's database portrait. */
    static HeroProfilePayload profile(Data d, int[] ps, StoryState state) {
        RObject actor = Db.actor(d.actor), role = Db.cls(d.actor);
        String name = state.name(d.actor);
        if (name == null) name = actor == null ? "" : actor.s("name");
        String face = actor == null ? "" : actor.s("face_name");
        int index = actor == null ? 0 : actor.i("face_index");
        String changed = state.flag("face" + d.actor);
        if (changed != null) {
            int split = changed.lastIndexOf('|');
            if (split == changed.length() - 2 && split >= 0 && changed.charAt(split + 1) >= '0' && changed.charAt(split + 1) <= '7') {
                face = changed.substring(0, split);
                index = changed.charAt(split + 1) - '0';
            }
        }
        return new HeroProfilePayload(name, role == null ? "" : role.s("name"), spiritName(d.partner),
                face, index, state.var(StoryState.SEN), ps[4], ps[5], ps[6], ps[7]);
    }

    /** The hero's numbers to the player's HUD. */
    public static void sync(ServerPlayer p) {
        if (p.connection == null || !p.connection.hasChannel(dev.bs2mc.net.HeroPayload.TYPE)) return;   // (test players)
        Data d = of(p);
        int[] ps = params(p);
        int next = d.level >= Db.maxLevel(d.actor) ? -1 : expFor(d.actor, d.level + 1);
        Shortcuts.sync(p);
        PacketDistributor.sendToPlayer(p, new dev.bs2mc.net.HeroPayload(d.level, ps[0], ps[1], d.gold, d.exp, next, ps[2], ps[3], flasks(p), mp(p)));
        if (p.level().dimension() == dev.bs2mc.map.MapWorld.WONDERLAND && p.connection.hasChannel(HeroProfilePayload.TYPE))
            PacketDistributor.sendToPlayer(p, profile(d, ps, StoryState.get(p.level().getServer())));
    }

    /** One combat turn of MP regeneration. HP and status durations belong to PlayerStates. */
    public static void regenerateMana(ServerPlayer p) {
        int max = params(p)[1];
        if (max <= 0) return;
        int gain = manaTurn(max, Skills.sources(p), dev.bs2mc.combat.PlayerStates.states(p));
        if (gain == 0) return;
        int current = mp(p);
        if (gain > 0 ? current < max : current > 0) addMp(p, gain);
    }

    static int manaTurn(int max, List<RObject> sources, java.util.Collection<dev.bs2mc.data.StateData> active) {
        double sum = 0;
        for (var source : sources) if (source != null) for (var obj : source.list("features"))
            if (obj instanceof RObject f && f.i("code") == 22 && f.i("data_id") == 8) sum += f.d("value");
        for (var state : active) for (var f : state.features())
            if (f.code() == 22 && f.dataId() == 8) sum += f.value();
        return (int) (sum * Math.max(0, max));
    }

    /** Every 40 ticks per player: the HUD kept right (equipment and the like change it without a call). */
    public static void tick(ServerPlayer p) {
        if (!SIPPING.isEmpty()) sip(p);
        if (p.tickCount % 5 == 0 && p.level().dimension() == dev.bs2mc.map.MapWorld.WONDERLAND) Skills.sendQuick(p);   // (cool-down, MP)
        if (p.tickCount % 40 == 0) {
            sync(p);
            // in Wonderland the hero has their weapon in hand: the sword item (guard, blows); adventure mode has no other way
            if (p.level().dimension() == dev.bs2mc.map.MapWorld.WONDERLAND && !p.isSpectator()
                    && !p.getInventory().contains(st -> st.getItem() instanceof dev.bs2mc.item.KnightSwordItem)) {   // (creative too)
                var sword = new net.minecraft.world.item.ItemStack(Bs2Mc.KNIGHT_SWORD.get());
                if (p.getInventory().getItem(0).isEmpty()) p.getInventory().setItem(0, sword);
                else p.getInventory().add(sword);
            }
        }
    }

    /** The game's database for heroes: actors, classes, weapons, armours (read once). */
    static final class Db {
        private static List<?> actors, classes, weapons, armors, items;
        private static boolean loaded;

        static synchronized void load() {
            if (loaded) return;
            loaded = true;
            GameFiles f = Bs2Game.files();
            if (f == null) return;
            try {
                actors = f.loadData("Actors") instanceof List<?> l ? l : null;
                classes = f.loadData("Classes") instanceof List<?> l ? l : null;
                weapons = f.loadData("Weapons") instanceof List<?> l ? l : null;
                armors = f.loadData("Armors") instanceof List<?> l ? l : null;
                items = f.loadData("Items") instanceof List<?> l ? l : null;
            } catch (Exception e) {
                com.mojang.logging.LogUtils.getLogger().error("BS2: could not read the heroes' database", e);
            }
        }

        static RObject actor(int id) {
            load();
            return actors != null && id > 0 && id < actors.size() && actors.get(id) instanceof RObject o ? o : null;
        }

        static RObject cls(int actor) {
            RObject a = actor(actor);
            int c = a == null ? 0 : a.i("class_id");
            return classes != null && c > 0 && c < classes.size() && classes.get(c) instanceof RObject o ? o : null;
        }

        static int[] classParams(int actor, int level) {
            RObject c = cls(actor);
            RTable t = c == null ? null : c.table("params");
            if (t == null) return null;
            int lv = Math.clamp(level, 1, t.ysize() - 1);
            int[] out = new int[8];
            for (int q = 0; q < 8; q++) out[q] = t.get(q, lv, 0);
            return out;
        }

        static double[] expParams(int actor) {
            RObject c = cls(actor);
            double[] out = {30, 20, 30, 30};
            List<Object> l = c == null ? List.of() : c.list("exp_params");
            for (int k = 0; k < 4 && k < l.size(); k++) if (l.get(k) instanceof Number n) out[k] = n.doubleValue();
            if (out[3] == 0) out[3] = 1;
            return out;
        }

        static int maxLevel(int actor) {
            RObject a = actor(actor);
            return a == null ? 99 : Math.max(1, Math.min(99, a.i("max_level")));
        }

        static String itemName(boolean weapon, int id) {
            load();
            List<?> l = weapon ? weapons : armors;
            return l != null && id > 0 && id < l.size() && l.get(id) instanceof RObject o ? o.s("name") : "";
        }
    }

    /** An item ('i'), weapon ('w') or armour ('a') of the database, or null. */
    public static RObject dbItem(char kind, int id) {
        Db.load();
        List<?> l = kind == 'w' ? Db.weapons : kind == 'a' ? Db.armors : Db.items;
        return l != null && id > 0 && id < l.size() && l.get(id) instanceof RObject o ? o : null;
    }

    /** Snapshot of named records for command completion. */
    public static java.util.Map<Integer, String> itemNames(char kind) {
        Db.load();
        List<?> rows = kind == 'w' ? Db.weapons : kind == 'a' ? Db.armors : Db.items;
        var names = new java.util.LinkedHashMap<Integer, String>();
        if (rows != null) for (int id = 1; id < rows.size(); id++)
            if (rows.get(id) instanceof RObject o && !o.s("name").isBlank()) names.put(id, o.s("name"));
        return names;
    }

    /** For a fresh database (config changed): read again. */
    public static synchronized void reload() {
        Db.loaded = false;
    }

    /** The equipment's names, for a command to show. */
    public static List<String> equipNames(ServerPlayer p) {
        Data d = of(p);
        List<String> out = new ArrayList<>();
        for (int k = 0; k < SLOTS; k++) out.add(Db.itemName(k == 0, d.equips[k]));
        return out;
    }
}
