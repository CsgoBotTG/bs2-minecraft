package dev.bs2mc.combat.boss.patterns;

import dev.bs2mc.combat.Formula;
import dev.bs2mc.combat.Moves;
import dev.bs2mc.data.SkillData;

/** VX Ace MP damage (2), MP drain (6) and negative MP recovery (12). Never subtract HP. */
public final class EnemyMana {
    private EnemyMana() {}

    public static boolean formula(SkillData s) {
        return s.damageType() == 2 || s.damageType() == 6;
    }

    public static boolean affects(SkillData s) {
        if (formula(s)) return true;
        for (var e : s.effects()) if (e.code() == 12 && (e.value1() < 0 || e.value2() < 0)) return true;
        return false;
    }

    /** Unknown MP formulas must not turn into an ordinary physical attack. */
    public static double base(SkillData s, int[] attacker, int[] target, double roll) {
        if (!formula(s)) return 0;
        Formula f = Formula.parse(s.formula());
        if (f == null) return 0;
        return Math.max(0, f.eval(attacker, target)) * Math.max(0, 1 + (roll * 2 - 1) * s.variance() / 100);
    }

    /** The formula uses element and equipment multipliers. Negative recovery uses REC instead.
     * The same guard, difficulty and per-player contact budget apply to both. */
    public static int loss(SkillData s, int current, int max, double rec, double damage,
                           double scale, int hits, int prior) {
        int count = Math.min(hits, Moves.hits(s) - prior);
        if (count <= 0 || current <= 0 || max <= 0 || scale <= 0) return 0;
        double effect = 0;
        for (var e : s.effects()) if (e.code() == 12 && (e.value1() < 0 || e.value2() < 0))
            effect -= max * e.value1() + e.value2();
        double fixed = Math.floor(Math.max(0, effect * rec * scale));
        long rolled = formula(s) ? Math.round(Math.max(0, damage * scale)) : 0;
        return (int) Math.min(current, (fixed + rolled) * count);
    }
}
