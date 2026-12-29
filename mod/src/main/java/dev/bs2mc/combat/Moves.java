package dev.bs2mc.combat;

import dev.bs2mc.data.SkillData;
import java.util.Map;
import java.util.Random;
import java.util.Set;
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

    /**
     * How an enemy's skill shows (VR combat/enemies.js skillLook, by the game's skill numbers - bs2ids.js LOOK): a bottle,
     * jar or stone thrown in an arc onto where the player stood ({@code LOB}); a shot from a gun, fast ({@code GUN}); a
     * knife or hook thrown straight ({@code KNIFE}); a death spell's dark circle that keeps to the player and settles a
     * moment before it strikes ({@code DEATH}); life drawn out of the player into the enemy ({@code DRAIN}).
     */
    public enum Look { NONE, LOB, GUN, KNIFE, DEATH, DRAIN }

    /** bs2ids.js LOOK: BLACK SOULS II's skill numbers (the same in every translation of the game). */
    private static final Map<Integer, Look> LOOKS = Map.ofEntries(
            Map.entry(17, Look.GUN), Map.entry(18, Look.GUN), Map.entry(19, Look.GUN), Map.entry(20, Look.GUN),
            Map.entry(23, Look.DRAIN), Map.entry(49, Look.DRAIN), Map.entry(50, Look.DRAIN), Map.entry(78, Look.LOB),
            Map.entry(121, Look.DEATH), Map.entry(141, Look.DRAIN), Map.entry(145, Look.DEATH), Map.entry(154, Look.DRAIN),
            Map.entry(174, Look.DRAIN), Map.entry(201, Look.LOB), Map.entry(202, Look.LOB), Map.entry(207, Look.DEATH),
            Map.entry(229, Look.DRAIN), Map.entry(232, Look.DRAIN), Map.entry(245, Look.LOB), Map.entry(255, Look.KNIFE),
            Map.entry(310, Look.DEATH), Map.entry(313, Look.DEATH), Map.entry(374, Look.DRAIN), Map.entry(376, Look.DRAIN),
            Map.entry(389, Look.DRAIN), Map.entry(418, Look.GUN), Map.entry(419, Look.GUN), Map.entry(505, Look.LOB),
            Map.entry(507, Look.LOB), Map.entry(512, Look.DEATH), Map.entry(549, Look.GUN), Map.entry(554, Look.GUN),
            Map.entry(607, Look.KNIFE), Map.entry(608, Look.LOB), Map.entry(653, Look.DRAIN), Map.entry(656, Look.KNIFE),
            Map.entry(782, Look.GUN), Map.entry(788, Look.KNIFE), Map.entry(789, Look.DEATH), Map.entry(798, Look.GUN),
            Map.entry(800, Look.GUN), Map.entry(875, Look.GUN), Map.entry(876, Look.GUN), Map.entry(877, Look.GUN),
            Map.entry(925, Look.DRAIN), Map.entry(941, Look.DEATH), Map.entry(954, Look.KNIFE), Map.entry(955, Look.LOB),
            Map.entry(963, Look.GUN), Map.entry(964, Look.GUN), Map.entry(965, Look.GUN), Map.entry(966, Look.GUN));
    /** bs2ids.js SKILLS.wait: skills an enemy only "waits and sees" with. */
    private static final Set<Integer> WAIT_SKILLS = Set.of(7, 222, 223, 307, 323, 364, 370, 687, 787);
    /** bs2ids.js SKILLS.shot: skills that fly as a shot whatever their hit type. */
    private static final Set<Integer> SHOT_SKILLS = Set.of(14, 18, 19, 20, 57, 79, 88, 101, 165, 505, 840, 875, 878, 880,
            881, 882, 888, 889, 891, 892, 893, 902, 963, 964, 965);

    private static final boolean SHOT_COVER = Boolean.parseBoolean(System.getProperty("bs2mc.shotCover", "true"));

    /** How the skill shows ({@link Look}). */
    public static Look look(SkillData s) {
        return s == null ? Look.NONE : LOOKS.getOrDefault(s.id(), Look.NONE);
    }

    /** A lob flies this long before it lands, so it leaves the hand this long before the blow (VR LOB_FLIGHT, s). */
    public static final double LOB_FLIGHT = 0.55;
    /** A death circle settles this long before it strikes (s): get out then. */
    public static final double DEATH_LOCK = 0.6;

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
     * @param look     how it shows ({@link Look})
     * @param lockAt   an area on the target follows it until this many seconds are left, then stays (-1: it never does)
     */
    public record Plan(AttackZone.Shape shape, double radius, double half, double width, boolean onTarget, boolean follow,
                       boolean certain, boolean blockable, boolean heavy, boolean shot, int hits, Look look, double lockAt) {
        public Plan(AttackZone.Shape shape, double radius, double half, double width, boolean onTarget, boolean follow,
                    boolean certain, boolean blockable, boolean heavy, boolean shot, int hits) {
            this(shape, radius, half, width, onTarget, follow, certain, blockable, heavy, shot, hits, Look.NONE, -1);
        }

        /** The same area as an execution: a sure, heavy blow a plain guard does not hold (crimson). */
        public Plan asExecution() {
            return new Plan(shape, radius, half, width, onTarget, follow, true, false, true, shot, 1, look, lockAt);
        }
    }

    /** The game's death state: a skill that adds it is an instant-death skill. */
    public static final int DEATH_STATE = 1;
    /**
     * An instant death (Frederick's Decapitate: 30%) never kills out of the blue (design doc): it becomes an execution -
     * crimson, at least {@link #EXECUTION_WINDUP} s to see it coming, and it kills only one below
     * {@link #EXECUTION_KILL_BELOW} of their HP; anyone else loses {@link #EXECUTION_SHARE} of their max HP.
     */
    public static final double EXECUTION_WINDUP = 2.0, EXECUTION_KILL_BELOW = 0.3, EXECUTION_SHARE = 0.6;

    public static boolean executes(SkillData s) {
        if (s == null) return false;
        for (SkillData.Effect e : s.effects()) if (e.code() == 21 && e.dataId() == DEATH_STATE && e.value1() > 0) return true;
        return false;
    }

    /** A follow-up aims anew, but a normal fighter must still reach the target. */
    public static boolean canChain(Plan plan, boolean boss, double distance, double targetRadius) {
        return boss || plan.shape() != AttackZone.Shape.SECTOR || distance <= plan.radius() + targetRadius;
    }

    /** Mixed ranged fighters must step into their chosen swing, not just touch its far edge. */
    public static double openingRange(Plan plan, boolean boss) {
        return !boss && plan.shape() == AttackZone.Shape.SECTOR ? plan.radius() - 0.3 : plan.radius();
    }

    /** Compress slow opening swings while retaining the skill and agility rhythm. */
    public static double openingTime(Plan plan, boolean boss, boolean execution, double seconds) {
        if (boss || execution || plan == null || plan.shape() != AttackZone.Shape.SECTOR || plan.heavy())
            return seconds;
        return seconds <= 0.8 ? seconds : Math.min(1.2, 0.8 + (seconds - 0.8) * 0.3);
    }

    /** The shortest wind-up anyone can answer (s): a first blow, a blow in a string (reaction time plus a friend's ping). */
    public static final double MIN_WINDUP = 0.6, MIN_COMBO_WINDUP = 0.4;
    /** A shot's line stops turning after the player this long before it flies (s): the time to step out of it. */
    public static final double SHOT_LOCK = 0.55;

    /** Only an ordinary opener follows an early sidestep. Freeze for at least eight ticks before impact. */
    public static double openingAim(Plan plan, boolean boss, int comboStep, double remaining,
                                    double initial, double aim, double bearing) {
        if (boss || comboStep != 0 || remaining <= 0.400001 || plan == null
                || plan.shape() != AttackZone.Shape.SECTOR || plan.heavy() || plan.certain()) return aim;
        double step = Math.clamp(AttackZone.angleDiff(bearing, aim), -0.10, 0.10);
        return initial + Math.clamp(AttackZone.angleDiff(aim + step, initial), -0.65, 0.65);
    }

    /** A visible melee pursuit across a large arena. Fade back to the original speed
     * before striking range. Preserve the world tuning and stay below the hero's walk. */
    public static double closingSpeed(int enemy, double blocks, double baseSpeed, double pace) {
        double cap = switch (enemy) {
            case 184, 185 -> 1.4;
            case 194, 195, 198, 199 -> 1.2;
            default -> 1;
        };
        if (cap == 1 || blocks <= 6 || baseSpeed <= 0) return 1;
        double top = Math.min(cap, Math.sqrt(.098 * pace * .85) / baseSpeed);
        return 1 + Math.max(0, top - 1) * Math.clamp((blocks - 6) / 5, 0, 1);
    }

    /** Only the first ordinary sweep of the rabbit, Edith and the chess boss. Give the first boss a
     * smaller turn and all three a longer committed interval than a street pursuer. */
    public static double bossOpeningAim(Plan plan, int enemy, int step, double remaining,
                                        double initial, double aim, double bearing) {
        if (step != 0 || remaining <= SHOT_LOCK || plan == null || plan.heavy() || plan.certain()
                || plan.shape() != AttackZone.Shape.SECTOR || plan.hits() != 1) return aim;
        double limit = switch (enemy) {
            case 184, 185 -> .32;
            case 194, 195 -> .5;
            case 489 -> .4;
            default -> 0;
        };
        if (limit == 0) return aim;
        double turn = Math.clamp(AttackZone.angleDiff(bearing, aim), -.075, .075);
        return initial + Math.clamp(AttackZone.angleDiff(aim + turn, initial), -limit, limit);
    }

    /** After a blow it stands open this long (s): a plain one, a heavy (pink) one, a sure heavy (crimson) one. */
    public static final double RECOVER_PLAIN = 0.8, RECOVER_HEAVY = 1.5, RECOVER_CRIMSON = 2.0;
    /** A "wait and see" (Cackle and the like): a gift of an opening, as long as a crimson one's. */
    public static final double WAIT_OPENING = 2.0;

    /** How long it stands open after the blow of {@code p}. */
    public static double recoverTime(Plan p) {
        if (p == null) return RECOVER_PLAIN;
        if (p.certain() && !p.blockable()) return RECOVER_CRIMSON;
        return p.heavy() || !p.blockable() ? RECOVER_HEAVY : RECOVER_PLAIN;
    }

    /** skilljudge.js style(): wait (skill 7), guard (skill 2), heal / buff on its side, debuff, or a blow. */
    public static Style style(SkillData s) {
        if (s == null || WAIT_SKILLS.contains(s.id())) return Style.WAIT;
        if (s.id() == 2) return Style.GUARD;
        int dmg = s.damageType();
        if (s.scope() >= 7 && s.scope() <= 11) return dmg == 3 ? Style.HEAL : Style.BUFF;
        if (dmg != 1 && dmg != 2 && dmg != 5 && dmg != 6) return s.scope() >= 1 && s.scope() <= 6 ? Style.DEBUFF : Style.WAIT;
        Look look = look(s);
        if (s.hitType() == 2 || look == Look.GUN || look == Look.KNIFE || SHOT_SKILLS.contains(s.id())) return Style.PROJECTILE;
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

    /** The area of a blow (planAttack). {@code body} is the enemy's radius in metres. */
    public static Plan plan(SkillData s, Style style, boolean boss, double body) {
        boolean certain = s.hitType() == 0;
        int hits = hits(s);
        boolean magic = s.hitType() == 2 || (certain && style != Style.MELEE);
        boolean blow = style == Style.MELEE || style == Style.AREA || style == Style.PROJECTILE || style == Style.DEBUFF;
        if (!blow) return null;
        Look look = look(s);
        // thrown in an arc onto where the player stands as it winds up: step out of it; no guard holds it
        if (look == Look.LOB)
            return new Plan(AttackZone.Shape.CIRCLE, (boss ? 2.4 : 1.7) + (s.scope() == 2 ? 1 : 0), 0, 0, true, false, certain, false, false, false, hits, look, -1);
        // a death spell's dark circle keeps to the player until a moment before it strikes: get out then
        if (look == Look.DEATH && style != Style.MELEE)
            return new Plan(AttackZone.Shape.CIRCLE, boss ? 2.2 : 1.6, 0, 0, true, false, certain, false, false, false, hits, look, DEATH_LOCK);
        // Sure arrows (S101/S165) use the same narrow, cover-sensitive lane as guns and knives.
        boolean arrow = SHOT_COVER && certain && look == Look.NONE && SHOT_SKILLS.contains(s.id());
        if ((look == Look.GUN || look == Look.KNIFE || arrow) && style == Style.PROJECTILE && s.scope() == 1)
            return new Plan(AttackZone.Shape.LINE, 20, 0, boss ? 1.6 : 1.1, false, false, certain, true, false, true, hits, look, -1);
        // a sure hit covers a wide circle around the enemy: run out of it while it charges, or take it on the guard
        if (certain) return new Plan(AttackZone.Shape.CIRCLE, (boss ? 14 : 8.0) + body, 0, 0, false, false, true, true, false, false, hits);
        boolean heavy = heavy(s);
        // Leave a short step of overlap at the edge of the chase range.
        if (style == Style.MELEE && !heavy) {
            double reach = boss ? 3.6 : (executes(s) ? 2.4 : 2.7);
            return new Plan(AttackZone.Shape.SECTOR, body + reach, boss ? 0.55 : 0.5, 0, false, false, false, true, false, false, hits);
        }
        // a heavy blow: the wide sweep close in, no guard holds it
        if (style == Style.MELEE) return new Plan(AttackZone.Shape.SECTOR, body + (boss ? 3.6 : 2.4), boss ? 1.3 : 1.15, 0, false, false, false, false, true, false, hits);
        if (style == Style.AREA && !magic) return new Plan(AttackZone.Shape.CIRCLE, (boss ? 6.5 : 4.0) + body, 0, 0, false, false, false, !heavy, heavy, false, hits);
        if (style == Style.AREA || s.scope() == 2)
            return new Plan(AttackZone.Shape.CIRCLE, boss ? 4.6 : 3.2, 0, 0, true, false, false, false, false, false, hits, look, -1);
        // a shot: its line shows the whole way it can fly (up to the first wall)
        // Dinah's negative HP recovery bypasses a held guard. Dodge and perfect guard still work.
        return new Plan(AttackZone.Shape.LINE, 20, 0, boss ? 2.0 : 1.4, false, false, false, s.id() != 520, false, true, hits, look, -1);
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
