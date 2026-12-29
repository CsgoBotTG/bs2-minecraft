package dev.bs2mc.combat.boss.patterns;

import dev.bs2mc.combat.AttackZone;
import dev.bs2mc.combat.BossMoves;
import dev.bs2mc.combat.Moves;
import dev.bs2mc.data.SkillData;
import java.util.ArrayList;
import java.util.List;

/** Separate contact times for repeated close attacks. Sure hits still pierce dodge frames. */
public final class BossCadence {
    private BossCadence() {}

    public static Moves.Plan melee(SkillData skill, Moves.Plan original, double body) {
        if (original == null || !original.certain() || original.onTarget() || skill.scope() != 1
                || original.shape() != AttackZone.Shape.CIRCLE || Moves.style(skill) != Moves.Style.MELEE
                || (skill.damageType() != 1 && skill.damageType() != 5) || skill.formula() == null
                || !skill.formula().contains("a.atk")) return original;
        // Single-target claws, bites and weapon blows have a facing. Global spells retain their circles.
        return new Moves.Plan(AttackZone.Shape.SECTOR, body + 4.5, original.hits() > 1 ? .84 : 1.12, 0,
                false, false, true, original.blockable(), original.heavy(), false, original.hits());
    }

    public static boolean series(Moves.Plan p) {
        return p != null && p.shape() == AttackZone.Shape.SECTOR && p.certain() && !p.heavy() && p.hits() > 1;
    }

    /** Dinah's sixth turn, VR bossacts.js flurry: two heavy sectors, one contact per warning. */
    public static boolean series(int enemy, SkillData skill, Moves.Plan p) {
        return series(p) || (enemy == 268 || enemy == 269) && skill != null && skill.id() == 522
                && p != null && p.shape() == AttackZone.Shape.SECTOR && p.heavy() && !p.certain() && p.hits() == 2;
    }

    /** Each turn of the whirlwind is a separate chance to leave or guard. */
    public static BossMoves.Plan spins(BossMoves.Plan plan) {
        if (plan.family() != BossMoves.Family.SPIN || plan.parts().size() != 1 || plan.cap() <= 1) return plan;
        var parts = new ArrayList<BossMoves.Part>();
        for (int i = 0; i < plan.cap(); ++i) parts.add(new BossMoves.Part(plan.parts().getFirst().zone(), .85 * i));
        return new BossMoves.Plan(plan.family(), List.copyOf(parts), Math.max(1, plan.windup()), plan.heavy(),
                plan.blockable(), plan.certain(), plan.cap(), plan.motion());
    }
}
