package dev.bs2mc.combat.pressure;

import dev.bs2mc.combat.AttackZone;
import dev.bs2mc.combat.BossMoves;
import dev.bs2mc.combat.Moves;
import dev.bs2mc.data.SkillData;

/** A single-target sure thrust is a purple lane. The player can step aside or block but cannot iframe through it. */
public final class PatrolThrust {
    private PatrolThrust() {}

    public static Moves.Plan plan(SkillData skill, Moves.Style style, boolean boss, double body, Moves.Plan base) {
        if (boss || base == null || !base.certain() || base.shape() != AttackZone.Shape.CIRCLE
                || skill.scope() != 1 || style != Moves.Style.MELEE || Moves.executes(skill)) return base;
        var family = BossMoves.family(skill);
        if (family != BossMoves.Family.THRUST && family != BossMoves.Family.GRAB) return base;
        // The boss versions reach far across an arena. Patrols keep a melee reach and the boss lane width.
        boolean spear = family == BossMoves.Family.THRUST;
        return new Moves.Plan(AttackZone.Shape.LINE, body + (spear ? 3.6 : 2.7), 0, spear ? 1.3 : 1.5,
                false, false, true, base.blockable(), base.heavy(), true, base.hits());
    }
}
