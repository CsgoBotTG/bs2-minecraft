package dev.bs2mc.combat.boss.patterns;

import dev.bs2mc.combat.AttackZone;
import dev.bs2mc.combat.BossMoves.Family;
import dev.bs2mc.combat.BossMoves.Part;
import dev.bs2mc.combat.BossMoves.Plan;
import dev.bs2mc.combat.BossMoves.Run;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BiPredicate;

/** Later versions of the same move. Each beat is a separate fixed warning sent at commit time.
 * Use the original skill, guard flags and shared victim limit for the whole sequence. */
public final class PhasePatterns {
    private PhasePatterns() {}

    public static Plan arrange(Plan base, int phase, int skill, double ex, double ez, double tx, double tz,
                               Run run, BiPredicate<Double, Double> walkable) {
        List<Part> parts = new ArrayList<>();
        AttackZone z = base.parts().getFirst().zone();
        double aim = Math.atan2(tz - ez, tx - ex);
        int side = ((skill + phase) & 1) == 0 ? 1 : -1;
        int cap = base.cap();
        switch (base.family()) {
            case SWEEP -> {
                // bossacts.js sweeps from one shoulder to the other. Cross the spent side after the flash.
                double half = z.half() / 2;
                parts.add(new Part(AttackZone.sector(ex, ez, aim + side * half, z.radius(), half), 0));
                parts.add(new Part(AttackZone.sector(ex, ez, aim - side * half, z.radius(), half), .8));
            }
            case BREATH -> {
                // The jet splits. Dodge sideways, then step back into the extinguished centre.
                double half = z.half() / 3;
                parts.add(new Part(AttackZone.sector(ex, ez, aim, z.radius(), half), 0));
                for (int sign : new int[]{-1, 1})
                    parts.add(new Part(AttackZone.sector(ex, ez, aim + sign * 2 * half, z.radius(), half), .85));
            }
            case THRUST -> {
                // Double thrust. The short return covers one flank, never both escape directions.
                double angle = aim + side * .48;
                double length = run.clear(angle, z.radius() * .75);
                if (length <= z.width()) return base;
                parts.add(new Part(z, 0));
                parts.add(new Part(AttackZone.line(ex, ez, angle, length, z.width()), .8));
            }
            case GRAB -> {
                // A hook sweeps back close to the body. Backstep or move around the caster.
                if (z.radius() <= z.width()) return base;
                parts.add(new Part(z, 0));
                parts.add(new Part(AttackZone.sector(ex, ez, aim + side * .65, z.radius() * .45, .8), .95));
            }
            case RAIN -> {
                // March around the marked spot, leaving the retreat lane directly away from the boss clear.
                parts.add(new Part(z, 0));
                int n = base.parts().size();
                for (int i = 1; i < n; i++) {
                    double angle = aim + side * i * 2 * Math.PI / n;
                    double x = tx + Math.cos(angle) * z.radius() * 1.8;
                    double centreZ = tz + Math.sin(angle) * z.radius() * 1.8;
                    if (walkable.test(x, centreZ)) parts.add(new Part(AttackZone.circle(x, centreZ, z.radius()), .6 * parts.size()));
                }
                if (parts.size() < 2) return base;
            }
            case VOLLEY -> {
                // Alternate the outer lanes and close on the centre. Keep each wall-clipped length.
                int lo = 0, hi = base.parts().size() - 1;
                while (lo <= hi) {
                    parts.add(new Part(base.parts().get(side > 0 ? hi-- : lo++).zone(), .6 * parts.size()));
                    side = -side;
                }
            }
            case STAR_SPIN -> {
                // Two fixed sets of spokes stand in for VR's rotating star. Only one contact per player,
                // just like the original single simultaneous wave irrespective of the spell's repeat count.
                int n = base.parts().size();
                if (n < 4) return base;
                for (int i = 0; i < n; i++) {
                    double angle = aim + side * i * 2 * Math.PI / n;
                    parts.add(new Part(AttackZone.line(ex, ez, angle, z.radius(), z.width()), i % 2 == 0 ? 0 : .9));
                }
                cap = 1;
            }
            case NOVA, QUAKE -> {
                // VR's ring leaves room to move in. For a quake the centre lands first; run back
                // toward the caster as the wave spreads. Eight tangent bands stay within the old disc.
                double inner = z.radius() * .45;
                boolean centre = base.family() == Family.QUAKE
                        || Math.hypot(tx - ex, tz - ez) < inner;
                if (centre) parts.add(new Part(AttackZone.circle(ex, ez, inner), 0));
                double halfLength = z.radius() * Math.sin(Math.PI / 8);
                double width = z.radius() * Math.cos(Math.PI / 8) - inner;
                for (int i = 0; i < 8; i++) {
                    double a = aim + (i + .5) * Math.PI / 4;
                    double c = Math.cos(a), s = Math.sin(a);
                    double x = ex + (inner + width / 2) * c + halfLength * s;
                    double y = ez + (inner + width / 2) * s - halfLength * c;
                    parts.add(new Part(AttackZone.line(x, y, a + Math.PI / 2, 2 * halfLength, width),
                            centre ? 1.05 : 0));
                }
            }
            case FAR_ORB -> {
                // The orb splits on impact. Escape along the approach axis to avoid both fragments.
                parts.add(new Part(AttackZone.circle(tx, tz, z.radius() * .7), 0));
                for (int sign : new int[]{-1, 1}) {
                    double offset = sign * z.radius() * .85;
                    double x = tx - Math.sin(aim) * offset, y = tz + Math.cos(aim) * offset;
                    if (walkable.test(x, y)) parts.add(new Part(AttackZone.circle(x, y, z.radius() * .5), .95));
                }
                if (parts.size() == 1) return base;
            }
            case CROSS -> {
                // Stagger the spokes of the cross, pentagram or hexagram around the locked target.
                int n = base.parts().size();
                for (int i = 0; i < n; i++) {
                    double angle = aim + side * i * 2 * Math.PI / n;
                    parts.add(new Part(AttackZone.line(tx, tz, angle, z.radius(), z.width()), i % 2 == 0 ? 0 : .85));
                }
            }
            case BLINK_CHAIN -> {
                // Never roll the same lane three times. Linda's lance cuts narrow, longer chords,
                // her sanction crosses diagonally. The server clips each lane against the arena.
                boolean lance = skill == 939;
                boolean sanction = skill == 947 || skill == 953;
                for (int i = 0; i < 3; i++) {
                    double a = aim + side * (sanction ? i - 1 : i) * Math.PI / (sanction ? 4 : 3);
                    double from = 4;
                    while (from >= 2 && !walkable.test(tx - Math.cos(a) * from, tz - Math.sin(a) * from)) from -= .5;
                    if (from < 2) continue;
                    double x = tx - Math.cos(a) * from, y = tz - Math.sin(a) * from;
                    parts.add(new Part(AttackZone.line(x, y, a, from + (lance ? 8 : 6), lance ? 1.1 : z.width()),
                            .9 * parts.size()));
                }
                if (parts.isEmpty()) return base;
            }
            case LATTICE -> {
                // Mark the player's lane first. Choose the orientation with a walkable sidestep;
                // the second set of beams straddles that escape instead of cutting it off.
                double normal = aim + Math.PI / 2 + (skill == 942 ? Math.PI / 4 : 0);
                int turn = 0;
                while (turn < 8 && !stepClear(tx, tz, normal + turn * Math.PI / 4, walkable)) turn++;
                boolean enclosed = turn == 8;
                normal += turn * Math.PI / 4;
                for (int pass = 0; pass < 2; pass++) {
                    double a = normal + pass * Math.PI / 2;
                    int count = pass == 0 && !enclosed ? 3 : 4;
                    for (int i = 0; i < count; i++) {
                        double offset = (i - (count - 1) * .5) * 4.2;
                        parts.add(new Part(band(tx, tz, a, offset, z.radius(), z.width()), pass * .9));
                    }
                }
            }
            case WAVE -> {
                // The wall advances in steps. After a strip flashes it is safe to walk back onto it.
                if (z.radius() < 4) return base;
                int count = (int) Math.ceil(z.radius() / 4);
                double length = z.radius() / count;
                for (int i = 0; i < count; i++) {
                    double x = ex + Math.cos(aim) * length * i;
                    double startZ = ez + Math.sin(aim) * length * i;
                    parts.add(new Part(AttackZone.line(x, startZ, aim, length, z.width()), .6 * i));
                }
            }
            case FISSURE -> {
                parts.add(new Part(z, 0));
                for (int sign : new int[]{-1, 1}) {
                    double a = aim + sign * .4;
                    double length = run.clear(a, z.radius());
                    if (length > z.width())
                        parts.add(new Part(AttackZone.line(ex, ez, a, length, z.width() * .7), .95));
                }
            }
            case ROAR -> {
                // A forward shout and a rear echo. Either flank stays open for the entire sequence.
                parts.add(new Part(AttackZone.sector(ex, ez, aim, z.radius(), 1.15), 0));
                parts.add(new Part(AttackZone.sector(ex, ez, aim + Math.PI, z.radius(), 1.15), 1));
            }
            case FIELD -> {
                // The pools placed on valid ground open from the outside in. Leave the centre last.
                if (base.parts().size() < 2) return base;
                for (int i = 1; i < base.parts().size(); i++) parts.add(base.parts().get(i));
                parts.add(new Part(z, 1));
            }
            case EXECUTE -> {
                // True executions never enter arrange(). An overhead cleave precedes the close shock.
                double length = run.clear(aim, z.radius());
                if (length < 2) return base;
                parts.add(new Part(AttackZone.line(ex, ez, aim, length, 2), 0));
                parts.add(new Part(AttackZone.sector(ex, ez, aim, length * .55, z.half()), .95));
            }
            case STRIPES -> {
                if (skill == 346) {
                    // Soul Harvest: six beats, 24 ticks apart. Move between two connected shelter
                    // lanes. The old three passes could hit at most three times, even with six repeats.
                    harvest(parts, tx, tz, aim, walkable);
                    cap = Math.min(cap, 3);
                } else {
                    // Two parallel passes, then a crosswise finish with a gap through the original spot.
                    double width = z.width(), length = z.radius();
                    for (int pass = 0; pass < 3; pass++) {
                        double normal = aim + (skill == 940 ? Math.PI / 4 : 0) + (pass == 2 ? Math.PI / 2 : 0);
                        for (int k = pass == 0 ? -4 : -3; k <= 4; k += 2)
                            parts.add(new Part(band(tx, tz, normal, k * width, length, width), pass * .95));
                    }
                }
            }
            default -> { return base; }
        }
        return new Plan(base.family(), List.copyOf(parts), Math.max(base.windup(), 1.1),
                base.heavy(), base.blockable(), base.certain(), cap, base.motion());
    }

    private static void harvest(List<Part> parts, double x, double z, double aim, BiPredicate<Double, Double> walkable) {
        double normal = aim + Math.PI / 2;
        int turn = 0;
        while (turn < 8 && !stepClear(x, z, normal + turn * Math.PI / 4, walkable)) turn++;
        normal += turn * Math.PI / 4;
        for (int i = 0; i < 6; i++) {
            double safe = turn < 8 && i % 2 == 0 ? 1.5 : 0;
            for (int sign : new int[]{-1, 1})
                parts.add(new Part(band(x, z, normal, safe + sign * 3.5, 22, 5), i * 1.2));
        }
    }

    /** A transverse strip, offset along the supplied normal. */
    private static AttackZone band(double x, double z, double normal, double offset, double length, double width) {
        double c = Math.cos(normal), s = Math.sin(normal);
        return AttackZone.line(x + c * offset + s * length / 2, z + s * offset - c * length / 2,
                normal + Math.PI / 2, length, width);
    }

    private static boolean stepClear(double x, double z, double angle, BiPredicate<Double, Double> walkable) {
        for (double d = .25; d <= 1.5; d += .25)
            if (!walkable.test(x + Math.cos(angle) * d, z + Math.sin(angle) * d)) return false;
        return true;
    }
}
