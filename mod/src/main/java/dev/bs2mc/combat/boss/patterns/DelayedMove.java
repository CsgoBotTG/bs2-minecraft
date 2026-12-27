package dev.bs2mc.combat.boss.patterns;

import dev.bs2mc.combat.BossMoves.Family;
import dev.bs2mc.combat.BossMoves.Part;
import dev.bs2mc.combat.BossMoves.Plan;
import dev.bs2mc.combat.Moves;
import dev.bs2mc.data.SkillData;
import java.util.ArrayList;
import java.util.List;
import java.util.function.IntFunction;
import java.util.regex.Pattern;

/**
 * VR bossacts.js delayedFamily: a boss commits to the marked follow-up, not two separate actions.
 * Only explicit, guaranteed, post-action markers with no independent effect are eligible. Turn-end
 * scripts, forced skills and actual damaging openers retain their original behaviour.
 */
public record DelayedMove(SkillData impact, Family family) {
    public static final double MIN_WINDUP = 2;
    private static final Pattern AFTER = Pattern.compile(
            "<行動後遅延発動[:：]\\s*1\\s*,\\s*(\\d+)\\s*,\\s*\\d+\\s*,\\s*\\d+\\s*,\\s*100\\s*>");

    public static DelayedMove resolve(int enemyId, SkillData source, IntFunction<SkillData> lookup) {
        // T181, T525 and T624. Resolve the flight and dive as one marked landing.
        // Never toggle global switches 73/74 from an isolated combat action.
        if ((enemyId == 195 || enemyId == 461) && source != null && source.id() == 280
                && source.scope() == 11 && source.effects().stream().anyMatch(e -> e.code() == 44 && e.dataId() == 60)) {
            var dive = lookup.apply(281);
            if (dive != null && dive.id() == 281 && dive.scope() == 1 && dive.damageType() == 1
                    && dive.effects().stream().anyMatch(e -> e.code() == 44 && e.dataId() == 61))
                return new DelayedMove(dive, Family.LEAP);
            return null;
        }
        if (source == null || source.damageType() != 0 || source.note() == null || source.effects().size() != 1) return null;
        var marker = source.effects().getFirst();
        if (marker.code() != 21 || marker.dataId() != 73 || marker.value1() != 1) return null;
        int id = switch (enemyId) {
            case 477, 478, 567 -> switch (source.id()) {
                case 729 -> 730;
                case 731 -> 732;
                case 733 -> 734;
                case 735 -> enemyId == 477 ? 0 : 736;
                default -> 0;
            };
            case 488 -> source.id() == 770 ? 769 : 0;
            case 511 -> source.id() == 791 ? 792 : 0;
            case 519 -> source.id() == 923 ? 924 : 0;
            default -> 0;
        };
        if (id == 0 || source.scope() != (id == 736 ? 11 : 1)) return null;
        var tag = AFTER.matcher(source.note());
        if (!tag.find() || !tag.group(1).equals(Integer.toString(id)) || tag.find()) return null;
        SkillData impact = lookup.apply(id);
        if (impact == null || impact.id() != id || impact.damageType() != 1 || impact.scope() < 1 || impact.scope() > 6
                || impact.formula() == null || impact.formula().isBlank() || Moves.executes(impact)
                || impact.effects().stream().anyMatch(e -> e.code() == 44)) return null;
        Family family = switch (id) {
            case 730, 734 -> Family.VOLLEY;
            case 732 -> Family.FIELD;
            case 736 -> Family.RAIN;
            case 792 -> Family.GRAB;
            default -> Family.FAR_ORB;
        };
        return new DelayedMove(impact, family);
    }

    /** Use the same announced areas. One contact per player, with a readable interval between salvos.
     * The caller also clamps the effective wind-up after applying the world speed and phase. */
    public Plan prepare(Plan plan) {
        double firstGap = plan.parts().stream().mapToDouble(Part::at).filter(t -> t > 0).min().orElse(1);
        double scale = Math.max(1, .6 / firstGap);
        var parts = new ArrayList<Part>();
        for (Part p : plan.parts()) parts.add(new Part(p.zone(), p.at() * scale));
        return new Plan(plan.family(), List.copyOf(parts), Math.max(MIN_WINDUP, plan.windup()), plan.heavy(),
                plan.blockable(), plan.certain(), 1, plan.motion());
    }
}
