package dev.bs2mc.combat.boss.patterns;

import dev.bs2mc.combat.AttackZone;
import dev.bs2mc.combat.BossMoves;
import dev.bs2mc.combat.BossMoves.Family;
import dev.bs2mc.combat.BossMoves.Motion;
import dev.bs2mc.combat.BossMoves.Part;
import dev.bs2mc.combat.BossMoves.Plan;
import dev.bs2mc.combat.Moves;
import dev.bs2mc.data.SkillData;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BiPredicate;

/** Sure hits with no boss family. The original repeat budget used to land in one tick
 * in a 14 m circle. Keep the guard and sure-hit rules, with room to leave on foot. */
public enum BossSequence {
    CUTS(Family.SWEEP), SCISSORS(Family.SWEEP), TRAIL(Family.RAIN), RING(Family.RAIN), MARK(Family.RAIN);

    public final Family family;

    BossSequence(Family family) { this.family = family; }

    public static BossSequence of(int enemy, SkillData s) {
        if (s == null || s.hitType() != 0 || s.scope() < 1 || s.scope() > 6) return null;
        BossSequence kind = switch (s.id()) {
            case 61, 402, 704, 723 -> CUTS;
            case 266, 431, 437, 716, 773 -> SCISSORS;
            case 299, 465, 774, 814, 817 -> TRAIL;
            case 319, 439, 468, 999 -> RING;
            case 268, 331, 552, 565, 762, 765, 929 -> MARK;
            default -> null;
        };
        if (kind == null || enemy == 184 || enemy == 185 || enemy == 268 || enemy == 269
                || Moves.executes(s) || TheaterMoves.family(enemy, s) != null) return null;
        return kind;
    }

    /** During the special cooldown keep a single ordinary warning, with the same safe side. */
    public Moves.Plan ordinary(Moves.Plan original, double body) {
        if (original == null || !original.certain() || !original.blockable()) return original;
        boolean arc = family == Family.SWEEP;
        return new Moves.Plan(arc ? AttackZone.Shape.SECTOR : AttackZone.Shape.CIRCLE,
                arc ? body + 6 : 2.6, arc ? .95 : 0, 0, !arc, false, true, true, false, false, original.hits());
    }

    /** Lock all areas before the first impact. A blocked floor shortens the pattern instead of
     * piling the missed hits onto the target. Angles are relative to the initial approach. */
    public Plan plan(SkillData skill, double ex, double ez, double body, double tx, double tz,
                     int phase, BiPredicate<Double, Double> walkable) {
        int hits = Moves.hits(skill);
        double aim = Math.atan2(tz - ez, tx - ex);
        double hand = phase > 0 ? -1 : 1;
        var parts = new ArrayList<Part>(hits);
        for (int i = 0; i < hits; i++) {
            double side = i % 2 == 0 ? hand : -hand;
            double at = i * .85;
            if (family == Family.SWEEP) {
                double turn = this == CUTS ? side * .38 : side * (.55 + .12 * i);
                double half = this == CUTS ? .7 : .81;
                if (i == hits - 1) {
                    turn = 0;
                    half = this == CUTS ? .38 : 1.15;
                    at += .25;
                }
                parts.add(new Part(AttackZone.sector(ex, ez, aim + turn, body + 6, half), at));
                continue;
            }
            double x = tx, z = tz;
            if (i > 0) {
                double angle = this == RING ? aim + hand * (i - 1) * 2 * Math.PI / (hits - 1)
                        : aim + side * Math.PI / 2;
                double d = this == RING ? 2.65 : 2.2 * ((i + 1) / 2);
                x += Math.cos(angle) * d;
                z += Math.sin(angle) * d;
            }
            if (walkable.test(x, z)) {
                double radius = this == MARK ? 2.7 : i == 0 ? 2.2 : 1.75;
                parts.add(new Part(AttackZone.circle(x, z, radius), at));
            } else if (i == 0) break;
        }
        return new Plan(family, List.copyOf(parts), this == MARK ? 1.85 : 1.6,
                false, true, true, Math.max(1, parts.size()), Motion.NONE);
    }
}
