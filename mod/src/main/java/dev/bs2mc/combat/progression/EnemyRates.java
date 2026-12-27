package dev.bs2mc.combat.progression;

import dev.bs2mc.data.Bs2Game;
import dev.bs2mc.data.GameFiles;
import dev.bs2mc.data.RObject;
import dev.bs2mc.data.StateData;
import java.io.IOException;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.IntFunction;

/** Target REC, natural counters, critical evasion and debuff susceptibility. EnemyData already owns states and elements. */
final class EnemyRates {
    private static GameFiles source;
    private static Map<Integer, double[]> rates = Map.of();
    static final int REC = 0;

    private static final int COUNTER = 1, CEV = 8;

    private EnemyRates() {}

    private static double[] defaults(Integer ignored) {
        return new double[]{1,0,1,1,1,1,1,1,0};
    }

    static Map<Integer, double[]> read(GameFiles game) throws IOException {
        Map<Integer, double[]> out = new HashMap<>();
        if (game.loadData("Enemies") instanceof List<?> enemies)
            for (Object entry : enemies) if (entry instanceof RObject enemy) {
                for (Object o : enemy.list("features")) if (o instanceof RObject f) {
                    if (f.i("code") == 22 && (f.i("data_id") == 6 || f.i("data_id") == 3)) {
                        int extra = f.i("data_id") == 6 ? COUNTER : CEV;
                        out.computeIfAbsent(enemy.i("id"), EnemyRates::defaults)[extra] += f.d("value");
                        continue;
                    }
                    int slot = slot(f.i("code"), f.i("data_id"));
                    if (slot < 0) continue;
                    out.computeIfAbsent(enemy.i("id"), EnemyRates::defaults)[slot] *= f.d("value");
                }
            }
        return out;
    }

    static double counter(int enemy) {
        double[] row = database().get(enemy);
        return row == null ? 0 : row[COUNTER];
    }

    static double criticalEvasion(int enemy) {
        double[] row = database().get(enemy);
        return row == null ? 0 : row[CEV];
    }

    private static int slot(int code, int id) {
        if (code == 23 && id == 2) return REC;
        return code == 12 && id >= 2 && id < 8 ? id : -1;
    }

    private static synchronized Map<Integer, double[]> database() {
        GameFiles game = Bs2Game.files();
        if (game != source) {
            source = game;
            rates = Map.of();
            try {
                if (game != null) rates = read(game);
            } catch (IOException | RuntimeException e) {
                com.mojang.logging.LogUtils.getLogger().warn("BS2: enemy debuff rates unavailable", e);
            }
        }
        return rates;
    }

    static double rate(int enemy, int slot, Collection<Integer> states) {
        return rate(database(), enemy, slot, states, Bs2Game::state);
    }

    static double rate(Map<Integer, double[]> data, int enemy, int slot, Collection<Integer> states,
                       IntFunction<StateData> lookup) {
        double[] row = data.get(enemy);
        double r = row == null ? 1 : row[slot];
        if (r > 0) for (int id : states) {
            var state = lookup.apply(id);
            if (state != null) for (var f : state.features())
                if (slot(f.code(), f.dataId()) == slot) r *= f.value();
        }
        return Math.max(0, r);
    }
}
