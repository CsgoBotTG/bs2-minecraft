package dev.bs2mc.combat.pressure;

import java.util.HashMap;
import java.util.Map;

/** Last resolved contact per victim of one attacker, including a bystander inside the area. */
public final class RecentContacts {
    private final Map<Integer, Long> last = new HashMap<>();

    public void record(int target, long now, int gap) {
        last.values().removeIf(t -> t > now || now - t >= gap);
        last.put(target, now);
    }

    /** An impact that ended on the previous tick is no longer in WINDUP, but still limits a short follow-up. */
    public long earliest(int target, long proposed, int gap) {
        Long tick = last.get(target);
        return tick == null || tick > proposed || gap <= 0 ? proposed : Math.max(proposed, tick + gap);
    }
}
