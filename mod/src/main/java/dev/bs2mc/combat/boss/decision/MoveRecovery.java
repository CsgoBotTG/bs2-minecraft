package dev.bs2mc.combat.boss.decision;

import dev.bs2mc.combat.BossMoves.Family;
import dev.bs2mc.combat.Moves;
import dev.bs2mc.data.SkillData;

/** Never compress an announced series into a single ordinary hit while special moves cool down. */
public final class MoveRecovery {
    private MoveRecovery() {}

    public static boolean preserve(Family family, SkillData skill) {
        if (family == null || skill == null) return false;
        if (Moves.executes(skill) || Moves.hits(skill) > 1 || skill.hitType() == 0) return true;
        return switch (family) {
            case SPIN, STAR_SPIN, BLINK_CHAIN, CHESS, STRIPES, LATTICE, EXECUTE -> true;
            default -> false;
        };
    }
}
