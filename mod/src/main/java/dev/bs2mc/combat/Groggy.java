package dev.bs2mc.combat;

/**
 * The groggy gauge (VR mod combat/common.js GROGGY, combat/damage.js groggyMax / groggyHit / tickGroggy). It replaces the
 * original's weapon stun, which kept an enemy helpless blow after blow. Every enemy that can be stunned has the gauge; a
 * blow takes some of it away; emptied, the enemy is broken as by a Break and the gauge is full again when it gets up.
 * With no blow for {@link #DELAY} s it fills {@link #REGEN} of itself a second.
 *
 * Only numbers here (game units, no Minecraft), so plain unit tests can check them.
 */
public final class Groggy {
    private Groggy() {}

    /** Size: K × the average of ATK, DEF and MDF. */
    public static final double K = 20;
    /** A weapon that stuns 100% takes this much more (+40%). */
    public static final double STUN_BONUS = 0.4;
    /** One attack never takes more than this share of the gauge. */
    public static final double CAP = 0.1;
    /** Seconds without a blow before it fills again. */
    public static final double DELAY = 3;
    /** Share of the gauge it fills per second after that. */
    public static final double REGEN = 0.05;

    /**
     * Until weapons come from the game's database (RPG stats, CLAUDE.md §9.7), the player's attack for the gauge is the
     * hero's ATK at {@code Bs2Game.REFERENCE_LEVEL} plus this: an early weapon of the game (weapon 102 has ATK 25).
     */
    public static final int REFERENCE_WEAPON_ATK = 25;

    /**
     * How big the gauge is: K × (ATK + DEF + MDF) / 3, a little more the bigger the enemy (clamp((max HP / 1000)^0.25,
     * 0.5, 8)) and the less readily it is stunned (/ √ stun rate). 0 when it is never stunned (stun rate 0).
     *
     * @param params   mhp mmp atk def mat mdf agi luk
     * @param stunRate the enemy's rate of the stun state (13)
     */
    public static double max(int[] params, double stunRate) {
        if (!(stunRate > 0) || params.length < 6) return 0;
        double avg = (params[2] + params[3] + params[5]) / 3.0;
        double big = Math.clamp(Math.pow(params[0] / 1000.0, 0.25), 0.5, 8.0);
        return Math.max(1, Math.round(K * avg * big / Math.sqrt(stunRate)));
    }

    /**
     * What one attack takes away: the attacker's ATK (MAT for magic) × how hard it hit × (1 + 40% of the weapon's stun),
     * at most {@link #CAP} of the gauge.
     *
     * @param atk  the attacker's attack parameter
     * @param stun the weapon's stun chance, 0-1 (feature 32 for state 13)
     * @param mult how hard the blow was: swing strength, backstab, guard and the like, as for its damage
     * @param max  the gauge's size ({@link #max})
     */
    public static double blow(double atk, double stun, double mult, double max) {
        double g = atk * (1 + STUN_BONUS * Math.clamp(stun, 0, 1)) * Math.max(0, mult);
        return Math.min(g, CAP * max);
    }

    /** Ten capped hits empty one gauge. Rounding each subtraction can leave a few ulps (e.g. E24, 759). */
    public static double remaining(double current, double hit, double max) {
        double left = current - hit;
        return left <= 8 * Math.ulp(max) ? 0 : left;
    }

    /** The bar has 62 steps. Reserve empty for the actual break and full for the end of recovery. */
    public static float bar(double remaining, double max) {
        if (max <= 0) return -1F;
        if (remaining <= 0) return 0F;
        if (remaining >= max) return 1F;
        return Math.clamp(Math.round(remaining / max * 62), 1, 61) / 62F;
    }

    /** What it fills in {@code dt} seconds once {@link #DELAY} has passed since the last blow. */
    public static double regen(double max, double dt) {
        return REGEN * max * dt;
    }
}
