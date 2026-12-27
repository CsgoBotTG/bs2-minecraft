package dev.bs2mc.combat.boss.patterns;

import dev.bs2mc.combat.AttackZone;
import dev.bs2mc.combat.BossMoves;
import dev.bs2mc.combat.BossMoves.Part;
import dev.bs2mc.combat.BossMoves.Plan;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BiPredicate;

/** T606, bossmoves.js blinkSpot and blinkStepPlan. Lock the warning for all three
 * steps up front, preserving the shared limit on contacts and the player's escape lane. */
public final class BlinkStrike {
    private BlinkStrike() {}

    public static Plan arrange(Plan base, int skill, int phase, double body, double tx, double tz,
                               BiPredicate<Double, Double> clear) {
        if (base.motion() != BossMoves.Motion.BLINK || base.parts().isEmpty()) return base;
        boolean lance = skill == 939;
        if (!lance && skill != 947 && skill != 953) return base;
        var parts = new ArrayList<Part>(3);
        double quarter = Math.PI / 2;
        long first = Math.round(base.parts().getFirst().zone().aim() / quarter);
        int turn = phase > 0 ? -1 : 1;
        for (int i = 0; i < 4 && parts.size() < 3; i++) {
            double angle = (first + turn * i) * quarter;
            for (double d = 4.2; d >= 3.2; d -= .5) {
                double x = tx - d * Math.cos(angle), z = tz - d * Math.sin(angle);
                if (!clear.test(x, z)) continue;
                var zone = lance ? AttackZone.line(x, z, angle, d + 18, 1.1)
                        : AttackZone.sector(x, z, angle, body + 4.6, 1.25);
                parts.add(new Part(zone, (lance ? 1.0 : 1.3) * parts.size()));
                break;
            }
        }
        return new Plan(base.family(), List.copyOf(parts), Math.max(base.windup(), lance ? 1.45 : 2),
                !lance || base.heavy(), base.blockable(), base.certain(), base.cap(), base.motion());
    }
}
