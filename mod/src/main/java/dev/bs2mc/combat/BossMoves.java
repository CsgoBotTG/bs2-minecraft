package dev.bs2mc.combat;

import dev.bs2mc.combat.boss.patterns.PhasePatterns;
import dev.bs2mc.combat.boss.patterns.TheaterMoves;
import dev.bs2mc.data.SkillData;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.function.BiPredicate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * A boss's own moves, as the VR mod plays them (skilljudge.js bossFamily - which move a skill is, by BLACK SOULS II's
 * skill numbers in bs2ids.js -, combat/bossacts.js planBossMove, bossmoves.js planNewMove): a charge along a band, a
 * leap onto the player, a quake all round, a breath, a cross of lines through the player, a rain of blasts, a lattice,
 * stripes across the floor, a star of beams, a huge orb from afar, a chain of blinks... Each is one or more areas on the
 * floor, some coming a moment after the others. Sizes in metres (the caller turns them into blocks), angles as
 * {@code atan2(dz, dx)}. No Minecraft classes: JUnit tests it.
 */
public final class BossMoves {
    private BossMoves() {}

    public enum Family {
        CHARGE, LEAP, FISSURE, QUAKE, ROAR, BREATH, SPIN, WAVE, CROSS, RAIN, VOLLEY, THRUST, GRAB, SWEEP, EXECUTE, FIELD,
        NOVA, STAR_SPIN, LATTICE, STRIPES, FAR_ORB, BLINK_CHAIN, CHESS
    }

    /** What the boss itself does as the move goes off: nothing, runs along the band, lands on the circle, blinks along the lines. */
    public enum Motion { NONE, CHARGE, LEAP, BLINK }

    /**
     * One area: {@code at} seconds after the wind-up ends it strikes (0: as it ends). A line starts at (x, z) and runs
     * {@code radius} along {@code aim}; a fan and a circle are centred on (x, z).
     */
    public record Part(AttackZone zone, double at) {}

    /**
     * A planned move: its areas, how long it winds up (seconds, before any {@link Part#at}), what a guard does to it,
     * how many of its areas may hit one player ({@code cap}), and what the boss does as it goes off.
     */
    public record Plan(Family family, List<Part> parts, double windup, boolean heavy, boolean blockable, boolean certain,
                       int cap, Motion motion) {
        /** Keep the original geometry and travel. Only death-state skills use the crimson warning. */
        public Plan execution() {
            return new Plan(family, parts, Math.max(windup, Moves.EXECUTION_WINDUP), true, false, true, 1, motion);
        }

        /** Seconds from the start of the wind-up to its last area. */
        public double length() {
            double last = 0;
            for (Part p : parts) last = Math.max(last, p.at());
            return windup + last;
        }

        /** A volley of simultaneous rays is one wave. Track the wave and total separately per victim. */
        public boolean canHit(int priorHits, boolean sameWave) {
            return !sameWave && priorHits < cap;
        }

        /** Only SPIN condenses repeated swings into one contact. A rain clipped to one circle still hits once. */
        public int damageHits() {
            return family == Family.SPIN && parts.size() == 1 ? cap : 1;
        }
    }

    // ---- bs2ids.js SKILLS: BLACK SOULS II's skills by what they are ------------------------------------------------
    private static final Map<String, java.util.Set<Integer>> W = new HashMap<>();

    private static void w(String key, int... ids) {
        java.util.Set<Integer> s = new java.util.HashSet<>();
        for (int id : ids) s.add(id);
        W.put(key, s);
    }

    static {
        w("charge", 53, 58, 85, 104, 208, 209, 231, 260, 261, 278, 282, 392, 405, 455, 612, 631, 673, 742, 781, 819, 935, 945);
        w("leap", 188, 414, 506, 543, 544, 545, 560, 582, 698, 708, 896, 910, 912);
        w("fissure", 416);
        w("quake", 37, 297, 416, 422);
        w("roar", 82, 91, 270, 303, 312, 324, 333, 421, 558, 579, 600, 672, 675, 714, 795, 823);
        w("breath", 8, 9, 10, 41, 42, 43, 51, 124, 127, 135, 169, 175, 177, 211, 235, 277, 291, 298, 314, 329, 465, 468, 492,
                639, 662, 715, 722, 726, 733, 768, 944);
        w("spin", 325, 381, 414, 631, 636, 732, 755, 896, 909, 986, 987, 991, 998);
        w("wave", 239, 243, 605, 775, 926);
        w("cross", 797, 801, 802, 874, 884, 885, 886, 903, 913, 916);
        w("grab", 210, 215, 217, 225, 255, 267, 269, 330, 363, 366, 369, 385, 458, 541, 568, 585, 665, 668, 772, 781, 792);
        w("bite", 65, 74, 163, 164, 215, 217, 263, 385, 398, 458, 568, 613, 614, 632, 663, 668);
        w("execute", 53, 55, 56, 69, 84, 151, 162, 218, 236, 380, 394, 414, 615, 683);
        w("rain", 29, 88, 109, 128, 129, 147, 148, 150, 187, 204, 245, 399, 444, 447, 608, 626, 669, 686, 736, 794, 817, 961);
        w("volley", 17, 24, 247, 252, 403, 419, 445, 687, 846, 954, 966);
        w("fog", 11, 134, 175, 199, 211, 384, 731, 732, 841, 929, 937, 943, 957);
        w("thrust", 66, 70, 71, 100, 117, 233, 279, 371, 373, 412, 425, 553, 563, 656, 676, 703, 704, 711, 839, 927, 933, 936,
                939, 968, 969, 972, 976, 980);
        w("sweep", 76, 81, 166, 168, 368, 438, 452, 462, 555, 655, 661, 816, 818, 914, 962, 973);
        w("beam", 530, 531, 727, 728, 898);
        w("lattice", 530, 531, 727, 728, 748, 776, 898);
        w("storm", 25, 30, 144, 168, 191, 193, 283, 438, 461, 581, 691, 830, 907, 911);
        w("blades", 119, 343, 344, 345, 346, 636, 678, 777, 778, 905, 906);
        w("far", 79, 88, 141, 531, 551, 560, 594, 665, 677, 731, 736, 925);
        w("blinkCut", 107, 170, 317, 337, 384, 737, 744, 745, 901);
        w("star5", 801, 885, 913);
        w("star6", 802, 886, 916);
    }

    /** bs2ids.js LINDA: 흑기사 린다메아's own six, by number, and the move each is (skilljudge.js LINDA_FAMILY). */
    private static final Map<Integer, Family> LINDA = Map.of(939, Family.BLINK_CHAIN, 940, Family.STRIPES, 942, Family.LATTICE,
            943, Family.STAR_SPIN, 947, Family.BLINK_CHAIN, 951, Family.FAR_ORB, 953, Family.BLINK_CHAIN);

    private static boolean is(String key, SkillData s) {
        return W.get(key).contains(s.id());
    }

    private static final Pattern ATK = Pattern.compile("a\\.atk\\s*\\*\\s*([\\d.]+)");

    /**
     * Optional VR flurry on the existing re-aimed melee combo path (bossacts.js startBossMove).
     * Zero leaves the original skill alone. When enabled each swing spends one hit, never the whole series.
     */
    public static int flurryLength(SkillData s, Moves.Plan plan) {
        if (s == null || plan == null || plan.hits() < 2 || plan.shape() != AttackZone.Shape.SECTOR
                || plan.heavy() || plan.certain() || Moves.executes(s) || Moves.style(s) != Moves.Style.MELEE
                || (s.damageType() != 1 && s.damageType() != 5) || family(s) != null) return 0;
        Matcher m = ATK.matcher(s.formula() == null ? "" : s.formula());
        return m.find() && Double.parseDouble(m.group(1)) > 0 ? Math.min(plan.hits(), 5) : 0;
    }

    /** skilljudge.js family(): the move a boss makes of skill {@code s}, or null (a plain blow, as {@link Moves#plan}). */
    public static Family family(SkillData s) {
        if (s == null) return null;
        Family linda = LINDA.get(s.id());
        if (linda != null && s.scope() >= 1 && s.scope() <= 6) return linda;
        if (!(s.scope() >= 1 && s.scope() <= 6 && (s.damageType() == 1 || s.damageType() == 5))) return null;
        Moves.Style st = Moves.style(s);
        int hits = Moves.hits(s);
        boolean many = s.scope() >= 2 && s.scope() <= 6, magic = s.hitType() == 2;
        Matcher m = ATK.matcher(s.formula() == null ? "" : s.formula());
        double atk = m.find() ? Double.parseDouble(m.group(1)) : 0;
        if (is("charge", s)) return Family.CHARGE;
        if (is("leap", s)) return Family.LEAP;
        if (is("fissure", s)) return Family.FISSURE;
        if (is("quake", s)) return Family.QUAKE;
        if (is("roar", s)) return Family.ROAR;
        if (is("breath", s)) return Family.BREATH;
        if (is("spin", s)) return Family.SPIN;
        if (is("wave", s)) return Family.WAVE;
        if (is("cross", s)) return Family.CROSS;
        if (is("grab", s)) return Family.GRAB;
        if (is("bite", s) && atk >= 10) return Family.CHARGE;
        if (is("execute", s)) return Family.EXECUTE;
        if (is("rain", s) && st != Moves.Style.MELEE) return Family.RAIN;
        if (is("volley", s)) return Family.VOLLEY;
        if (s.scope() != 1 && is("fog", s)) return Family.FIELD;
        if (is("thrust", s) && st == Moves.Style.MELEE && s.scope() == 1) return Family.THRUST;
        if (is("sweep", s) && !magic) return Family.SWEEP;
        if (s.scope() == 1 && is("beam", s)) return Family.STAR_SPIN;
        if (is("lattice", s)) return Family.LATTICE;
        if (many && (magic || s.hitType() == 0) && is("storm", s)) return Family.STAR_SPIN;
        if (many && hits >= 2 && !magic && is("blades", s)) return Family.STRIPES;
        if ((magic || (s.hitType() == 0 && atk == 0)) && is("far", s)) return Family.FAR_ORB;
        if (st == Moves.Style.MELEE && !magic && is("blinkCut", s)) return Family.BLINK_CHAIN;
        // (any skill by its fields: several shots - a volley at one, a rain over all; a spell on all - a blast round it)
        if (st == Moves.Style.PROJECTILE && hits >= 2) return s.scope() == 1 ? Family.VOLLEY : Family.RAIN;
        if (st == Moves.Style.AREA && atk == 0 && hits >= 2) return Family.RAIN;
        if (magic && s.scope() == 2) return Family.NOVA;
        if (st == Moves.Style.AREA && s.hitType() == 1)
            return atk == 0 && (s.formula() != null && s.formula().matches(".*\\ba\\.mat\\b.*")) ? Family.NOVA : Family.SWEEP;
        return null;
    }

    // This port has neither VR's advancing spin nor its alternate long-range nova ring.
    private static final double SPIN_REACH = 2.2;
    private static final double NOVA_REACH = 7.5;

    /** Direct contact or fire from the boss. Recheck each victim before spending a contact at release.
     * Dashes use the locked path instead (the boss has already moved). Floor effects land independently. */
    public static boolean requiresSight(Family family) {
        return switch (family) {
            case SWEEP, EXECUTE, SPIN, BREATH, THRUST, GRAB, VOLLEY, STAR_SPIN, QUAKE, ROAR, WAVE, FISSURE -> true;
            default -> false;
        };
    }

    /** Like fits, with cover and the real reach of stationary discs. All distances in metres. */
    public static boolean fitsArena(Family family, double distance, double body, double targetRadius, boolean sees) {
        if (!fits(family, distance, body, sees) || (!sees && requiresSight(family))) return false;
        return switch (family) {
            case SPIN -> distance <= body + SPIN_REACH + targetRadius;
            case NOVA -> distance <= body + NOVA_REACH + targetRadius;
            default -> true;
        };
    }

    /** combat/bossacts.js bossMoveFits: is the player ({@code d} metres off; {@code body}: the boss's radius) in reach of it. */
    public static boolean fits(Family f, double d, double body, boolean sees) {
        return switch (f) {
            case CHARGE, FISSURE -> d <= 16 && sees;
            case LEAP -> d <= 14;
            case QUAKE -> d <= 9 + body;
            case ROAR -> d <= 10;
            case BREATH, SPIN -> d <= body + 7.5;
            case RAIN, VOLLEY -> d <= 15 && sees;
            case THRUST -> d <= body + 11 && sees;
            case GRAB -> d <= body + 8 && sees;
            case SWEEP -> d <= body + 6;
            case EXECUTE -> d <= body + 5.2;
            case NOVA -> d <= 13;
            case WAVE, CROSS, FIELD -> d <= 15;
            case STAR_SPIN -> d <= 12 + body;
            case LATTICE, BLINK_CHAIN -> d <= 18 && sees;
            case STRIPES -> d <= 11;
            case FAR_ORB -> d <= 22 && sees;
            case CHESS -> d <= 24;
        };
    }

    /**
     * The move's areas (planBossMove / planNewMove). The boss stands at (ex, ez) with radius {@code body}, the player
     * at (tx, tz); {@code run} says how far a band along an angle is clear of walls (up to a length);
     * {@code walkable} whether the floor at a point can be stood on (blasts round the player keep to it).
     */
    public static Plan plan(Family f, SkillData s, double ex, double ez, double body, double tx, double tz, Random rnd,
                            Run run, BiPredicate<Double, Double> walkable) {
        int hits = Moves.hits(s);
        boolean heavy = Moves.heavy(s), certain = s.hitType() == 0;
        double aim = Math.atan2(tz - ez, tx - ex), d = Math.hypot(tx - ex, tz - ez);
        List<Part> parts = new ArrayList<>();
        double tmin = 1.2, tmax = 2.2;
        boolean hv = true, block = false;
        int cap = 1;
        Motion motion = Motion.NONE;
        switch (f) {
            case CHARGE -> {          // it runs on past the player (or up to a wall)
                double clear = run.clear(aim, 16), len = Math.min(clear, Math.max(6, d + 4));
                parts.add(new Part(AttackZone.line(ex, ez, aim, len, Math.clamp(body * 2 + 1.0, 1.8, 3.8)), 0));
                motion = Motion.CHARGE;
                tmin = 1.0; tmax = 1.8;
            }
            case FISSURE -> parts.add(new Part(AttackZone.line(ex, ez, aim, run.clear(aim, 16), 2.2), 0));
            case LEAP -> {
                parts.add(new Part(AttackZone.circle(tx, tz, Math.clamp(body + (s.scope() == 2 ? 2.8 : 2.0), 2.8, 5)), 0));
                motion = Motion.LEAP;
                tmin = 1.3; tmax = 2.0;
            }
            case QUAKE -> parts.add(new Part(AttackZone.circle(ex, ez, 9 + body), 0));
            case ROAR -> parts.add(new Part(AttackZone.circle(ex, ez, 10), 0));
            case BREATH -> {
                parts.add(new Part(AttackZone.sector(ex, ez, aim, body + 9, 0.7), 0));
                hv = heavy; block = !heavy;
            }
            case SPIN -> {
                parts.add(new Part(AttackZone.circle(ex, ez, body + SPIN_REACH), 0));
                hv = false; block = true; cap = Math.max(2, hits);
            }
            case THRUST -> {
                parts.add(new Part(AttackZone.line(ex, ez, aim, run.clear(aim, body + 11), 1.3), 0));
                hv = heavy && !certain; block = !heavy && !certain;
                tmin = 0.55; tmax = 1.2;
            }
            case GRAB -> {
                parts.add(new Part(AttackZone.line(ex, ez, aim, run.clear(aim, body + 8), 1.5), 0));
                tmin = 0.7; tmax = 1.4;
            }
            case SWEEP -> {
                parts.add(new Part(AttackZone.sector(ex, ez, aim, body + 6.5, 1.75), 0));
                hv = heavy; block = !heavy;
                tmin = 0.9; tmax = 1.8;
            }
            case EXECUTE -> {
                parts.add(new Part(AttackZone.sector(ex, ez, aim, body + 5.5, 1.45), 0));
                tmin = 1.8; tmax = 3.0;
            }
            case NOVA -> {            // a blast all round it (only close in is safe, or only far off)
                parts.add(new Part(AttackZone.circle(ex, ez, body + NOVA_REACH), 0));
                hv = false;
                tmin = 1.4; tmax = 2.6;
            }
            case WAVE -> {
                parts.add(new Part(AttackZone.line(ex, ez, aim, run.clear(aim, 16), 14), 0));
                hv = false;
                tmin = 1.0; tmax = 2.0;
            }
            case CROSS -> {           // lines through where the player stands: 4 arms, a pentagram, a hexagram
                int n = is("star5", s) ? 5 : is("star6", s) ? 6 : 4;
                double rot = rnd.nextDouble() * Math.PI * 2;
                for (int i = 0; i < n; i++) parts.add(new Part(AttackZone.line(tx, tz, rot + i * Math.PI * 2 / n, 11, 1.8), 0));
                hv = false;
                tmin = 1.2; tmax = 2.2;
            }
            case FIELD, RAIN -> {     // blasts round where the player stands, one right there, one after another
                boolean field = f == Family.FIELD;
                int n = field ? Math.clamp(hits + 1, 2, 3) : Math.clamp(hits + 1, 3, 6);
                double r = field ? 2.6 : 2.0, gap = field ? 0 : 0.3;
                around(parts, n, tx, tz, r, field ? 2.6 : 1.8, field ? 2.6 : 2.8, field ? 3.4 : 2.2, gap, rnd, walkable);
                hv = false;
                cap = field ? 1 : hits;
                if (field) { tmin = 1.0; tmax = 2.0; }
            }
            case VOLLEY -> {          // shots in a fan, one after another
                int n = Math.clamp(hits, 3, 5);
                for (int i = 0; i < n; i++) {
                    double a = aim + (i - (n - 1) / 2.0) * 0.7 / (n - 1);
                    parts.add(new Part(AttackZone.line(ex, ez, a, run.clear(a, 18), 1.2), i * 0.14));
                }
                hv = false; block = true; cap = hits;
            }
            case STAR_SPIN -> {       // a star of beams out of the boss
                boolean beam = s.scope() == 1;
                int n = beam ? 2 : LINDA.get(s.id()) == Family.STAR_SPIN ? 6 : Math.clamp(4 + hits, 5, 8);
                double len = body + (beam ? 15 : 13), rot = rnd.nextDouble() * Math.PI * 2;
                for (int i = 0; i < n; i++) parts.add(new Part(AttackZone.line(ex, ez, rot + i * Math.PI * 2 / n, len, 1.8), 0));
                hv = false; cap = hits;
                tmin = 2.2; tmax = 3.0;
            }
            case LATTICE -> {         // beams laid round the player: along the boss's way first, across it a moment later
                int n = 4;
                double sp = 4.2, wd = 1.5, len = n * sp + 3, ux = Math.cos(aim), uz = Math.sin(aim), vx = -uz, vz = ux;
                double off = (rnd.nextDouble() - 0.5) * sp, off2 = (rnd.nextDouble() - 0.5) * sp;
                double cx = tx + ux * off2 + vx * off, cz = tz + uz * off2 + vz * off;
                for (int k = 0; k < n; k++) {
                    double o = (k - (n - 1) / 2.0) * sp;
                    parts.add(new Part(AttackZone.line(cx + vx * o - ux * len / 2, cz + vz * o - uz * len / 2, aim, len, wd), 0));
                    parts.add(new Part(AttackZone.line(cx + ux * o - vx * len / 2, cz + uz * o - vz * len / 2, aim + Math.PI / 2, len, wd), 0.6));
                }
                hv = false; cap = Math.max(1, hits);
                tmin = 2.0; tmax = 2.8;
            }
            case STRIPES -> {         // bands across its way, the middle one through it: the even ones, the odd ones, the even ones
                int kk = 4;
                double wd = 2.5, len = 26, gap = 0.75, ux = Math.cos(aim), uz = Math.sin(aim), vx = -uz, vz = ux;
                for (int pass = 0; pass < 3; pass++)
                    for (int k = -kk + (pass == 1 ? 1 : 0); k <= kk; k += 2) {
                        double mx = ex + ux * k * wd, mz = ez + uz * k * wd;
                        parts.add(new Part(AttackZone.line(mx - vx * len / 2, mz - vz * len / 2, aim + Math.PI / 2, len, wd), pass * gap));
                    }
                hv = false; cap = Math.max(1, hits);
                tmin = 1.6; tmax = 2.4;
            }
            case FAR_ORB -> {         // a huge orb hurled onto the circle at the player's feet
                boolean grand = s.id() == 951;
                parts.add(new Part(AttackZone.circle(tx, tz, grand ? 6.2 : 3.6), 0));
                hv = false;
                tmin = grand ? 3.0 : 2.4; tmax = grand ? 3.6 : 3.2;
            }
            case BLINK_CHAIN -> {     // gone, and there beside the player: a line through them, a dash along it - three times
                for (int i = 0; i < 3; i++) {
                    double a = rnd.nextInt(4) * Math.PI / 2 + (rnd.nextDouble() - 0.5) * 0.4;
                    double from = 4;  // (it comes out this far beyond the player and cuts through them)
                    parts.add(new Part(AttackZone.line(tx - Math.cos(a) * from, tz - Math.sin(a) * from, a, from * 2 + 2, 2.0), i * 0.9));
                }
                hv = heavy; block = !heavy && !certain;
                motion = Motion.BLINK;
                tmin = 0.9; tmax = 1.3;
            }
            case CHESS -> {           // every other square of a board round the player comes down, theirs among them
                double sq = 3, ox = tx - sq / 2, oz = tz - sq / 2;
                for (int i = -3; i <= 3; i++)
                    for (int j = -3; j <= 3; j++) {
                        if (((i + j) & 1) != 0) continue;
                        double x0 = ox + i * sq, cz = oz + j * sq + sq / 2;
                        if (!(i == 0 && j == 0) && !walkable.test(x0 + sq / 2, cz)) continue;
                        parts.add(new Part(AttackZone.line(x0, cz, 0, sq, sq), 0));
                    }
                hv = false;
                tmin = 2.4; tmax = 3.2;
            }
        }
        boolean cert = f == Family.CROSS || f == Family.FIELD || f == Family.STAR_SPIN || f == Family.LATTICE
                || f == Family.STRIPES || f == Family.FAR_ORB || f == Family.CHESS || f == Family.THRUST || f == Family.BLINK_CHAIN
                ? certain : false;
        double t = tmin + rnd.nextDouble() * (tmax - tmin);
        if (hv && f != Family.EXECUTE) t *= 1.1;
        return new Plan(f, parts, Math.max(Moves.MIN_WINDUP, t), hv, block, cert, Math.max(1, cap), motion);
    }

    /** A later phase changes the order and geometry of warnings, never an attack already announced. */
    public static Plan plan(Family f, SkillData s, double ex, double ez, double body, double tx, double tz, Random rnd,
                            Run run, BiPredicate<Double, Double> walkable, int phase) {
        if (f == Family.RAIN && TheaterMoves.diceFace(s.id()) > 0)
            return TheaterMoves.dice(s.id(), tx, tz, Math.atan2(tz - ez, tx - ex), walkable);
        Plan base = plan(f, s, ex, ez, body, tx, tz, rnd, run, walkable);
        if (base.parts().isEmpty() || phase <= 0 || Moves.executes(s)) return base;
        return PhasePatterns.arrange(base, phase, s.id(), ex, ez, tx, tz, run, walkable);
    }

    /** How far a band from the boss along angle {@code aim} is clear of walls, up to {@code max} metres. */
    @FunctionalInterface
    public interface Run {
        double clear(double aim, double max);
    }

    /** {@code n} circles round (x, z), the first right there, the rest {@code dMin..dMin+dSpan} off and apart. */
    private static void around(List<Part> parts, int n, double x, double z, double r, double dMin, double dSpan, double apart,
                               double gap, Random rnd, BiPredicate<Double, Double> walkable) {
        List<double[]> at = new ArrayList<>();
        for (int tries = 0; at.size() < n && tries < 60; tries++) {
            boolean first = at.isEmpty();
            double a = rnd.nextDouble() * Math.PI * 2, dd = first ? 0 : dMin + rnd.nextDouble() * dSpan;
            double px = x + Math.cos(a) * dd, pz = z + Math.sin(a) * dd;
            if (!first) {
                if (!walkable.test(px, pz)) continue;
                boolean near = false;
                for (double[] q : at) if (Math.hypot(q[0] - px, q[1] - pz) < apart) near = true;
                if (near) continue;
            }
            at.add(new double[] {px, pz});
        }
        for (int i = 0; i < at.size(); i++) parts.add(new Part(AttackZone.circle(at.get(i)[0], at.get(i)[1], r), i * gap));
    }
}
