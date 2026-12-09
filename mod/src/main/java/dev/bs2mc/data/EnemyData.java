package dev.bs2mc.data;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * One enemy from {@code Data/Enemies.rvdata2} (RPG::Enemy), the numbers as the game stores them.
 *
 * @param battlerName picture in {@code Graphics/Battlers} (without extension); empty for enemies drawn another way
 * @param battlerHue  hue shift of that picture, 0-359 degrees
 * @param params      mhp, mmp, atk, def, mat, mdf, agi, luk (max HP/MP, attack, defense, magic attack/defense, agility, luck)
 */
public record EnemyData(int id, String name, String battlerName, int battlerHue, int[] params,
                        int exp, int gold, int hit, int eva, String note) {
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
        return new EnemyData(e.i("id"), e.s("name"), e.s("battler_name"), e.i("battler_hue"), params,
                e.i("exp"), e.i("gold"), e.i("hit"), e.i("eva"), e.s("note"));
    }
}
