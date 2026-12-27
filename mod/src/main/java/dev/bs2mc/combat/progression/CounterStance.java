package dev.bs2mc.combat.progression;

import dev.bs2mc.combat.AttackZone;
import dev.bs2mc.combat.Moves;
import dev.bs2mc.data.Bs2Game;
import dev.bs2mc.data.SkillData;
import dev.bs2mc.data.StateData;
import java.util.Collection;
import java.util.function.IntFunction;

/** Script 173. A reaction after damage, never a replacement for a scheduled action. */
public final class CounterStance {
    private CounterStance() {}

    /** Keep guard reactions from starving the regular turn and its troop events. */
    public static final class Window {
        private long ready;
        private boolean answered;
        public boolean available(long now) { return !answered && now >= ready; }
        public void spend(long now) { answered = true; ready = now + 18; }
        public void nextAction() { answered = false; }
        public void reset() { answered = false; ready = 0; }
    }

    public static boolean physical(SkillData hit) {
        if (hit == null) return false;
        String note = hit.note() == null ? "" : hit.note();
        return !note.contains("<反撃不可>") && (hit.hitType() == 1 || note.contains("<反撃可能>"));
    }

    public static int response(int enemy, Collection<Integer> states, double roll) {
        return response(EnemyRates.counter(enemy), states, Bs2Game::state, roll);
    }

    static int response(double chance, Collection<Integer> states, IntFunction<StateData> lookup, double roll) {
        int skill = 1;
        for (int id : states) {
            var state = lookup.apply(id);
            if (state == null) continue;
            for (var f : state.features())
                if (f.code() == 22 && f.dataId() == 6) chance += f.value();
            // State notes in States.rvdata2, highest counter skill wins. S305 is an execution.
            skill = Math.max(skill, switch (id) {
                case 151 -> 762;
                case 166 -> 820;
                case 171 -> 512;
                case 202 -> 939;
                case 251 -> 305;
                case 252 -> 174;
                default -> 1;
            });
        }
        return roll < chance ? skill : 0;
    }

    public static Moves.Plan plan(boolean boss, double body, boolean execution) {
        var cone = new Moves.Plan(AttackZone.Shape.SECTOR, body + (boss ? 4.5 : 3.2), .45, 0,
                false, false, false, true, false, false, 1);
        return execution ? cone.asExecution() : cone;
    }
}
