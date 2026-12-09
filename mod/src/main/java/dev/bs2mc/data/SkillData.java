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
                        int scope, int speed, int repeats, String note, List<Effect> effects) {
    /**
     * One of its effects (RPG::UsableItem::Effect): code 21 adds state {@code dataId} with chance {@code value1} (0-1),
     * 22 removes one; 11 / 12 recover HP / MP (value1 a share of the max, value2 a number); and more.
     */
    public record Effect(int code, int dataId, double value1, double value2) {}

    /** A skill without effects (tests, and the plain attack when the game is not available). */
    public SkillData(int id, String name, int damageType, String formula, int variance, int hitType,
                     int scope, int speed, int repeats, String note) {
        this(id, name, damageType, formula, variance, hitType, scope, speed, repeats, note, List.of());
    }

    /** The states it adds, with their chances (effect code 21; state 1 is death, left to the HP). */
    public List<Effect> addsStates() {
        return effects.stream().filter(e -> e.code() == 21 && e.dataId() > 1).toList();
    }
    public static List<SkillData> loadAll(GameFiles files) throws IOException {
        List<SkillData> list = new ArrayList<>();
        if (files.loadData("Skills") instanceof List<?> raw)
            for (Object o : raw) list.add(o instanceof RObject s ? of(s) : null);
        return Collections.unmodifiableList(list);
    }

    static SkillData of(RObject s) {
        RObject dmg = s.o("damage");
        List<Effect> effects = new ArrayList<>();
        for (Object o : s.list("effects"))
            if (o instanceof RObject e) effects.add(new Effect(e.i("code"), e.i("data_id"), e.d("value1"), e.d("value2")));
        return new SkillData(s.i("id"), s.s("name"),
                dmg == null ? 0 : dmg.i("type"), dmg == null ? "" : dmg.s("formula"), dmg == null ? 0 : dmg.i("variance"),
                s.i("hit_type"), s.i("scope"), s.i("speed"), Math.max(1, s.i("repeats")), s.s("note"), List.copyOf(effects));
    }
}
