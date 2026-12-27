package dev.bs2mc.combat.boss.patterns;

import dev.bs2mc.combat.AttackZone;
import dev.bs2mc.combat.Moves;
import dev.bs2mc.data.SkillData;
import java.util.function.IntFunction;
import java.util.regex.Pattern;

/** Script 189, VR combat/areas.js followUp. Additional casts by the same actor,
 * chosen from a verified note. Skip loops and changes to the battle script. */
public final class BossFollow {
    private BossFollow() {}
    private static final Pattern EXTRA = Pattern.compile(
            "<使用後追加行動[：:]\\s*(\\d{1,4})\\s*,\\s*-2\\s*(?:,\\s*(\\d{1,3}))?\\s*>");

    /** Only the interior nodes of these three finite series may start another follow-up.
     * Leave S939 and S991 self-loops to the normal action table. */
    public static boolean continues(int enemy, int skill) {
        return switch (enemy) {
            case 481 -> skill == 749 || skill == 750;
            case 525 -> skill == 825;
            case 543 -> skill == 936 || skill == 937;
            default -> false;
        };
    }

    public static SkillData next(int enemy, SkillData s, IntFunction<SkillData> lookup, double roll) {
        if (s == null || s.note() == null || !s.note().contains("使用後追加行動")) return null;
        int to = switch (s.id()) {
            case 624,983 -> 12;
            case 954,959,982 -> 87;
            case 659 -> 231;
            case 592 -> 594;
            case 628 -> 616;
            case 618 -> 619;
            case 621 -> 622;
            case 698 -> 699;
            case 726 -> 727;
            case 745,746,747 -> 740;
            case 748 -> 749;
            case 749,750,825 -> continues(enemy, s.id()) ? s.id() + 1 : 0;
            case 797,783 -> 782;
            case 802 -> 798;
            case 801 -> 800;
            case 824 -> 825;
            case 914 -> 875;
            case 931 -> enemy == 543 ? 932 : 0;
            case 932 -> enemy == 543 ? 936 : 0;
            case 936 -> enemy == 543 ? 937 : 0;
            case 937 -> enemy == 543 ? 933 : 0;
            case 977 -> 976;
            default -> 0;
        };
        if (to == 0 || enemy == 184 || enemy == 185 || enemy == 268 || enemy == 269) return null;
        var m = EXTRA.matcher(s.note());
        if (!m.find() || Integer.parseInt(m.group(1)) != to) return null;
        int chance = m.group(2) == null ? 100 : Integer.parseInt(m.group(2));
        if (chance <= 0 || chance > 100 || roll * 100 >= chance || m.find()) return null;
        SkillData next = lookup.apply(to);
        if (next == null || next.id() != to || Moves.executes(next)
                || next.effects().stream().anyMatch(e -> e.code() == 44)) return null;
        return next;
    }

    /** No arena-wide fallback for a bonus blow. S594 comes in two separate cuts. */
    public static Moves.Plan ordinary(SkillData s, Moves.Plan p, double body) {
        if (p == null || p.shape() != AttackZone.Shape.CIRCLE || p.onTarget()) return p;
        if (s.id() == 699 || s.id() == 798)
            return new Moves.Plan(AttackZone.Shape.CIRCLE, 2.6, 0, 0, true, false, p.certain(), true, false, false, 1);
        return new Moves.Plan(AttackZone.Shape.SECTOR, body + 4.5, .75, 0,
                false, false, p.certain(), p.blockable(), false, false, Math.min(2, p.hits()));
    }
}
