package dev.bs2mc.combat.progression;

import dev.bs2mc.combat.PlayerStates;
import dev.bs2mc.data.Bs2Game;
import dev.bs2mc.data.RObject;
import dev.bs2mc.data.SkillData;
import dev.bs2mc.rpg.Hero;
import java.util.function.BiConsumer;
import java.util.function.IntFunction;
import java.util.function.IntPredicate;
import java.util.regex.Pattern;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;

/** Ordinary weapon traits. The caller owns damage, target immunity, hit caps and a single groggy check. */
public final class WeaponEffects {
    private static final Pattern STATE = Pattern.compile("<ステート変化[：:]\\s*(\\d+)\\s*,\\s*(\\d+)\\s*>");
    private static final Pattern GUARD = Pattern.compile("<防御状態無視率[：:]\\s*(\\d+(?:\\.\\d+)?)\\s*>");
    private static final Pattern DRAIN = Pattern.compile("<変換攻撃判定[：:]100>");
    private static final Pattern ABSORB = Pattern.compile("<HP変換攻撃[：:]100,100>");

    private WeaponEffects() {}

    /** As in VR skillByState, the last matching state wins. Missing formulas retain the base weapon. */
    public static SkillData select(ServerPlayer player, SkillData basic) {
        return select(basic, id -> PlayerStates.has(player, id), Bs2Game::skill);
    }

    static SkillData select(SkillData basic, IntPredicate has, IntFunction<SkillData> lookup) {
        if (basic == null || basic.note() == null) return basic;
        var m = STATE.matcher(basic.note());
        int id = basic.id();
        while (m.find()) {
            try {
                if (has.test(Integer.parseInt(m.group(2)))) id = Integer.parseInt(m.group(1));
            } catch (NumberFormatException ignored) {
                // A malformed tag must not discard the last valid one.
            }
        }
        return id == basic.id() ? basic : WeaponAttack.resolve(lookup.apply(id), basic);
    }

    static double penetration(SkillData s) {
        if (s == null || s.note() == null) return 0;
        var m = GUARD.matcher(s.note());
        return m.find() ? Math.clamp(Double.parseDouble(m.group(1)), 0, 100) : 0;
    }

    /** Only skips the ordinary guard reduction. Roar, story protection and hit checks remain authoritative. */
    public static boolean ignoresGuard(SkillData s, RandomSource random) {
        double chance = penetration(s);
        return chance >= 100 || (chance > 0 && random.nextInt(100) < chance);
    }

    static double stun(RObject source) {
        double sum = 0;
        if (source != null) for (Object raw : source.list("features"))
            if (raw instanceof RObject f && f.i("code") == 32 && f.i("data_id") == 13) sum += f.d("value");
        return sum;
    }

    public static double stun(ServerPlayer player) {
        var hero = Hero.of(player);
        double sum = 0;
        for (int k = 0; k < Hero.SLOTS; k++) sum += stun(Hero.dbItem(k == 0 ? 'w' : 'a', hero.equip(k)));
        return Math.clamp(sum, 0, 1);
    }

    /** Emit raw state chances only. Use Bs2Enemy's state-rate and immunity checks before applying them. */
    public static void onStrike(ServerPlayer player, SkillData landed, BiConsumer<Integer, Double> apply) {
        if (landed == null) return;
        for (var effect : landed.effects()) {
            if (effect.code() != 21 || effect.dataId() != 0 || effect.value1() <= 0) continue;
            var hero = Hero.of(player);
            for (int k = 0; k < Hero.SLOTS; k++)
                traits(Hero.dbItem(k == 0 ? 'w' : 'a', hero.equip(k)), effect.value1(), apply);
            for (var state : PlayerStates.states(player)) for (var f : state.features())
                if (f.code() == 32) emit(f.dataId(), f.value() * effect.value1(), apply);
        }
    }

    static void traits(RObject source, double rate, BiConsumer<Integer, Double> apply) {
        if (source != null) for (Object o : source.list("features"))
            if (o instanceof RObject f && f.i("code") == 32)
                emit(f.i("data_id"), f.d("value") * rate, apply);
    }

    private static void emit(int id, double chance, BiConsumer<Integer, Double> apply) {
        // State 13 is the groggy bonus. Instant death and Break must not bypass the combat rules.
        if (id > 1 && id != 7 && id != 8 && id != 13 && chance > 0) apply.accept(id, chance);
    }

    static double drain(SkillData s, double lost) {
        if (s == null || s.damageType() != 1 || s.note() == null || !Double.isFinite(lost) || lost <= 0) return 0;
        return DRAIN.matcher(s.note()).find() && ABSORB.matcher(s.note()).find() ? Math.floor(lost) : 0;
    }

    /** S852–859 apply S865–872 to the user once per landed swing. Only the focus marker is global to
     * the player. The ATK bonuses are sampled on this blade alone, never carried onto a replacement. */
    static int nextFocus(SkillData s, IntFunction<SkillData> lookup) {
        if (s == null || s.id() < 852 || s.id() > 859 || s.note() == null) return 0;
        int id = s.id() + 13;
        if (!s.note().contains("<使用者効果 " + id + ">")) return 0;
        var action = lookup.apply(id);
        if (action != null && action.scope() == 11) for (var e : action.effects())
            if (e.code() == 21 && e.value1() >= 1 && e.dataId() >= 182 && e.dataId() <= 188) return e.dataId();
        return 0;
    }

    public static int[] withFocus(ServerPlayer player, SkillData basic, int[] user) {
        if (basic == null || basic.id() < 853 || basic.id() > 859 || !PlayerStates.has(player, basic.id() - 671)) return user;
        double rate = 1;
        for (int n = 0; n < basic.id() - 852; n++) {
            var buff = Bs2Game.state(172 + n);
            if (buff != null) rate *= buff.paramRate(2);
        }
        int[] out = user.clone();
        out[2] = (int) Math.round(user[2] * rate);
        return out;
    }

    /** Call once after a confirmed hit with actual RPG HP lost, excluding overkill and other attackers. */
    public static void afterHit(ServerPlayer player, SkillData landed, double lost) {
        if (!(lost > 0) || !player.isAlive() || player.isSpectator()) return;
        double heal = drain(landed, lost);
        if (heal > 0) player.heal((float) (heal * player.getMaxHealth() / Math.max(1, Hero.params(player)[0])));
        int marker = nextFocus(landed, Bs2Game::skill);
        if (marker == 0 || !(player.level() instanceof ServerLevel level)) return;
        var focus = Bs2Game.state(marker);
        if (focus == null) return;
        for (int id = 182; id <= 188; id++) if (id != marker && PlayerStates.has(player, id))
            PlayerStates.remove(player, id, level.getGameTime());
        PlayerStates.add(level, player, focus, player.getRandom());
    }
}
