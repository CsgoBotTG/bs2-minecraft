package dev.bs2mc.combat.pressure;

import dev.bs2mc.data.EnemyData.Action;
import java.util.function.IntPredicate;

/** Reject invalid database rows before they can displace weaker, usable attacks by rating. */
public final class PatrolActions {
    private PatrolActions() {}

    public static boolean valid(Action action, IntPredicate skillExists, IntPredicate stateExists) {
        if (action.skillId() <= 0 || !skillExists.test(action.skillId())) return false;
        double a = action.param1(), b = action.param2();
        return switch (action.conditionType()) {
            case 0 -> true;
            case 1 -> a >= 0 && b >= 0 && (a > 0 || b > 0);
            case 2 -> a >= 0 && a <= b && b <= 1;
            case 4 -> a > 0 && stateExists.test((int) a);
            case 6 -> a > 0;
            default -> false;
        };
    }
}
