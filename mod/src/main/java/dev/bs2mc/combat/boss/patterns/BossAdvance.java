package dev.bs2mc.combat.boss.patterns;

import dev.bs2mc.combat.BossMoves;
import dev.bs2mc.combat.Moves;
import dev.bs2mc.data.SkillData;

/** VR enemies.js chainNext. Half a metre between the attacks of a physical flurry.
 * Decide after the previous hit and before a fresh warning. Never extend the combo. */
public final class BossAdvance {
    private BossAdvance() {}

    public static boolean available(int enemy, SkillData s, Moves.Plan plan) {
        if (enemy == 184 || enemy == 185 || enemy == 268 || enemy == 269 || s == null || s.hitType() != 1)
            return false;
        return BossMoves.flurryLength(s, plan) > 1 && !DlcExecution.matches(enemy, s);
    }

    /** In metres. The target can break the series by moving outside its original reach. */
    public static double step(double distance, double body, double reach, double targetRadius) {
        if (distance > reach + targetRadius) return 0;
        return Math.clamp(distance - body - Math.max(1.2, targetRadius), 0, .5);
    }
}
