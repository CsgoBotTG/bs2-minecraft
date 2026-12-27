package dev.bs2mc.combat.pressure;

import dev.bs2mc.combat.AttackZone;
import dev.bs2mc.combat.Moves;
import dev.bs2mc.data.SkillData;

/** VR areas.js fires the projectiles of one cast down its original line, 180 ms apart. */
public final class PatrolVolley {
    private PatrolVolley() {}

    public static boolean eligible(SkillData skill, Moves.Plan plan) {
        return skill != null && skill.damageType() == 1 && Moves.style(skill) == Moves.Style.PROJECTILE
                && plan != null && plan.shape() == AttackZone.Shape.LINE && plan.shot()
                && plan.hits() > 1 && !plan.certain() && !plan.heavy() && !Moves.executes(skill);
    }

    /** Round elapsed time rather than each interval. The fourth shot leaves at +11 ticks. */
    public static int offset(int shot) {
        return (shot * 18 + 2) / 5;
    }
}
