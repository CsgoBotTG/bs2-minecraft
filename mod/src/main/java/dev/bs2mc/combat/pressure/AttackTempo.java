package dev.bs2mc.combat.pressure;

import java.util.List;

/** Optional experiment for ordinary enemies. Use server ticks, before publishing the telegraph. */
public final class AttackTempo {
    private AttackTempo() {}

    /** A committed impact, including a shot in flight. The caller omits cancelled blows and the attacker's own chain. */
    public record Contact(int target, long tick) {}

    /**
     * Earliest free impact at or after the proposed tick. Existing attacks retain their advertised timing.
     * A shot and a lob in EnemyCombatGoal land at windupEnd, regardless of when their particles start.
     * Pass a zero gap to replay the original timing.
     */
    public static long impact(long proposed, int target, List<Contact> occupied, int gapTicks) {
        if (gapTicks <= 0) return proposed;
        long candidate = proposed;
        for (long tick : occupied.stream().filter(c -> c.target() == target).mapToLong(Contact::tick).sorted().toArray()) {
            if (candidate <= tick - gapTicks) break;
            candidate = Math.max(candidate, tick + gapTicks);
        }
        return candidate;
    }
}
