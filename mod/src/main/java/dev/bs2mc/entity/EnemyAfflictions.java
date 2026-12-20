package dev.bs2mc.entity;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.bs2mc.data.StateData;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.IntFunction;

/** VR combat/spells.js: enemy turns last two seconds. Action states have a separate timeout. */
public final class EnemyAfflictions {
    EnemyAfflictions() {}

    public record Effect(int id, int actions, long expires) {
        static final Codec<Effect> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.INT.fieldOf("id").forGetter(Effect::id),
                Codec.INT.fieldOf("actions").forGetter(Effect::actions),
                Codec.LONG.fieldOf("expires").forGetter(Effect::expires)
        ).apply(i, Effect::new));
    }

    /** Game ticks persist across server restarts. Never re-roll duration or replay missed hits. */
    public record Saved(long nextSlip, List<Effect> effects) {
        public static final Saved EMPTY = new Saved(0, List.of());
        public static final Codec<Saved> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.LONG.fieldOf("next_slip").forGetter(Saved::nextSlip),
                Effect.CODEC.listOf().fieldOf("effects").forGetter(Saved::effects)
        ).apply(i, Saved::new));
    }

    private static final int TURN = 40;
    private final Map<Integer, StateData> states = new HashMap<>();
    private final Map<Integer, Integer> actions = new HashMap<>();
    private final Map<Integer, Long> expires = new HashMap<>();
    private long nextSlip;

    Saved save() {
        if (states.isEmpty()) return Saved.EMPTY;
        return new Saved(nextSlip, states.keySet().stream().sorted()
                .map(id -> new Effect(id, actions.getOrDefault(id, 0), expires.get(id))).toList());
    }

    void restore(Saved saved, long now, IntFunction<StateData> lookup) {
        clear();
        for (var effect : saved.effects()) {
            if (effect.expires() <= now) continue;
            StateData state = lookup.apply(effect.id());
            if (state == null || state.id() <= 1 || state.id() == 7 || state.id() == 8) continue;
            if (state.autoRemoval() == 1 && state.restriction() < 4) {
                if (effect.actions() <= 0) continue;
                actions.put(state.id(), effect.actions());
            }
            states.put(state.id(), state);
            expires.put(state.id(), effect.expires());
        }
        nextSlip = Math.clamp(saved.nextSlip(), now, now + TURN);
    }

    void apply(StateData state, int turns, long now) {
        if (states.isEmpty()) nextSlip = now + TURN;
        states.put(state.id(), state);
        if (state.autoRemoval() == 1 && state.restriction() < 4) {
            actions.put(state.id(), turns);
            expires.put(state.id(), now + Math.max(400, turns * 120L));
        } else {
            expires.put(state.id(), now + (state.autoRemoval() == 0 ? 8 : turns) * TURN);
        }
    }

    // Sleep and stun have a timer even on action-based states. A sleeper cannot finish a turn.
    boolean restricted() {
        for (var state : states.values()) if (state.restriction() >= 4) return true;
        return false;
    }

    boolean onDamage(java.util.function.IntSupplier percent) {
        if (states.isEmpty()) return false;
        return states.values().removeIf(state -> {
            if (!state.removeByDamage() || percent.getAsInt() >= state.chanceByDamage()) return false;
            actions.remove(state.id());
            expires.remove(state.id());
            return true;
        });
    }

    boolean endAction() {
        if (actions.isEmpty()) return false;
        actions.replaceAll((id, left) -> left - 1);
        actions.entrySet().removeIf(entry -> {
            if (entry.getValue() > 0) return false;
            states.remove(entry.getKey());
            expires.remove(entry.getKey());
            return true;
        });
        return true;
    }

    boolean remove(int id) {
        expires.remove(id);
        actions.remove(id);
        return states.remove(id) != null;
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
