package dev.bs2mc.entity;

import dev.bs2mc.data.StateData;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;

/** VR combat/spells.js: enemy turns last two seconds. Action states have a separate timeout. */
final class EnemyAfflictions {
    private static final int TURN = 40;
    private final Map<Integer, StateData> states = new HashMap<>();
    private final Map<Integer, Integer> actions = new HashMap<>();
    private final Map<Integer, Long> expires = new HashMap<>();
    private long nextSlip;

    void apply(StateData state, int turns, long now) {
        if (states.isEmpty()) nextSlip = now + TURN;
        states.put(state.id(), state);
        if (state.autoRemoval() == 1) {
            actions.put(state.id(), turns);
            expires.put(state.id(), now + Math.max(400, turns * 120L));
        } else {
            expires.put(state.id(), now + (state.autoRemoval() == 0 ? 8 : turns) * TURN);
        }
    }

    void endAction() {
        actions.replaceAll((id, left) -> left - 1);
        actions.entrySet().removeIf(entry -> {
            if (entry.getValue() > 0) return false;
            states.remove(entry.getKey());
            expires.remove(entry.getKey());
            return true;
        });
    }

    Set<Integer> ids() { return states.keySet(); }

    void clear() {
        states.clear();
        expires.clear();
        actions.clear();
    }

    int tick(long now, double maxHp) {
        if (states.isEmpty()) return 0;
        expires.entrySet().removeIf(entry -> {
            if (entry.getValue() > now) return false;
            states.remove(entry.getKey());
            actions.remove(entry.getKey());
            return true;
        });
        if (now < nextSlip) return 0;
        nextSlip = now + TURN;
        double regen = 0;
        for (StateData state : states.values()) regen += state.hpRegen();
        return regen < 0 ? Math.max(1, (int) Math.floor(-regen * maxHp)) : 0;
    }
}
