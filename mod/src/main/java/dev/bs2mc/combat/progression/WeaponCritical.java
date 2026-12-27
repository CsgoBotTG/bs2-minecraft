package dev.bs2mc.combat.progression;

import dev.bs2mc.data.Bs2Game;
import dev.bs2mc.data.RObject;
import dev.bs2mc.data.StateData;
import dev.bs2mc.rpg.Skills;
import java.util.Collection;
import java.util.List;
import java.util.function.IntFunction;

/** A single roll for a charged, ordinary desktop attack. No extra hit, stagger, or higher boss cap. */
public final class WeaponCritical {
    public static final boolean ENABLED = Boolean.getBoolean("bs2mc.weaponCritical");

    private WeaponCritical() {}

    public static double chance(int skill, double cri, int enemy, Collection<Integer> states) {
        return chance(Skills.raw(skill), cri, EnemyRates.criticalEvasion(enemy), states, Bs2Game::state);
    }

    static double chance(RObject skill, double cri, double cev, Collection<Integer> states,
                         IntFunction<StateData> lookup) {
        RObject damage = skill == null ? null : skill.o("damage");
        if (damage == null || !damage.b("critical") || damage.i("type") != 1) return 0;
        for (int id : states) {
            var state = lookup.apply(id);
            if (state != null) for (var f : state.features())
                if (f.code() == 22 && f.dataId() == 3) cev += f.value();
        }
        // Desktop VR: attacks.js uses 8% + CRI. Also honour VX Ace's anti-critical equipment and states.
        return Math.clamp((.08 + cri) * (1 - Math.clamp(cev, 0, 1)), 0, 1);
    }

    public static double cri(List<RObject> sources, Collection<StateData> active) {
        double sum = 0;
        for (var source : sources) if (source != null) for (var obj : source.list("features"))
            if (obj instanceof RObject f && f.i("code") == 22 && f.i("data_id") == 2) sum += f.d("value");
        for (var state : active) for (var f : state.features())
            if (f.code() == 22 && f.dataId() == 2) sum += f.value();
        return sum;
    }
}
