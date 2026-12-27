package dev.bs2mc.combat.boss.patterns;

import dev.bs2mc.combat.AttackZone;
import dev.bs2mc.combat.BossMoves;
import dev.bs2mc.combat.BossMoves.Family;
import dev.bs2mc.combat.BossMoves.Motion;
import dev.bs2mc.combat.BossMoves.Part;
import dev.bs2mc.combat.BossMoves.Plan;
import dev.bs2mc.combat.Moves;
import dev.bs2mc.data.EnemyData;
import dev.bs2mc.data.SkillData;
import java.util.ArrayList;
import java.util.List;
import java.util.function.IntFunction;
import java.util.regex.Pattern;

/**
 * VR bossacts.js bossFallback. Only decorate a matching, already chosen action. Never insert an
 * action into a turn, reinterpret a forced event, or promote the synthetic plain attack.
 */
public record SignatureMove(int skillId, Family family) {
    private static final Pattern ATK = Pattern.compile("\\ba\\.atk\\s*\\*\\s*(\\d+(?:\\.\\d+)?)");
    private static final Pattern MAT = Pattern.compile("\\ba\\.mat\\s*\\*\\s*(\\d+(?:\\.\\d+)?)");

    /** Inspect the original action table once per form, not just the current HP/turn subset. */
    public static SignatureMove select(EnemyData enemy, IntFunction<SkillData> lookup) {
        if (enemy == null || enemy.id() == 184 || enemy.id() == 185
                || (enemy.id() >= 268 && enemy.id() <= 272)) return null;
        int melee = 0, shot = 0;
        double atk = 0, mat = 0;
        for (var action : enemy.actions()) {
            SkillData s = lookup.apply(action.skillId());
            if (s == null || s.id() != action.skillId() || BossMoves.family(s) != null) return null;
            if (s.id() <= 1 || action.conditionType() != 0 || s.damageType() != 1 || s.hitType() == 0
                    || s.scope() != 1 || Moves.hits(s) != 1 || Moves.heavy(s) || Moves.executes(s)
                    || Moves.look(s) != Moves.Look.NONE || s.formula() == null
                    || s.effects().stream().anyMatch(e -> e.code() == 44)) continue;
            if (enemy.actions().stream().anyMatch(a -> a.skillId() == s.id() && a.conditionType() != 0)) continue;
            var style = Moves.style(s);
            if (style != Moves.Style.MELEE && style != Moves.Style.PROJECTILE) continue;
            var match = (style == Moves.Style.MELEE ? ATK : MAT).matcher(s.formula());
            if (!match.find()) continue;
            double power = Double.parseDouble(match.group(1));
            if (style == Moves.Style.MELEE && power > atk) {
                melee = s.id();
                atk = power;
            } else if (style == Moves.Style.PROJECTILE && power > mat) {
                shot = s.id();
                mat = power;
            }
        }
        if (melee != 0) return new SignatureMove(melee, Family.CHARGE);
        return shot != 0 ? new SignatureMove(shot, Family.VOLLEY) : null;
    }

    public boolean fits(double distance, double body, boolean visible) {
        return visible && distance > body && distance <= (family == Family.CHARGE ? 8 : 15);
    }

    /** The stock skill still deals one blockable hit. A wall before the target cancels the special. */
    public Plan plan(double ex, double ez, double body, double tx, double tz, BossMoves.Run run) {
        double aim = Math.atan2(tz - ez, tx - ex), distance = Math.hypot(tx - ex, tz - ez);
        boolean lunge = family == Family.CHARGE;
        List<Part> parts = new ArrayList<>();
        double length = run.clear(aim, lunge ? Math.min(8, distance + 1.5) : 18);
        if (length >= distance && fits(distance, body, true)) {
            double width = lunge ? Math.clamp(2 * body + 1, 1.8, 3.8) : 1.2;
            parts.add(new Part(AttackZone.line(ex, ez, aim, length, width), 0));
            if (!lunge) {
                for (int sign : new int[]{-1, 1}) {
                    double angle = aim + sign * .35, side = run.clear(angle, 18);
                    if (side > body) parts.add(new Part(AttackZone.line(ex, ez, angle, side, width), .8));
                }
            }
        }
        return new Plan(family, List.copyOf(parts), 1.5, false, true, false, 1, lunge ? Motion.CHARGE : Motion.NONE);
    }
}
