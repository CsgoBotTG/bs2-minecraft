package dev.bs2mc.combat;

import dev.bs2mc.data.SkillData;
import java.util.Random;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * How an enemy's skill becomes a blow in real time - the VR mod's rules (skilljudge.js style, combat/enemies.js
 * windupTime / isHeavySkill, combat/areas.js planAttack / beginTelegraph). Sizes here are in metres, as in the VR mod;
 * the caller turns them into blocks. No Minecraft classes: JUnit tests it.
 */
public final class Moves {
    private Moves() {}

    /** What an enemy does with a skill. */
    public enum Style { WAIT, GUARD, HEAL, BUFF, DEBUFF, PROJECTILE, AREA, MELEE }

    /** The plain attack (skill 1), for when the game is not available (an enemy of tests, of the CI server). */
    public static final SkillData PLAIN_ATTACK = new SkillData(1, "Attack", 1, "a.atk * 4 - b.def * 2", 20, 1, 1, 0, 1, "");

    /**
     * Where and how a blow lands (planAttack): a fan in front of the enemy, a circle around it, a circle where the
     * target stands, or a line (a shot).
     *
     * @param radius   metres: the fan's / circle's radius, the line's length
     * @param half     the fan's half-angle (radians)
     * @param width    metres: the line's width
     * @param onTarget the circle is laid where the target stands (else around the enemy)
     * @param follow   the area keeps following the target while it winds up (a sure hit)
     * @param certain  sure hit (hit type 0): the dodge's invincibility does not help
     * @param blockable a guard stops it (halves it; a perfect guard stops it all)
     * @param heavy    a heavy blow (atk x6 and more): slower to come
     * @param shot     a shot along a line, which walls stop
     */
    public record Plan(AttackZone.Shape shape, double radius, double half, double width, boolean onTarget, boolean follow,
                       boolean certain, boolean blockable, boolean heavy, boolean shot, int hits) {}

    /** skilljudge.js style(): wait (skill 7), guard (skill 2), heal / buff on its side, debuff, or a blow. */
    public static Style style(SkillData s) {
        if (s == null || s.id() == 7) return Style.WAIT;
        if (s.id() == 2) return Style.GUARD;
        int dmg = s.damageType();
        if (s.scope() >= 7 && s.scope() <= 11) return dmg == 3 ? Style.HEAL : Style.BUFF;
        if (dmg != 1 && dmg != 2 && dmg != 5 && dmg != 6) return s.scope() >= 1 && s.scope() <= 6 ? Style.DEBUFF : Style.WAIT;
        if (s.hitType() == 2) return Style.PROJECTILE;
        if (s.scope() == 2) return Style.AREA;
        return Style.MELEE;
    }

    /** How many hits: repeats x the random targets (scope 3-6 hit 1-4 times), 1 to 6. */
    public static int hits(SkillData s) {
        int targets = switch (s.scope()) { case 4 -> 2; case 5 -> 3; case 6 -> 4; default -> 1; };
        return Math.min(Math.max(s.repeats() * targets, 1), 6);
    }

    private static final Pattern ATK_FACTOR = Pattern.compile("a\\.atk\\s*\\*\\s*([\\d.]+)");
    private static final Pattern BIG_FACTOR = Pattern.compile("\\* ?[5-9]");

    /** A heavy blow: a physical HP-damage skill hitting at least 6 times the user's ATK (a plain attack is x4). */
    public static boolean heavy(SkillData s) {
        Matcher m = ATK_FACTOR.matcher(s.formula() == null ? "" : s.formula());
        return s.hitType() == 1 && s.damageType() == 1 && m.find() && Double.parseDouble(m.group(1)) >= 6;
    }

    /**
     * Seconds of wind-up before the beat: by the kind of action, big or multi-hit skills, the skill's speed
     * (negative = slower) and the enemy's agility (enemies.js windupTime).
     */
    public static double windupTime(SkillData s, Style style, int agi) {
        double t = switch (style) {
            case AREA -> 1.6;
            case PROJECTILE, DEBUFF -> 1.3;
            case HEAL -> 0.8;
            case BUFF -> 0.65;
            default -> 1.1;
        };
        if (BIG_FACTOR.matcher(s.formula() == null ? "" : s.formula()).find() || s.repeats() > 1) t *= 1.3;
        t *= clamp(1 - s.speed() / 300.0, 0.7, 1.6);
        t *= clamp(90.0 / (agi + 50), 0.75, 1.3);
        return t;
    }

    /**
     * The area of a blow (planAttack, without the game's special looks - lobs, guns, death circles - which need its
     * skill lists: TODO). {@code body} is the enemy's radius in metres.
     */
    public static Plan plan(SkillData s, Style style, boolean boss, double body) {
        boolean certain = s.hitType() == 0;
        int hits = hits(s);
        boolean magic = s.hitType() == 2 || (certain && style != Style.MELEE);
        boolean blow = style == Style.MELEE || style == Style.AREA || style == Style.PROJECTILE || style == Style.DEBUFF;
        if (!blow) return null;
        // a sure hit covers a wide circle around the enemy: run out of it while it charges, or take it on the guard
        if (certain) return new Plan(AttackZone.Shape.CIRCLE, (boss ? 14 : 8.0) + body, 0, 0, false, false, true, true, false, false, hits);
        boolean heavy = heavy(s);
        // a plain blow reaches far in a long, narrow fan: backing away does not get out of it, stepping aside does
        if (style == Style.MELEE && !heavy) return new Plan(AttackZone.Shape.SECTOR, body + (boss ? 10 : 5.5), boss ? 0.55 : 0.5, 0, false, false, false, true, false, false, hits);
        // a heavy blow: the wide sweep close in, no guard holds it
        if (style == Style.MELEE) return new Plan(AttackZone.Shape.SECTOR, body + (boss ? 3.6 : 2.4), boss ? 1.3 : 1.15, 0, false, false, false, false, true, false, hits);
        if (style == Style.AREA && !magic) return new Plan(AttackZone.Shape.CIRCLE, (boss ? 6.5 : 4.0) + body, 0, 0, false, false, false, !heavy, heavy, false, hits);
        if (style == Style.AREA || s.scope() == 2)
            return new Plan(AttackZone.Shape.CIRCLE, boss ? 4.6 : 3.2, 0, 0, true, false, false, false, false, false, hits);
        // a shot: its line shows the whole way it can fly (up to the first wall)
        return new Plan(AttackZone.Shape.LINE, 20, 0, boss ? 2.0 : 1.4, false, false, false, true, false, true, hits);
    }

    /**
     * The beat (beginTelegraph): every blow's mark fills at a speed of its own - quick, even or slow - so there is
     * no fixed rhythm to swing to. Returns the factor on the wind-up time, with the area's own extra time.
     */
    public static double beat(Plan plan, boolean inCombo, Random rnd) {
        double r = rnd.nextDouble();
        double k;
        if (plan == null || plan.certain()) k = 0.88 + r * 0.24;
        else if (inCombo) k = r < 0.3 ? 1.75 : 1;
        else k = (r < 0.3 ? 0.7 : r < 0.72 ? 1 : 1.5) * (0.92 + rnd.nextDouble() * 0.16);
        if (plan == null) return k;
        if (plan.certain() && !plan.onTarget()) k *= 1.3;          // time to get out of the big circle
        else if (plan.onTarget()) k *= 1.25;
        else if (plan.shot()) k *= 1.1;
        if (plan.heavy() && !inCombo) k *= 1.2;
        return k;
    }

    /** After a plain melee blow, sometimes one or two more (chainNext): how many blows in all, 1-3. */
    public static int comboLength(int agi, Random rnd) {
        if (rnd.nextDouble() >= clamp(0.18 + agi / 600.0, 0.18, 0.45)) return 1;
        return rnd.nextDouble() < 0.35 ? 3 : 2;
    }

    /** chooseAction (VX Ace's rating rule): actions rated within 3 of the best, weighted by rating - (best - 3). */
    public static int pickAction(int[] ratings, Random rnd) {
        if (ratings.length == 0) return -1;
        int max = Integer.MIN_VALUE;
        for (int r : ratings) max = Math.max(max, r);
        int zero = max - 3, total = 0;
        for (int r : ratings) if (r > zero) total += r - zero;
        double x = rnd.nextDouble() * total;
        for (int i = 0; i < ratings.length; i++) {
            if (ratings[i] <= zero) continue;
            x -= ratings[i] - zero;
            if (x <= 0) return i;
        }
        for (int i = 0; i < ratings.length; i++) if (ratings[i] > zero) return i;
        return 0;
    }

    static double clamp(double v, double lo, double hi) {
        return Math.max(lo, Math.min(hi, v));
    }
}
