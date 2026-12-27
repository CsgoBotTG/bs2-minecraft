package dev.bs2mc.combat.boss.patterns;

import java.util.function.DoublePredicate;

/** Distance along a locked dash, in blocks. The caller tests body clearance, floor and arena. */
public final class DashPath {
    private DashPath() {}

    /** Stop at the first obstruction, even if the proposed endpoint beyond it is free. */
    public static double clearLength(double len, DoublePredicate fits) {
        if (len <= 0 || !Double.isFinite(len) || !fits.test(0)) return 0;
        double last = 0;
        while (last < len) {
            double next = Math.min(last + 0.125, len);
            if (!fits.test(next)) break;
            last = next;
        }
        return last;
    }
}
