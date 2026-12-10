package dev.bs2mc.data;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * One state from {@code Data/States.rvdata2} (RPG::State): poison, bleeding, burning, frostbite, a stun...
 *
 * @param restriction    0 none, 1-3 attacks on its own, 4 cannot move (sleep, stun)
 * @param minTurns       it lasts minTurns..maxTurns turns (a turn of the player's is 6 s here, as in the VR mod)
 * @param autoRemoval    0 never runs out by itself, 1 at the end of an action, 2 at the end of a turn
 * @param removeByDamage a blow may shake it off ({@code chanceByDamage} %)
 * @param message1       what the game says when the hero gets it, after the hero's name ("... отравлен!")
 * @param message4       what it says when it goes
 * @param features       what it does: code 21 a parameter × value (data 0-7: mhp mmp atk def mat mdf agi luk), 22 an
 *                       extra parameter + value (data 7: HP regeneration per turn, minus = slip damage), and more
 */
public record StateData(int id, String name, int restriction, int minTurns, int maxTurns, int autoRemoval,
                        boolean removeByDamage, int chanceByDamage, String message1, String message4,
                        List<Feature> features) {
    public record Feature(int code, int dataId, double value) {}

    /** VX Ace's turn for the player, in seconds (VR combat/common.js TURN_SECONDS). */
    public static final int TURN_SECONDS = 6;

    /** Parameter {@code i} (0-7) is multiplied by this while the state is on. */
    public double paramRate(int i) {
        double r = 1;
        for (Feature f : features) if (f.code == 21 && f.dataId == i) r *= f.value;
        return r;
    }

    /** Does it keep its bearer from dying (feature 14 "state resist" of state 1, death: the game's 不死身)? */
    public boolean resistsDeath() {
        for (Feature f : features) if (f.code == 14 && f.dataId == 1) return true;
        return false;
    }
    /** HP regeneration per turn, a share of max HP (minus: slip damage - poison, bleeding, burning). */
    public double hpRegen() {
        double r = 0;
        for (Feature f : features) if (f.code == 22 && f.dataId == 7) r += f.value;
        return r;
    }

    public static List<StateData> loadAll(GameFiles files) throws IOException {
        List<StateData> list = new ArrayList<>();
        if (files.loadData("States") instanceof List<?> raw)
            for (Object o : raw) list.add(o instanceof RObject s ? of(s) : null);
        return Collections.unmodifiableList(list);
    }

    static StateData of(RObject s) {
        List<Feature> features = new ArrayList<>();
        for (Object o : s.list("features"))
            if (o instanceof RObject f) features.add(new Feature(f.i("code"), f.i("data_id"), f.d("value")));
        return new StateData(s.i("id"), s.s("name"), s.i("restriction"), s.i("min_turns"), s.i("max_turns"),
                s.i("auto_removal_timing"), s.b("remove_by_damage"), s.i("chance_by_damage"), s.s("message1"),
                s.s("message4"), List.copyOf(features));
    }
}
