package dev.bs2mc.combat.boss.patterns;

import dev.bs2mc.combat.AttackZone;
import dev.bs2mc.combat.BossMoves.Family;
import dev.bs2mc.combat.BossMoves.Part;
import dev.bs2mc.combat.BossMoves.Plan;
import dev.bs2mc.combat.BossMoves.Run;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BiPredicate;

/** The VR star rotates and volleys travel. Minecraft locks the footprints at commit time.
 * Keep a standing player from waiting out the whole cast in a random gap, but only when
 * one sidestep actually leads to safety. Never move a live warning. Coordinates in metres. */
public final class BossAim {
    private BossAim() {}

    public static Plan align(Plan p, int phase, double ex, double ez, double tx, double tz, double body,
                             Run run, BiPredicate<Double, Double> walkable) {
        Family f = p.family();
        boolean grid = f == Family.LATTICE && phase == 0;
        if (!grid && f != Family.STAR_SPIN && f != Family.VOLLEY) return p;
        if (p.parts().size() < 2 || covered(p.parts(), tx, tz, body)) return p;
        double aim = Math.atan2(tz - ez, tx - ex);
        var parts = new ArrayList<>(p.parts());
        if (grid) {
            // Shift the first parallel set as a unit. Retain the random cross lanes and the gaps.
            double dx = -Math.sin(aim), dz = Math.cos(aim), shift = Double.POSITIVE_INFINITY;
            for (var part : parts) if (part.at() == 0) {
                AttackZone z = part.zone();
                double offset = (tx - z.x()) * dx + (tz - z.z()) * dz;
                if (Math.abs(offset) < Math.abs(shift)) shift = offset;
            }
            if (!Double.isFinite(shift)) return p;
            for (int i = 0; i < parts.size(); i++) {
                var part = parts.get(i);
                if (part.at() != 0) continue;
                AttackZone z = part.zone();
                parts.set(i, new Part(AttackZone.line(z.x() + shift * dx, z.z() + shift * dz,
                        z.aim(), z.radius(), z.width()), part.at()));
            }
        } else if (f == Family.STAR_SPIN) {
            // Preserve the order and equal spacing, including the two opposing rays of S728.
            double turn = aim - parts.getFirst().zone().aim();
            for (int i = 0; i < parts.size(); i++) {
                var part = parts.get(i);
                AttackZone z = part.zone();
                double a = z.aim() + turn;
                parts.set(i, new Part(AttackZone.line(ex, ez, a, run.clear(a, z.radius()), z.width()), part.at()));
            }
        } else {
            // The four-shot fan has no centre shot. Keep both outside shots intact.
            if (parts.size() != 4) return p;
            int closest = 0;
            for (int i = 1; i < parts.size(); i++)
                if (Math.abs(AttackZone.angleDiff(parts.get(i).zone().aim(), aim))
                        < Math.abs(AttackZone.angleDiff(parts.get(closest).zone().aim(), aim))) closest = i;
            Part old = parts.get(closest);
            parts.set(closest, new Part(AttackZone.line(ex, ez, aim, run.clear(aim, 18), old.zone().width()), old.at()));
        }
        if (!covered(parts, tx, tz, body)) return p;
        for (int sign : new int[]{1, -1}) {
            double dx = -Math.sin(aim) * sign, dz = Math.cos(aim) * sign;
            for (int step = 1; step <= 6; step++) {
                double x = tx + step * .25 * dx, z = tz + step * .25 * dz;
                if (!walkable.test(x, z)) break;
                if (step == 6 && !covered(parts, x, z, body + .1))
                    return new Plan(f, List.copyOf(parts), p.windup(), p.heavy(), p.blockable(), p.certain(), p.cap(), p.motion());
            }
        }
        return p;
    }

    private static boolean covered(List<Part> parts, double x, double z, double r) {
        for (var part : parts) if (part.zone().contains(x, z, r)) return true;
        return false;
    }
}
