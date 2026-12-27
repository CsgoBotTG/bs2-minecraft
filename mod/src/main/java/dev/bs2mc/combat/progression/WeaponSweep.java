package dev.bs2mc.combat.progression;

import dev.bs2mc.data.SkillData;
import java.util.Map;
import java.util.WeakHashMap;

/** The VR iron ball reaches nearby bodies once around the initial target. */
public final class WeaponSweep<T> {
    public static final double RANGE = 2.6;
    private final Map<T, Long> swung = new WeakHashMap<>();

    /** Only the first successful melee contact may originate a wave, including in vanilla sweep attacks. */
    public boolean begin(T player, long tick, SkillData landed) {
        Long previous = swung.put(player, tick);
        return (previous == null || previous != tick) && landed != null && landed.scope() == 2
                && (landed.id() == 131 || landed.id() == 967);
    }

    public static boolean reaches(double distanceSquared, double width) {
        double limit = RANGE + width * .5;
        return distanceSquared >= 0 && distanceSquared <= limit * limit;
    }
}
