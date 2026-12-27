package dev.bs2mc.combat.progression;

import dev.bs2mc.combat.Formula;
import dev.bs2mc.data.RObject;
import dev.bs2mc.data.SkillData;
import dev.bs2mc.rpg.Hero;
import java.util.regex.Pattern;
import net.minecraft.server.level.ServerPlayer;

/** Weapon attack rules from combat/damage.js. A weapon swing only, never an armed art. */
public final class WeaponAttack {
    private static final Pattern ATTACK = Pattern.compile("<攻撃ID変更[：:]\\s*(\\d+)\\s*>");

    private WeaponAttack() {}

    /** First attack tag on the weapon. The caller must still resolve the database entry before use. */
    public static int skillId(String note) {
        if (note == null) return 1;
        var match = ATTACK.matcher(note);
        if (!match.find()) return 1;
        try {
            return Math.max(1, Integer.parseInt(match.group(1)));
        } catch (NumberFormatException ignored) {
            return 1;
        }
    }

    // Only the non-linear formulas actually present on weapons and their granted techniques.
    // No Ruby evaluation. A different database expression must not inherit semantics by ID alone.
    private static final String AXE = "a.hp*0.1-b.def*2";
    private static final String HAMMER = "b.hp*1/4+a.atk*6-b.def*2";
    private static final String LAST_STAND = "(a.atk*4-b.def*2)*([100*a.mhp/a.hp,1000].min)/100";
    private static final String CHAINSAW = "(a.atk*4-b.def*2)*([100*b.mhp/b.hp,300].min)/100";
    private static final String FIRE = "(a.atk*4-b.def*2)*(b.state?(29)?2:1)";

    public static boolean special(SkillData s) {
        if (s == null || s.damageType() != 1 || s.formula() == null) return false;
        String expected = switch (s.id()) {
            case 984, 985, 986 -> AXE;
            case 152 -> HAMMER;
            case 309 -> LAST_STAND;
            case 597, 599 -> CHAINSAW;
            case 298 -> FIRE;
            case 490, 491, 492, 493 -> "10";
            default -> null;
        };
        return expected != null && expected.equals(s.formula().replace(" ", ""));
    }

    /** Keep linear damage while at least half gets through. Past that point a reciprocal
     * tail has the same value and slope, without flattening all weaker weapons to one. */
    static double defended(double power, double reduction) {
        if (power <= 0) return 0;
        if (reduction <= power / 2) return power - reduction;
        return power * power / (4 * reduction);
    }

    /** One hit, in game HP, before spread, element, charge, repeats and the single swing cap.
     * Only ordinary swings and verified special weapon formulas enter here. -1 denotes unsupported. */
    public static double damage(SkillData s, int[] user, int[] target, double userHp,
                                double targetHp, double targetMaxHp, boolean burning) {
        if (s == null || s.damageType() != 1 || s.formula() == null || s.formula().isBlank()) return -1;
        if (special(s)) {
            double armor = 2.0 * target[3];
            double standard = defended(4.0 * user[2], armor);
            double current = Math.clamp(targetHp, 0, Math.max(0, targetMaxHp));
            return switch (s.id()) {
                case 984, 985, 986 -> defended(Math.max(0, userHp) * .1, armor);
                case 152 -> Math.max(0, Math.floor(current / 4) + user[2] * 6.0 - armor);
                case 309 -> standard * Math.min(10, Math.floor(100.0 * user[0] / Math.max(1, userHp)) / 100);
                case 597, 599 -> standard * Math.min(3, Math.floor(100 * targetMaxHp / Math.max(1, current)) / 100);
                case 298 -> standard * (burning ? 2 : 1);
                // Jabberwock's scythe: apply the negative Recover HP effect once, inside the same cap.
                default -> {
                    double total = 10;
                    for (var effect : s.effects()) if (effect.code() == 11 && effect.value1() < 0)
                        total += Math.floor(-effect.value1() * targetMaxHp);
                    yield total;
                }
            };
        }
        Formula formula = Formula.parse(s.formula());
        if (formula == null) return -1;
        double raw = formula.eval(user, target);
        int[] bare = target.clone();
        bare[3] = bare[5] = 0;
        double power = formula.eval(user, bare);
        return defended(power, power - raw);
    }

    /** Keep the usual S1 for unknown or unevaluable replacements. */
    public static SkillData resolve(SkillData candidate, SkillData plain) {
        if (candidate == null || candidate.damageType() != 1 || candidate.formula() == null
                || candidate.formula().isBlank() || (!special(candidate) && Formula.parse(candidate.formula()) == null)) return plain;
        return candidate;
    }

    /** Feature 34 occurs on equipment and the active covenant, never on a playable class or base actor. */
    public static double extraHits(ServerPlayer player) {
        var hero = Hero.of(player);
        double extra = bonus(Hero.spirit(hero.partner()));
        for (int slot = 0; slot < Hero.SLOTS; slot++)
            extra += bonus(Hero.dbItem(slot == 0 ? 'w' : 'a', hero.equip(slot)));
        return extra;
    }

    static double bonus(RObject source) {
        if (source == null) return 0;
        double extra = 0;
        for (Object entry : source.list("features"))
            if (entry instanceof RObject f && f.i("code") == 34) extra += f.d("value");
        return extra;
    }

    /** Sum feature 34 over all active sources before rounding. All-target scope is handled separately. */
    public static int hits(SkillData s, double extraHits) {
        if (s == null) return 1;
        int targets = switch (s.scope()) {
            case 4, 5, 6 -> s.scope() - 2;
            default -> 1;
        };
        long extra = Double.isFinite(extraHits) ? Math.clamp(Math.round(extraHits), 0, 6) : 0;
        return Math.clamp((Math.max(1, s.repeats()) + extra) * targets, 1, 6);
    }
}
