package dev.bs2mc.combat.progression;

import dev.bs2mc.combat.Formula;
import dev.bs2mc.data.SkillData;

/** Hero casts only. Neither attacks by the AI nor resource checks pass through this helper. */
public final class SpellDamage {
    private SpellDamage() {}

    private static final String CHAOS = "1000+b.hp*1/4+a.mat*4-b.mdf*2";
    private static final String ENVY = "(a.mat*4-b.mdf*2)*([100*a.mmp/a.mp,1000].min)/100";
    private static final String RAIN = "(a.mat*4-b.mdf*2)*([100*b.mhp/b.hp,300].min)/100";

    /** No general Ruby evaluator. Restrict non-linear forms to the verified player scrolls. */
    public static boolean applies(SkillData s) {
        if (s == null || (s.damageType() != 1 && s.damageType() != 5) || s.formula() == null) return false;
        String f = s.formula();
        boolean magic = f.contains("a.mat") && f.contains("b.mdf");
        boolean art = s.id() != 1 && f.contains("a.atk") && f.contains("b.def");
        if (!magic && !art) return false;
        return switch (s.id()) {
            case 153 -> CHAOS.equals(f.replace(" ", ""));
            case 838 -> ENVY.equals(f.replace(" ", ""));
            case 840 -> RAIN.equals(f.replace(" ", ""));
            default -> Formula.parse(f) != null;
        };
    }

    /** One hit before variance and element. Skills pays MP first and owns target selection and repeats. */
    public static double base(SkillData s, int[] user, int[] target, int mp, double hp, double maxHp) {
        if (!applies(s)) return -1;
        double current = Math.clamp(hp, 0, Math.max(0, maxHp));
        double power = user[4] * 4.0;
        double defense = target[5] * 2.0;
        return switch (s.id()) {
            case 153 -> WeaponAttack.defended(1000 + Math.floor(current / 4) + power, defense);
            case 838 -> WeaponAttack.defended(power, defense) * ratio(user[1], mp, 10);
            case 840 -> WeaponAttack.defended(power, defense) * ratio(maxHp, current, 3);
            default -> {
                Formula f = Formula.parse(s.formula());
                int[] bare = target.clone();
                bare[3] = bare[5] = 0;
                double full = f.eval(user, bare);
                yield WeaponAttack.defended(full, full - f.eval(user, target));
            }
        };
    }

    private static double ratio(double max, double remaining, int cap) {
        return Math.clamp(Math.floor(100 * max / Math.max(1, remaining)) / 100, 1, cap);
    }

    /** Negative Recover HP on scrolls and skills, outside variance and element but inside the hit cap.
     * S848 has damage type zero. The scythe family already contributes via WeaponAttack.damage. */
    public static double hpCut(SkillData s, double maxHp) {
        if (s == null || !(maxHp > 0) || !Double.isFinite(maxHp)) return 0;
        boolean allowed = switch (s.id()) {
            case 37, 244, 841, 842, 896 -> s.damageType() == 1;
            case 848 -> s.damageType() == 0;
            default -> false;
        };
        if (allowed) for (var e : s.effects()) if (e.code() == 11 && e.value1() < 0)
            return Math.max(0, -(maxHp * e.value1() + e.value2()));
        return 0;
    }

    public static double hpCut(SkillData s, double maxHp, int enemy, java.util.Collection<Integer> states) {
        double share = hpCut(s, maxHp);
        return share > 0 ? Math.ceil(share * EnemyRates.rate(enemy, EnemyRates.REC, states)) : 0;
    }
}
