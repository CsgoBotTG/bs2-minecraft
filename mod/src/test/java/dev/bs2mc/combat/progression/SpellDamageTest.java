package dev.bs2mc.combat.progression;

import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import dev.bs2mc.data.GameFiles;
import dev.bs2mc.data.SkillData;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;

class SpellDamageTest {
    private final int[] caster = {6680,205,201,122,281,150,0,0};
    private final int[] duel = {950000,9999,999,990,999,990,0,0};

    private static List<SkillData> spells() throws IOException {
        var dir = Path.of(System.getProperty("bs2mc.gameDir", ""));
        assumeTrue(Files.isRegularFile(dir.resolve("Data/Skills.rvdata2")));
        return SkillData.loadAll(GameFiles.open(dir, null));
    }

    @Test
    void earlyDamageIsUnchangedAndLateDefenseStillMatters() {
        var arrow = new SkillData(14,"",1,"a.mat * 5 - b.mdf * 2",20,2,1,0,1,"");
        caster[4] = 37;
        int[] opening = {180,50,55,10,6,10,12,8};
        assertEquals(165, SpellDamage.base(arrow, caster, opening, 94, 180, 180));
        double prior = 0;
        for (int mat : new int[]{183, 281, 410, 713}) {
            caster[4] = mat;
            double value = SpellDamage.base(arrow, caster, duel, 100, 1000, 1000);
            assertTrue(value > prior);
            prior = value;
        }
        assertEquals(990,duel[5]);
        assertEquals(0, SpellDamage.hpCut(arrow, 9999));
    }

    @Test
    void exclusionsKeepHpHealingMpAndUnknownRubyOnTheirExistingPath() {
        for (var s : List.of(new SkillData(1,"",1,"a.atk*4-b.def*2",0,1,1,0,1,""),
                new SkillData(153,"",1,"a.mat*4-b.mdf*2 + b.hp",0,2,1,0,1,""),
                new SkillData(14,"",3,"a.mat*5-b.mdf*2",0,2,1,0,1,""),
                new SkillData(14,"",6,"a.mat*5-b.mdf*2",0,2,1,0,1,"")))
            assertFalse(SpellDamage.applies(s));
    }

    @Test
    void currentHpAndMpScrollsUseActualPoolsAndDoNotMultiplyRepeats() throws IOException {
        var s = spells();
        int[] target = {1000,0,1,1,1,12,1,1};
        assertEquals(2200, SpellDamage.base(s.get(153), caster, target, 10, 400, 6000));
        assertEquals(1100, SpellDamage.base(s.get(838), caster, target, 205, 400, 6000));
        assertEquals(11000, SpellDamage.base(s.get(838), caster, target, 0, 400, 6000));
        assertEquals(2, s.get(840).repeats());
        assertEquals(2200, SpellDamage.base(s.get(840), caster, target, 5, 3000, 6000));
        assertEquals(3300, SpellDamage.base(s.get(840), caster, target, 5, 1, 6000));
        assertEquals(50, SpellDamage.hpCut(s.get(244), 1000));
        assertEquals(0, SpellDamage.hpCut(s.get(490), 1000));
    }

    @Test
    void frostbiteAndWeaponArtRetainTheirOwnStatDependencies() throws IOException {
        var s = spells();
        assertTrue(SpellDamage.applies(s.get(589)));
        double normal = SpellDamage.base(s.get(142), caster, duel, 100, 1000, 1000);
        duel[5] = 792;
        assertTrue(SpellDamage.base(s.get(142), caster, duel, 100, 1000, 1000) > normal);
        assertTrue(SpellDamage.base(s.get(141), caster, duel, 100, 1000, 1000) > 0);
        assertFalse(SpellDamage.applies(s.get(427)));
    }

    @Test
    void weaponArtsRetainSpeedScalingAndDoNotMultiplyHits() throws IOException {
        var s = spells();
        assertFalse(SpellDamage.applies(s.get(1)));
        assertFalse(SpellDamage.applies(s.get(152)));
        assertFalse(SpellDamage.applies(s.get(298)));
        int[] target = {500,50,12,10,0,10,0,0};
        assertEquals(784, SpellDamage.base(s.get(105), caster, target, 0, 500, 500));
        assertEquals(9, s.get(125).repeats());
        assertEquals(402. * 402 / (4 * 1980), SpellDamage.base(s.get(125), caster, duel, 0, 100, 1000));
        double still = SpellDamage.base(s.get(108), caster, duel, 0, 100, 1000);
        caster[6] = 100;
        assertTrue(SpellDamage.base(s.get(108), caster, duel, 0, 100, 1000) > still);
        assertEquals(990, duel[3]);
    }
}
