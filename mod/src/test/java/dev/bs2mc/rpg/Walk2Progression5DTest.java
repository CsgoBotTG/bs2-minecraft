package dev.bs2mc.rpg;

import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import dev.bs2mc.combat.Formula;
import dev.bs2mc.combat.progression.Riposte;
import dev.bs2mc.combat.progression.WeaponAttack;
import dev.bs2mc.data.Bs2Game;
import dev.bs2mc.data.RObject;
import dev.bs2mc.entity.Bs2Enemy;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class Walk2Progression5DTest {
    @BeforeEach
    void game() {
        assumeTrue(Files.isRegularFile(Path.of(System.getProperty("bs2mc.gameDir", ""), "Data/Actors.rvdata2")));
    }

    @Test
    void theMagesStartingStaffAndDemonCatalystHaveOppositePrices() {
        var missile = Skills.raw(14);
        var staff = Hero.dbItem('w', 167);
        var ring = Hero.dbItem('a', 137);
        var bill = Hero.dbActor(21);
        assertEquals(6, missile.i("mp_cost"));
        assertEquals(3, cost(missile, staff));
        assertEquals(1, cost(missile, staff, bill));
        assertEquals(6, cost(missile, staff, ring));
        assertEquals(3, cost(missile, staff, bill, ring));
        assertEquals(0, cost(missile, Hero.dbItem('w', 177)));
        assertEquals(12, cost(missile, Hero.dbItem('w', 391)));
        assertEquals(18, cost(missile, Hero.dbItem('w', 396)));
        assertEquals(0, Skills.mpCost(missile, Skills.specialRate(List.of(ring), List.of(Bs2Game.state(223)), 4)));
        assertEquals(6, missile.i("mp_cost"), "a previous caster changed the shared skill");
    }

    private static int cost(RObject skill, RObject... gear) {
        return Skills.mpCost(skill, Skills.specialRate(List.of(gear), List.of(), 4));
    }

    private static int[] knight(int paid, int weapon, int level) {
        var d = new Hero.Data();
        d.actor = 2;
        d.level = 1;
        while (d.level < Hero.maxLevel(d.actor) && Hero.expFor(2, d.level + 1) <= paid) d.level++;
        assertEquals(level, d.level);
        return Hero.params(d, new int[]{weapon, 51, 25, 17, 0, 0, 0, 0});
    }

    private static int rewards(int... enemies) {
        int total = 0;
        for (int id : enemies) total += Bs2Game.enemy(id).gold();
        return total;
    }

    // One unmodified contact before variance. No stagger, backstab or group scaling.
    private static int mistakes(int[] hero, int enemy, int skill) {
        double damage = Formula.parse(Bs2Game.skill(skill).formula()).eval(Bs2Game.enemy(enemy).params(), hero);
        return (int) Math.ceil(hero[0] / damage);
    }

    private static int swings(int[] hero, int enemy) {
        var target = Bs2Game.enemy(enemy).params();
        double hit = WeaponAttack.damage(Bs2Game.skill(1), hero, target, hero[0], target[0], target[0], false);
        return (int) Math.ceil(target[0] / hit);
    }

    @Test
    void forestDetourAndClearingTheCityPair() {
        int road = rewards(1, 1, 3, 5, 184);
        int forest = rewards(8, 8, 8, 8, 8, 9, 5) + 400; // 53/e27, I37 via CE21
        assertEquals(2458, forest);
        assertEquals(714, Hero.expFor(2, 13) - road - forest);
        var hit = Formula.parse(Bs2Game.skill(58).formula());
        var first = Bs2Game.enemy(13).params();
        var second = Bs2Game.enemy(14).params();
        var roadGear = knight(road, 102, 11);
        assertEquals(94, hit.eval(first, roadGear));
        assertEquals(61, hit.eval(second, roadGear));
        var forestGear = knight(road + forest, 103, 12);
        assertEquals(80, hit.eval(first, forestGear));
        assertEquals(47, hit.eval(second, forestGear));
        var afterDodo = knight(road + rewards(13, 14, 195, 199, 164), 103, 41);
        assertTrue(hit.eval(first, afterDodo) <= 0);
        assertTrue(hit.eval(second, afterDodo) <= 0);
    }

    @Test
    void libraryPurchasesFollowEachEncounterOnceAndOnlyCountFinalForms() {
        var start = knight(0, 101, 1);
        assertEquals(638, start[0]);
        assertEquals(9, swings(start, 5));
        assertEquals(3, mistakes(start, 5, 57));
        assertEquals(2, swings(start, 1));
        var direct = knight(rewards(184), 101, 10);
        assertEquals(1, swings(direct, 1));
        int opening = rewards(1, 1, 3, 5, 184); // 51/e13–16 and 52/e23
        var route = knight(opening, 102, 11); // one I26 at 2/e27
        assertEquals(4, swings(route, 13) + swings(route, 14));
        assertEquals(1, mistakes(route, 247, 461));
        int city = opening + rewards(13, 14); // 5/e117
        assertEquals(1036, Hero.expFor(2, 12) - city);
        var explorer = knight(city, 103, 11); // three more I26 at 5/e158
        assertTrue(swings(explorer, 5) < swings(route, 5));
        int tower = city + rewards(195, 199);
        var mid = knight(tower, 103, 30);
        assertEquals(2, mistakes(mid, 247, 461));
        assertEquals(2, mistakes(mid, 164, 412));
        assertEquals(2, mistakes(mid, 252, 265));
        var late = knight(tower + rewards(247, 253), 103, 64);
        var farm = knight(900000, 103, 99);
        assertEquals(2, mistakes(late, 268, 518));
        assertEquals(3, mistakes(farm, 269, 518));
        var dinah = Bs2Game.enemy(268).params();
        var crush = Bs2Game.skill(522);
        double one = Formula.parse(crush.formula()).eval(dinah, late);
        assertEquals(4260, one);
        assertTrue(one < late[0]);
        assertTrue(one * crush.repeats() * (1 - crush.variance() / 100.0) > farm[0],
                "combining both heavy blows leaves even a max-level knight no margin");
        double hp = dinah[0] * Bs2Enemy.K_BOSS;
        assertEquals(25, Math.ceil(hp / Riposte.weaponFloor(dinah, Bs2Enemy.K_BOSS, 2, late, 0)));
        assertEquals(24, Math.ceil(hp / Riposte.weaponFloor(dinah, Bs2Enemy.K_BOSS, 2, farm, 0)));
    }
}
