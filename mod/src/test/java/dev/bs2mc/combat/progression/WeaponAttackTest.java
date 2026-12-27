package dev.bs2mc.combat.progression;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import dev.bs2mc.combat.Formula;
import dev.bs2mc.data.GameFiles;
import dev.bs2mc.data.RObject;
import dev.bs2mc.data.SkillData;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;

class WeaponAttackTest {
    private static SkillData skill(int scope, int repeats) {
        return new SkillData(1, "attack", 1, "a.atk * 4 - b.def * 2", 20, 1, scope, 0, repeats, "");
    }

    @Test
    void onlyTheFirstWeaponTagApplies() {
        assertEquals(347, WeaponAttack.skillId("note\n<攻撃ID変更： 347 >\n<攻撃ID変更:349>"));
        assertEquals(549, WeaponAttack.skillId("<攻撃ID変更:549>"));
        assertEquals(1, WeaponAttack.skillId(null));
        for (String note : List.of("", "<攻撃ID変更:0>", "<攻撃ID変更:-2>", "<攻撃ID変更:3.5>",
                "<攻撃ID変更:99999999999>", "<攻撃ID優先度変更:999>"))
            assertEquals(1, WeaponAttack.skillId(note));
    }

    @Test
    void missingOrUnsupportedSkillsKeepTheOrdinaryAttack() {
        var plain = skill(1, 1);
        assertSame(plain, WeaponAttack.resolve(null, plain));
        for (String formula : List.of("a.hp * 0.1 - b.def * 2", "", "  "))
            assertSame(plain, WeaponAttack.resolve(new SkillData(983, "", 1, formula, 0, 1, 1, 0, 1, ""), plain));
        assertSame(plain, WeaponAttack.resolve(new SkillData(2, "", 3, "500", 0, 1, 1, 0, 1, ""), plain));
    }

    @Test
    void roundOnceThenMultiplyByRandomTargetCountAndCapAtSix() {
        assertEquals(1, WeaponAttack.hits(null, 2));
        assertEquals(1, WeaponAttack.hits(skill(2, 0), .49));
        assertEquals(2, WeaponAttack.hits(skill(3, 1), .5));
        assertEquals(4, WeaponAttack.hits(skill(4, 1), 1));
        assertEquals(3, WeaponAttack.hits(skill(5, 1), -2));
        assertEquals(4, WeaponAttack.hits(skill(6, 1), Double.NaN));
        assertEquals(6, WeaponAttack.hits(skill(6, 2), 0));
        assertEquals(6, WeaponAttack.hits(skill(6, Integer.MAX_VALUE), Double.MAX_VALUE));
    }

    @Test
    void realDaggerGunBowAndCurrentHpAxe() throws IOException {
        var dir = Path.of(System.getProperty("bs2mc.gameDir", ""));
        assumeTrue(Files.isRegularFile(dir.resolve("Data/Weapons.rvdata2")));
        var game = GameFiles.open(dir, null);
        var skills = SkillData.loadAll(game);
        var weapons = (List<?>) game.loadData("Weapons");
        var plain = skills.get(1);
        for (int[] row : new int[][]{{101,1,1}, {112,347,2}, {113,347,2}, {122,349,3}, {361,549,2},
                {362,549,4}, {363,549,6}, {366,549,6}, {419,495,3}, {420,496,4}, {450,591,1}, {487,984,1}}) {
            var weapon = (RObject) weapons.get(row[0]);
            int id = WeaponAttack.skillId(weapon.s("note"));
            assertEquals(row[1], id);
            var selected = WeaponAttack.resolve(skills.get(id), plain);
            assertEquals(id, selected.id());
            assertEquals(row[2], WeaponAttack.hits(selected, WeaponAttack.bonus(weapon)));
        }
        var armor = (List<?>) game.loadData("Armors");
        assertEquals(5, WeaponAttack.hits(skills.get(347), WeaponAttack.bonus((RObject) armor.get(119)) + WeaponAttack.bonus((RObject) armor.get(237))));
        var actors = (List<?>) game.loadData("Actors");
        assertEquals(0, WeaponAttack.bonus(null));
        assertEquals(0, WeaponAttack.bonus((RObject) actors.get(17)));
        for (int actor = 92; actor <= 95; actor++) assertEquals(1, WeaponAttack.bonus((RObject) actors.get(actor)));
        assertEquals(11, WeaponAttack.bonus((RObject) weapons.get(366)));
        var dagger = skills.get(347);
        var formula = Formula.parse(dagger.formula());
        int[] thief = {538, 100, 18, 11, 0, 0, 0, 0};
        for (int[] pair : new int[][]{{10,68}, {14,52}, {30,0}}) {
            int[] enemy = {0, 0, 0, pair[0], 0, 0, 0, 0};
            assertEquals(pair[1], Math.max(0, formula.eval(thief, enemy)) * WeaponAttack.hits(dagger, 0));
        }
    }

    @Test
    void weakerStartsKeepProgressAgainstArmorWithoutBoostingStrongHits() {
        int[] attacker = {538, 100, 12, 10, 37, 11, 0, 0};
        int[] enemy = {700, 50, 90, 30, 6, 10, 40, 15};
        var plain = skill(1, 1);
        assertEquals(9.6, WeaponAttack.damage(plain, attacker, enemy, 538, 700, 700, false), 1e-8);
        attacker[2] = 52;
        assertEquals(148, WeaponAttack.damage(plain, attacker, enemy, 538, 700, 700, false));
        double previous = 0;
        for (int atk = 1; atk <= 680; atk++) {
            attacker[2] = atk;
            double value = WeaponAttack.damage(plain, attacker, enemy, 538, 700, 700, false);
            assertEquals(true, value > previous);
            previous = value;
        }
        assertEquals(30, enemy[3]);
        assertEquals(10, enemy[5]);
    }

    @Test
    void verifiedWeaponFormulasAndDamageSources() throws IOException {
        var dir = Path.of(System.getProperty("bs2mc.gameDir", ""));
        assumeTrue(Files.isRegularFile(dir.resolve("Data/Weapons.rvdata2")));
        var game = GameFiles.open(dir, null);
        var skills = SkillData.loadAll(game);
        int[] hero = {1000, 100, 50, 40, 80, 20, 0, 0};
        int[] enemy = {1000, 10, 100, 10, 100, 20, 0, 0};
        int[] ids = {152, 309, 597, 298, 490, 491, 492, 493, 984, 985, 986};
        double[] expected = {530, 360, 540, 360, 50, 130, 50, 410, 30, 30, 30};
        for (int i = 0; i < ids.length; i++) {
            var s = skills.get(ids[i]);
            assertEquals(true, WeaponAttack.special(s), "S" + s.id());
            assertEquals(expected[i], WeaponAttack.damage(s, hero, enemy, 500, 1000, 4000, true), "S" + s.id());
        }
        assertEquals(180, WeaponAttack.damage(skills.get(298), hero, enemy, 500, 1000, 4000, false));
        assertEquals(1800, WeaponAttack.damage(skills.get(309), hero, enemy, 1, 1000, 4000, false));
        assertEquals(180, WeaponAttack.damage(skills.get(597), hero, enemy, 500, 4000, 4000, false));
        assertEquals(280, WeaponAttack.damage(skills.get(587), hero, enemy, 500, 4000, 4000, false));
        assertEquals(200, WeaponAttack.damage(skills.get(591), hero, enemy, 500, 4000, 4000, false));
        assertEquals(260, WeaponAttack.damage(skills.get(286), hero, enemy, 500, 4000, 4000, false));
        hero[2] = 18;
        enemy[3] = 30;
        double dagger = WeaponAttack.damage(skills.get(347), hero, enemy, 500, 700, 700, false);
        assertEquals(24.3, 2 * dagger, 1e-8);
        for (Object item : (List<?>) game.loadData("Weapons")) if (item instanceof RObject weapon) {
            int id = WeaponAttack.skillId(weapon.s("note"));
            assertEquals(id, WeaponAttack.resolve(skills.get(id), skills.get(1)).id());
        }
    }
}
