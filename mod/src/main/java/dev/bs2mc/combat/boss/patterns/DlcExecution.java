package dev.bs2mc.combat.boss.patterns;

import dev.bs2mc.combat.AttackZone.Shape;
import dev.bs2mc.combat.Moves;
import dev.bs2mc.data.SkillData;

/** T606 and T620. Replace a lethal HP effect with the usual guarded-by-timing
 * execution rules and a fixed, local warning. Never reinterpret S512 as a counter here. */
public final class DlcExecution {
    private DlcExecution() {}

    public static boolean matches(int enemy, SkillData s) {
        if (s == null || s.damageType() != 1 || s.formula() == null || !"0".equals(s.formula().trim())) return false;
        boolean cast = switch (enemy) {
            case 549 -> s.id() == 949;
            case 560, 561 -> s.id() == 512;
            case 566 -> s.id() == 994;
            case 568 -> s.id() == 525;
            default -> false;
        };
        if (!cast || Moves.executes(s)) return false;
        for (var e : s.effects()) if (e.code() == 11 && e.value1() <= -.99 && e.value2() == 0) return true;
        return false;
    }

    /** In metres. These shapes never track the target after the first warning. */
    public static Moves.Plan plan(int enemy, SkillData s, double body, boolean selected) {
        if (!selected || !matches(enemy, s)) return null;
        return switch (s.id()) {
            case 512 -> new Moves.Plan(Shape.LINE, 9, 0, 1.6, false, false, true, false, true, true, 1);
            case 525 -> new Moves.Plan(Shape.SECTOR, body + 5.2, .58, 0, false, false, true, false, true, false, 1);
            case 949 -> new Moves.Plan(Shape.CIRCLE, 2.7, 0, 0, true, false, true, false, true, false, 1);
            case 994 -> new Moves.Plan(Shape.SECTOR, body + 5.5, 1.15, 0, false, false, true, false, true, false, 1);
            default -> throw new AssertionError();
        };
    }
}
