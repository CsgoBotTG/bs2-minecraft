package dev.bs2mc.combat.boss.decision;

import dev.bs2mc.data.EnemyData.Action;
import java.util.List;
import java.util.Set;
import java.util.function.IntPredicate;

/** Conditions present in Enemies.rvdata2. Turn one is the first completed-action slot. */
public final class BossDecision {
    private BossDecision() {}

    public static boolean onTurn(Action action, int turn, Set<Integer> states) {
        int first = (int) action.param1(), period = (int) action.param2();
        return switch (action.conditionType()) {
            case 1 -> period == 0 ? turn == first : turn > 0 && turn >= first && (turn - first) % period == 0;
            case 4 -> states.contains(first);
            default -> true;
        };
    }

    /** Preserve duplicate entries: they have independent conditions and rating weights. */
    public static List<Action> pool(List<Action> actions, int turn, Set<Integer> states, double hp, IntPredicate switches) {
        var eligible = actions.stream().filter(a -> switch (a.conditionType()) {
            case 0, 1, 4 -> onTurn(a, turn, states);
            case 2 -> hp >= a.param1() && hp <= a.param2();
            case 6 -> switches.test((int) a.param1());
            default -> false;
        }).toList();
        int cutoff = eligible.stream().mapToInt(Action::rating).max().orElse(0) - 3;
        return eligible.stream().filter(a -> a.rating() > cutoff).toList();
    }

    public static boolean retain(List<Action> pool, int skill) {
        return pool.isEmpty() ? skill == 1 : pool.stream().anyMatch(a -> a.skillId() == skill);
    }
}
