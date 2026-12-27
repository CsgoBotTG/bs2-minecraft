package dev.bs2mc.combat.progression;

import dev.bs2mc.data.SkillData;
import java.util.Collection;
import java.util.function.IntConsumer;
import java.util.function.IntToDoubleFunction;

/** Per target, for the current encounter. Timed parameter penalties are distinct from state IDs. */
public final class EnemyDebuffs {
    private static final int TURN = 40;
    private final byte[] ranks = new byte[8];
    private final long[] until = new long[8];

    public void clear() {
        java.util.Arrays.fill(ranks, (byte) 0);
        java.util.Arrays.fill(until, 0);
    }

    /** Scale a private copy of the enemy's current parameters. HP and MP are never changed. */
    public void scale(int[] current, long now) {
        for (int i = 2; i < 8; i++)
            if (until[i] > now) current[i] = (int) Math.round(current[i] * (1 - ranks[i] * .25));
    }

    /** Remove timed effects first. In particular, S841 dispels Dodge before testing its immunity. */
    public void receive(SkillData skill, long now, int enemy, java.util.function.Supplier<Collection<Integer>> states,
                        IntConsumer remove) {
        if (skill == null) return;
        dispel(skill, remove);
        lower(skill, now, stat -> EnemyRates.rate(enemy, stat, states.get()));
    }

    /** Only guaranteed removals listed on the skill. The caller protects event states and immortality. */
    static void dispel(SkillData skill, IntConsumer remove) {
        for (var e : skill.effects()) {
            int id = e.dataId();
            if (e.code() == 22 && e.value1() >= 1 && id > 1 && id != 7 && id != 8 && id != 10)
                remove.accept(id);
        }
    }

    void lower(SkillData skill, long now, IntToDoubleFunction rate) {
        for (var e : skill.effects()) {
            int i = e.dataId();
            if (e.code() != 32 || i < 2 || i >= 8 || e.value1() < 1) continue;
            // In this database every F12 is either zero (immune) or at least one.
            if (rate.applyAsDouble(i) < 1) continue;
            if (until[i] <= now) ranks[i] = 0;
            if (ranks[i] < 2) ranks[i]++;
            until[i] = Math.max(until[i], now + TURN * (long) e.value1());
        }
    }
}
