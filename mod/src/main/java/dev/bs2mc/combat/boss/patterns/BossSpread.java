package dev.bs2mc.combat.boss.patterns;

import dev.bs2mc.combat.AttackZone;
import dev.bs2mc.combat.BossMoves;
import dev.bs2mc.combat.BossMoves.Part;
import dev.bs2mc.combat.BossMoves.Plan;
import dev.bs2mc.combat.Moves;
import dev.bs2mc.data.SkillData;
import java.util.ArrayList;
import java.util.List;

/** Share an existing rain or field among party members. Decide only at cast start. */
public final class BossSpread {
    private BossSpread() {}

    public record Spot(double x, double z) {}

    /** Scope 2 = all opponents, 4..6 = two through four random opponents. Repeats
     * do not buy more targets. Leave actor-specific choreography and dice alone. */
    public static int targets(Plan plan, SkillData s) {
        if ((plan.family() != BossMoves.Family.RAIN && plan.family() != BossMoves.Family.FIELD)
                || BossMoves.family(s) != plan.family() || TheaterMoves.diceFace(s.id()) != 0
                || Moves.executes(s) || plan.parts().size() < 2) return 1;
        return switch (s.scope()) {
            case 2 -> plan.parts().size();
            case 4, 5, 6 -> Math.min(s.scope() - 2, plan.parts().size());
            default -> 1;
        };
    }

    /** FIELD may open from outside in, so protect the primary mark by location, not index.
     * Move only the nearest spare disc, and only if that leaves a gap between its rim
     * and all other discs. No change to wave times, per-player cap or defence. */
    public static Plan place(Plan plan, int limit, double tx, double tz, List<Spot> others) {
        if (limit <= 1 || others.isEmpty()) return plan;
        var parts = new ArrayList<>(plan.parts());
        boolean[] fixed = new boolean[parts.size()];
        int assigned = 0;
        for (int i = 0; i < parts.size(); i++) {
            AttackZone z = parts.get(i).zone();
            if (z.shape() != AttackZone.Shape.CIRCLE) return plan;
            if (Math.hypot(z.x() - tx, z.z() - tz) < 1e-6) {
                fixed[i] = true;
                assigned++;
            }
        }
        if (assigned != 1) return plan;
        for (Spot spot : others) {
            if (assigned >= limit) break;
            int nearest = -1;
            double best = Double.POSITIVE_INFINITY;
            for (int i = 0; i < parts.size(); i++) {
                if (fixed[i]) continue;
                AttackZone z = parts.get(i).zone();
                double distance = Math.hypot(spot.x - z.x(), spot.z - z.z());
                if (distance < best) {
                    nearest = i;
                    best = distance;
                }
            }
            if (nearest < 0) break;
            Part old = parts.get(nearest);
            double radius = old.zone().radius();
            boolean clear = true;
            for (int i = 0; i < parts.size(); i++) {
                if (i == nearest) continue;
                AttackZone z = parts.get(i).zone();
                if (Math.hypot(spot.x - z.x(), spot.z - z.z()) < radius + z.radius() + .8) {
                    clear = false;
                    break;
                }
            }
            if (!clear) continue;
            parts.set(nearest, new Part(AttackZone.circle(spot.x, spot.z, radius), old.at()));
            fixed[nearest] = true;
            assigned++;
        }
        if (assigned == 1) return plan;
        return new Plan(plan.family(), List.copyOf(parts), plan.windup(), plan.heavy(), plan.blockable(),
                plan.certain(), plan.cap(), plan.motion());
    }
}
