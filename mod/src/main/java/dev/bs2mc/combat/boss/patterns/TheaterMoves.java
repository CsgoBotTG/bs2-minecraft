package dev.bs2mc.combat.boss.patterns;

import dev.bs2mc.combat.AttackZone;
import dev.bs2mc.combat.BossMoves;
import dev.bs2mc.combat.BossMoves.Family;
import dev.bs2mc.combat.BossMoves.Motion;
import dev.bs2mc.combat.BossMoves.Part;
import dev.bs2mc.combat.BossMoves.Plan;
import dev.bs2mc.data.SkillData;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BiPredicate;

/** T620 casting from theater.js FAMILY. Bind to the actor as well as the skill: many skills
 * also appear outside the play. Leave turn, state and event selection to the battle. */
public final class TheaterMoves {
    private TheaterMoves() {}

    public static Family family(int enemyId, SkillData s) {
        if (s == null) return null;
        if (s.damageType() != 1 || s.scope() < 1 || s.scope() > 6) return BossMoves.family(s);
        Family role = switch (enemyId) {
            case 560, 561, 568 -> switch (s.id()) {
                case 431, 427 -> Family.RAIN;
                case 428 -> Family.CROSS;
                // The queen also uses the cards along with her own skills.
                case 806 -> enemyId == 568 ? Family.FIELD : null;
                case 137 -> enemyId == 568 ? Family.WAVE : null;
                case 539 -> enemyId == 568 ? Family.NOVA : null;
                case 532 -> enemyId == 568 ? Family.CROSS : null;
                case 517 -> enemyId == 568 ? Family.SWEEP : null;
                case 799 -> enemyId == 568 ? Family.EXECUTE : null;
                default -> null;
            };
            case 562 -> s.id() == 399 ? Family.FIELD : null;
            case 563 -> diceFace(s.id()) > 0 ? Family.RAIN : null;
            case 564 -> s.id() == 990 ? Family.RAIN : null;
            case 566 -> switch (s.id()) {
                case 992 -> Family.WAVE;
                case 993 -> Family.NOVA;
                case 994, 995 -> Family.ROAR;
                default -> null;
            };
            case 567 -> switch (s.id()) {
                case 449, 773 -> Family.SWEEP;
                case 776 -> Family.QUAKE;
                case 898 -> Family.BREATH;
                default -> null;
            };
            case 577 -> s.id() == 342 ? Family.CHESS : null;
            case 579 -> s.id() == 548 ? Family.RAIN : null;
            case 580 -> s.id() == 917 ? Family.VOLLEY : null;
            case 581 -> s.id() == 919 ? Family.CHARGE : null;
            case 583 -> s.id() == 938 ? Family.CROSS : null;
            case 584 -> s.id() == 894 ? Family.RAIN : null;
            case 585 -> s.id() == 890 ? Family.RAIN : null;
            case 586 -> s.id() == 887 ? Family.WAVE : null;
            default -> null;
        };
        return role == null ? BossMoves.family(s) : role;
    }

    /** bs2ids.js DICE_FACE. Never infer a die roll from an unrelated skill's fixed damage. */
    public static int diceFace(int skill) {
        return skill == 851 ? 1 : skill >= 860 && skill <= 864 ? skill - 858 : 0;
    }

    /** The first pip is under the target. Turn the face to keep the other pips on the stage.
     * Timed blasts share one contact: the skill's fixed damage already includes the roll. */
    public static Plan dice(int skill, double tx, double tz, double aim, BiPredicate<Double, Double> walkable) {
        int face = diceFace(skill);
        int[][] pips = switch (face) {
            case 1 -> new int[][]{{0, 0}};
            case 2 -> new int[][]{{0, 0}, {-1, 1}};
            case 3 -> new int[][]{{0, 0}, {-1, 1}, {1, -1}};
            case 4 -> new int[][]{{0, 0}, {-1, 0}, {-1, 1}, {0, 1}};
            case 5 -> new int[][]{{0, 0}, {-1, 1}, {-1, -1}, {1, -1}, {1, 1}};
            case 6 -> new int[][]{{0, 0}, {-1, 0}, {0, 1}, {-1, 1}, {0, -1}, {-1, -1}};
            default -> throw new IllegalArgumentException("Not a die roll: " + skill);
        };
        List<Part> best = List.of();
        double step = face == 3 || face == 5 ? 3.2 : 4.5;
        for (int turn = 0; turn < 4 && best.size() < face; turn++) {
            double angle = aim + turn * Math.PI / 2;
            double c = Math.cos(angle) * step, s = Math.sin(angle) * step;
            List<Part> trial = new ArrayList<>();
            for (int[] pip : pips) {
                double x = tx + pip[0] * c - pip[1] * s;
                double z = tz + pip[0] * s + pip[1] * c;
                if (trial.isEmpty() || walkable.test(x, z))
                    trial.add(new Part(AttackZone.circle(x, z, 2.1), trial.size() * .45));
            }
            if (trial.size() > best.size()) best = trial;
        }
        return new Plan(Family.RAIN, List.copyOf(best), 2.2, false, false, false, 1, Motion.NONE);
    }
}
