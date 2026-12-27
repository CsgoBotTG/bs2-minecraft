package dev.bs2mc.combat.progression;

import dev.bs2mc.data.GameFiles;
import dev.bs2mc.data.RObject;
import dev.bs2mc.data.StateData;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

class WeaponCriticalTest {
    static GameFiles game() throws IOException {
        var dir = Path.of(System.getProperty("bs2mc.gameDir", ""));
        assumeTrue(Files.isRegularFile(dir.resolve("Data/Enemies.rvdata2")));
        return GameFiles.open(dir, null);
    }

    @Test
    void noSkillAndNoEquipment() {
        assertEquals(0, WeaponCritical.chance(null, 1, 0, List.of(), i -> null));
        assertEquals(0, WeaponCritical.cri(List.of(), List.of()));
    }

    @Test
    void classWeaponRingAndCovenantAddOnlyCri() throws IOException {
        var g = game();
        var w = (List<?>) g.loadData("Weapons");
        var a = (List<?>) g.loadData("Armors");
        var hero = (RObject) ((List<?>) g.loadData("Classes")).get(3);
        var pact = (RObject) ((List<?>) g.loadData("Actors")).get(87);
        var states = StateData.loadAll(g);
        assertEquals(.05, WeaponCritical.cri(List.of(hero), List.of()), 1e-8);
        assertEquals(.30, WeaponCritical.cri(List.of(hero,(RObject) w.get(178),(RObject) a.get(93)),List.of()), 1e-8);
        assertEquals(.85, WeaponCritical.cri(List.of(hero, (RObject) w.get(266), pact), List.of()), 1e-8);
        assertEquals(.05, WeaponCritical.cri(List.of(hero, (RObject) w.get(299), (RObject) a.get(138)),List.of()), 1e-8);
        assertEquals(-.50, WeaponCritical.cri(List.of((RObject) w.get(299)), List.of(states.get(200))), 1e-8);
    }

    @Test
    void enemyAndStateImmunityAndCritDisabledSkills() throws IOException {
        var g = game();
        var s = (List<?>) g.loadData("Skills");
        var states = StateData.loadAll(g);
        var rates = EnemyRates.read(g);
        var plain = (RObject) s.get(1);
        assertEquals(.13, WeaponCritical.chance(plain, .05, 0, List.of(), states::get), 1e-8);
        assertEquals(1, WeaponCritical.chance(plain, 1.3, 0, List.of(), states::get));
        assertEquals(0, WeaponCritical.chance(plain, -.5, 0, List.of(), states::get));
        assertEquals(0, WeaponCritical.chance(plain, 1.3, rates.get(98)[8], List.of(), states::get));
        assertEquals(.5, rates.get(556)[1]);
        assertEquals(0, rates.get(556)[8]);
        assertEquals(0, WeaponCritical.chance(plain, 1.3, 0, List.of(65), states::get));
        assertEquals(0, WeaponCritical.chance((RObject) s.get(490), 1, 0, List.of(), states::get));
        assertEquals(0, WeaponCritical.chance((RObject) s.get(984), 1, 0, List.of(), states::get));
    }
}
