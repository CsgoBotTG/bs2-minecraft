package dev.bs2mc.combat.pressure;

import dev.bs2mc.combat.AttackZone;
import dev.bs2mc.combat.Moves;
import dev.bs2mc.data.SkillData;

/** One physical multi-hit attack gets one warning per swing. Never add a random combo on top of its hit count. */
public final class PatrolSeries {
    private PatrolSeries() {}

    public static int swings(SkillData skill, Moves.Plan plan) {
        if (skill == null || plan == null || plan.hits() < 2 || plan.shape() != AttackZone.Shape.SECTOR
                || !plan.blockable() || plan.heavy() || plan.certain() || Moves.executes(skill)
                || skill.hitType() != 1 || (skill.damageType() != 1 && skill.damageType() != 5)) return 0;
        return plan.hits();
    }

    /** Random enemy scopes 4–6 spread successive strikes. A repeated single-target skill stays on its victim. */
    public static boolean spread(SkillData skill) {
        return skill.scope() >= 4 && skill.scope() <= 6;
    }

    /** Round robin through eligible players in stable entity order. */
    public static int next(int previous, int[] eligible) {
        int first = Integer.MAX_VALUE, after = Integer.MAX_VALUE;
        for (int id : eligible) {
            first = Math.min(first, id);
            if (id > previous) after = Math.min(after, id);
        }
        return after == Integer.MAX_VALUE ? first : after;
    }
}
