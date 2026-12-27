package dev.bs2mc.combat.boss.patterns;

import dev.bs2mc.combat.Moves;
import dev.bs2mc.data.SkillData;

/** Enemy-side HP effects. All amounts are in game HP, before the Minecraft health scale. */
public final class EnemyVitals {
    private EnemyVitals() {}

    public static final long REST = 45L * 20; // combat/common.js BOSS_HEAL_REST

    /** Only damage supplied entirely by an HP effect. Keep formula attacks, executions
     * and near-lethal scripted hits (including S520) on their existing paths. */
    public static boolean takesHp(SkillData s) {
        if (s.scope() < 1 || s.scope() > 6) return false;
        if (s.damageType() != 0 && (s.damageType() != 1 ||
                !(s.formula().isBlank() || s.formula().trim().equals("0")))) return false;
        double rate = 0;
        for (var e : s.effects()) if (e.code() == 11) {
            if (e.value2() != 0 || e.value1() > 0) return false;
            rate -= e.value1();
        }
        return rate > 0 && rate < .99 && !Moves.executes(s);
    }

    /** Called only for takesHp skills. Round per contact before combining simultaneous hits.
     * An extra wave cannot spend the skill's repetitions a second time. */
    public static double loss(SkillData s, int maxHp, double rec, int hits, int prior) {
        int count = Math.min(hits, Moves.hits(s) - prior);
        if (count <= 0) return 0;
        double rate = 0;
        for (var e : s.effects()) if (e.code() == 11) rate -= e.value1();
        return Math.floor(Math.max(0, rate * maxHp * rec)) * count;
    }

    /** A failed attack on the caster. The next strong blow can punish the exposed stance. */
    public static boolean selfStun(SkillData s) {
        return (s.id() == 261 || s.id() == 282 || s.id() == 410 || s.id() == 453)
                && s.damageType() == 1 && (s.scope() == 7 || s.scope() == 11)
                && s.effects().stream().anyMatch(e -> e.code() == 21 && e.dataId() == 13 && e.value1() == 1);
    }

    /** S372 belongs to EnemyFlask. BUFF, revival and scripted full heals are separate. */
    public static boolean restoresHp(SkillData s) {
        if (s == null || s.id() == 372 || s.damageType() != 3) return false;
        if (s.scope() != 7 && s.scope() != 8 && s.scope() != 11) return false;
        for (var e : s.effects()) if (e.code() == 11 && e.value1() > 0 && e.value1() < 1 && e.value2() == 0)
            return true;
        return false;
    }

    /** One self-cast, including when the formula also heals (S803). */
    public static double recovery(SkillData s, double maxHp) {
        if (restoresHp(s)) for (var e : s.effects()) if (e.code() == 11)
            return Math.max(0, Math.floor(maxHp * e.value1()));
        return 0;
    }

    /** No healing from absorbed, prevented or overkill damage. */
    public static double drain(double landed, double before, double after, double maxHealth, int maxHp) {
        if (!(maxHealth > 0)) return 0;
        return Math.max(0, Math.min(landed, (before - Math.max(0, after)) * maxHp / maxHealth));
    }
}
