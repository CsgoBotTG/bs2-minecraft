package dev.bs2mc.data;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

/**
 * One enemy from {@code Data/Enemies.rvdata2} (RPG::Enemy), the numbers as the game stores them.
 *
 * @param battlerName picture in {@code Graphics/Battlers} (without extension); empty for enemies drawn another way
 * @param battlerHue  hue shift of that picture, 0-359 degrees
 * @param params      mhp, mmp, atk, def, mat, mdf, agi, luk (max HP/MP, attack, defense, magic attack/defense, agility, luck)
 */
public record EnemyData(int id, String name, String battlerName, int battlerHue, int[] params,
                        int exp, int gold, int hit, int eva, String note, List<Action> actions,
                        Map<Integer, Double> stateRates, Map<Integer, Double> elementRates, List<Drop> drops) {
    public EnemyData(int id, String name, String battlerName, int battlerHue, int[] params, int exp, int gold,
                     int hit, int eva, String note, List<Action> actions, double breakRate, double stunRate,
                     Map<Integer, Double> elementRates, List<Drop> drops) {
        this(id, name, battlerName, battlerHue, params, exp, gold, hit, eva, note, actions,
                Map.of(BREAK_STATE, breakRate, STUN_STATE, stunRate), elementRates, drops);
    }

    public double breakRate() { return stateRate(BREAK_STATE); }
    public double stunRate() { return stateRate(STUN_STATE); }
    public double stateRate(int id) { return stateRates.getOrDefault(id, 1.0); }


    /** How much element {@code el} hurts it (features code 11, multiplied; 1 when it says nothing). */
    public double elementRate(int el) {
        return elementRates.getOrDefault(el, 1.0);
    }

    /**
     * VX Ace (Game_Battler#elements_max_rate): of the attack's elements the one that hurts it most; none - 1.
     */
    public double elementsMaxRate(java.util.Collection<Integer> els) {
        double best = els.isEmpty() ? 1.0 : 0.0;
        for (int el : els) best = Math.max(best, elementRate(el));
        return best;
    }

    /** The Break state (8, "stunned"): how readily the enemy takes it - 0 when it never does (feature 13 / 14). */
    public static final int BREAK_STATE = 8;
    /** The stun state (13): its rate sizes the groggy gauge; 0 = never stunned, no gauge. */
    public static final int STUN_STATE = 13;

    /**
     * One entry of the enemy's action pattern (RPG::Enemy::Action): use {@code skillId} with weight {@code rating}
     * (1-10) when the condition holds - type 0 always, 1 turn, 2 HP %, 3 MP %, 4 state, 5 party level, 6 switch.
     */
    public record Action(int skillId, int rating, int conditionType, double param1, double param2) {}

    /** A non-empty RPG::Enemy::DropItem. VX Ace rolls each slot independently. */
    public record Drop(char kind, int id, int denominator) {
        public boolean won(double roll, boolean doubled) {
            return roll * denominator < (doubled ? 2 : 1);
        }
    }

    private static List<Drop> drops(RObject enemy) {
        List<Drop> result = new ArrayList<>();
        for (Object raw : enemy.list("drop_items")) {
            if (!(raw instanceof RObject slot)) continue;
            int kind = slot.i("kind"), id = slot.i("data_id"), denominator = slot.i("denominator");
            if (kind >= 1 && kind <= 3 && id > 0 && denominator > 0)
                result.add(new Drop("iwa".charAt(kind - 1), id, denominator));
        }
        return List.copyOf(result);
    }

    public int mhp() { return params[0]; }
    public int mmp() { return params[1]; }
    public int atk() { return params[2]; }
    public int def() { return params[3]; }
    public int mat() { return params[4]; }
    public int mdf() { return params[5]; }
    public int agi() { return params[6]; }
    public int luk() { return params[7]; }

    /** All enemies of the game, index = enemy id (index 0 and unused ids are null). */
    public static List<EnemyData> loadAll(GameFiles files) throws IOException {
        List<EnemyData> list = new ArrayList<>();
        if (files.loadData("Enemies") instanceof List<?> raw)
            for (Object o : raw) list.add(o instanceof RObject e ? of(e) : null);
        return Collections.unmodifiableList(list);
    }

    static EnemyData of(RObject e) {
        int[] params = new int[8];
        var list = e.list("params");
        for (int i = 0; i < params.length && i < list.size(); i++)
            params[i] = list.get(i) instanceof Number n ? n.intValue() : 0;
        List<Action> actions = new ArrayList<>();
        for (Object o : e.list("actions")) {
            if (o instanceof RObject a)
                actions.add(new Action(a.i("skill_id"), a.i("rating"), a.i("condition_type"), a.d("condition_param1"), a.d("condition_param2")));
        }
        return new EnemyData(e.i("id"), e.s("name"), e.s("battler_name"), e.i("battler_hue"), params,
                e.i("exp"), e.i("gold"), e.i("hit"), e.i("eva"), e.s("note"), List.copyOf(actions),
                stateRates(e), elementRates(e), drops(e));
    }

    static java.util.Map<Integer, Double> elementRates(RObject e) {
        java.util.Map<Integer, Double> m = new java.util.HashMap<>();
        for (Object o : e.list("features"))
            if (o instanceof RObject f && f.i("code") == 11) m.merge(f.i("data_id"), f.d("value"), (a, b) -> a * b);
        return java.util.Map.copyOf(m);
    }

    /** Feature 13 multiplies the rate, 14 makes it immune. */
    private static Map<Integer, Double> stateRates(RObject e) {
        Map<Integer, Double> rates = new java.util.HashMap<>();
        for (Object o : e.list("features")) {
            if (!(o instanceof RObject f)) continue;
            if (f.i("code") == 14) rates.put(f.i("data_id"), 0.0);
            if (f.i("code") == 13) rates.merge(f.i("data_id"), f.d("value"), (a, b) -> a * b);
        }
        return Map.copyOf(rates);
    }
}
