package dev.bs2mc.combat.pressure;

import dev.bs2mc.combat.boss.decision.BossDecision;
import dev.bs2mc.data.EnemyData.Action;
import dev.bs2mc.data.SkillData;
import java.util.List;
import java.util.Set;
import java.util.function.IntPredicate;

/** S372. One bottle per live encounter. Its normal rating and stricter HP conditions still apply. */
public final class EnemyFlask {
    private EnemyFlask() {}
    public static final int ID = 372;

    public static List<Action> pool(List<Action> actions, int turn, Set<Integer> states, double hp,
                                    IntPredicate switches, boolean spent) {
        var choices = BossDecision.pool(actions, turn, states, hp, switches);
        if (choices.stream().noneMatch(a -> a.skillId() == ID)) return choices;
        if (!spent && hp <= .5 && choices.stream().anyMatch(a -> a.skillId() != ID)) return choices;
        // Recalculate ratings so a discarded high-priority bottle cannot hide a normal attack.
        return BossDecision.pool(actions.stream().filter(a -> a.skillId() != ID).toList(), turn, states, hp, switches);
    }

    public static double recovery(SkillData skill, double maxHp) {
        if (skill.id() != ID) return 0;
        for (var effect : skill.effects()) if (effect.code() == 11)
            return Math.max(0, maxHp * effect.value1() + effect.value2());
        return 0;
    }
}
