package dev.bs2mc.data;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * One skill from {@code Data/Skills.rvdata2} (RPG::Skill): what an enemy's action does.
 *
 * @param damageType 0 none, 1 HP damage, 2 MP damage, 3 HP recovery, 4 MP recovery, 5 HP drain, 6 MP drain
 * @param formula    the damage formula, a Ruby expression such as {@code a.atk * 4 - b.def * 2} (a = user, b = target)
 * @param variance   ± percent of random spread
 * @param hitType    0 certain hit, 1 physical, 2 magical
 * @param scope      0 none, 1 one enemy, 2 all enemies, 3-6 random enemies, 7-11 allies / self
 * @param speed      speed correction: negative = slower to come
 */
public record SkillData(int id, String name, int damageType, String formula, int variance, int hitType,
                        int scope, int speed, int repeats, String note) {
    public static List<SkillData> loadAll(GameFiles files) throws IOException {
        List<SkillData> list = new ArrayList<>();
        if (files.loadData("Skills") instanceof List<?> raw)
            for (Object o : raw) list.add(o instanceof RObject s ? of(s) : null);
        return Collections.unmodifiableList(list);
    }

    static SkillData of(RObject s) {
        RObject dmg = s.o("damage");
        return new SkillData(s.i("id"), s.s("name"),
                dmg == null ? 0 : dmg.i("type"), dmg == null ? "" : dmg.s("formula"), dmg == null ? 0 : dmg.i("variance"),
                s.i("hit_type"), s.i("scope"), s.i("speed"), Math.max(1, s.i("repeats")), s.s("note"));
    }
}
