package dev.bs2mc.combat.boss.patterns;

import dev.bs2mc.combat.Moves;
import dev.bs2mc.data.SkillData;
import java.util.function.BiPredicate;
import java.util.random.RandomGenerator;

/** VR combat/areas.js buff release and bossacts.js blink. No attack or invulnerability here. */
public final class BossStep {
    private BossStep() {}

    /** Only active, self-directed buffs from bs2ids.js blink. S830 carries a death state.
     * Keep forced actions and the opening story fights in their original positions. */
    public static boolean available(int enemy, SkillData s, boolean selected) {
        if (!selected || s == null || s.scope() != 11 || Moves.style(s) != Moves.Style.BUFF || Moves.executes(s))
            return false;
        if (enemy == 184 || enemy == 185 || enemy == 268 || enemy == 269) return false;
        return switch (s.id()) {
            case 12, 87, 107, 234, 526, 530, 648, 690 -> true;
            default -> false;
        };
    }

    public record Spot(double x, double z) {}

    /** World coordinates, target yaw in radians from +X. Reject blocked placements, never force one. */
    public static Spot find(double tx, double tz, double yaw, double radius, double metre,
                            RandomGenerator random, BiPredicate<Double, Double> clear) {
        for (int i = 0; i < 14; i++) {
            double angle = yaw + Math.PI * (.5 + random.nextDouble());
            double d = radius + (2.2 + 1.2 * random.nextDouble()) * metre;
            double x = tx + Math.cos(angle) * d, z = tz + Math.sin(angle) * d;
            if (clear.test(x, z)) return new Spot(x, z);
        }
        return null;
    }
}
