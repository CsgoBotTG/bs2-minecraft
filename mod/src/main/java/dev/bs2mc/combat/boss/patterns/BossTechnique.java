package dev.bs2mc.combat.boss.patterns;

import dev.bs2mc.combat.AttackZone;
import dev.bs2mc.combat.Moves;
import dev.bs2mc.data.SkillData;
import java.util.Set;
import java.util.function.IntFunction;

/** Scripts 113 and 195. An action was already selected by its original conditions.
 * Resolve its active variant only when committed. Apply its mark only after completion. */
public final class BossTechnique {
    private BossTechnique() {}

    public static boolean swordsman(int enemy) { return enemy == 25 || enemy == 217; }

    public static SkillData variant(int enemy, SkillData action, Set<Integer> states, IntFunction<SkillData> lookup) {
        int id = action.id();
        int state = 0;
        if (swordsman(enemy) && id == 350) {
            // Last matching state in the skill wins.
            if (states.contains(68)) return action;
            if (states.contains(67)) state = 67;
            else if (states.contains(66)) state = 66;
        } else if (enemy == 194 && (id == 596 || id == 597) && states.contains(127)) state = 127;
        if (state == 0) return action;
        int next = state == 66 ? 351 : state == 67 ? 352 : id + 2;
        if (action.note() == null || !action.note().contains("<ステート変化:" + next + "," + state + ">")) return action;
        SkillData s = lookup.apply(next);
        return s != null && s.id() == next && s.damageType() == 1 && s.scope() == 1
                && Moves.style(s) == Moves.Style.MELEE && !Moves.executes(s) ? s : action;
    }

    public static SkillData rider(int enemy, SkillData s, IntFunction<SkillData> lookup) {
        int id;
        if (swordsman(enemy) && s.id() >= 350 && s.id() <= 352) id = s.id() + 3;
        else if (enemy == 447 && s.id() == 672) id = 675;
        else return null;
        if (s.note() == null || !s.note().contains("<使用者効果 " + id + ">")) return null;
        var effect = lookup.apply(id);
        if (effect == null || effect.id() != id || effect.scope() != 11 || effect.damageType() != 0) return null;
        int mark = id == 675 ? 32 : id - 287;
        return effect.effects().stream().anyMatch(e -> e.code() == 21 && e.dataId() == mark && e.value1() == 1)
                ? effect : null;
    }

    /** E447's roar leads into a charge. Leave the flanks clear of the stun. */
    public static Moves.Plan warning(double body) {
        return new Moves.Plan(AttackZone.Shape.SECTOR, body + 6, 1.05, 0,
                false, false, true, true, false, false, 1);
    }
}
