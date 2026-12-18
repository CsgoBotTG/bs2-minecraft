package dev.bs2mc.rpg;

import dev.bs2mc.combat.Formula;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

class AllySkillTest {
    @Test void randomHitsCanRepeatAndStayWithinTheNearestFour() {
        var random = net.minecraft.util.RandomSource.create(123);
        var visible = java.util.List.of(1, 2, 3, 4, 5);
        assertEquals(java.util.List.of(1), Skills.selectTargets(visible, 1, random));
        assertEquals(visible, Skills.selectTargets(visible, 2, random));
        for (int scope = 3; scope <= 6; scope++) {
            assertEquals(java.util.Collections.nCopies(scope - 2, 7),
                    Skills.selectTargets(java.util.List.of(7), scope, random));
            for (int i = 0; i < 50; i++)
                assertFalse(Skills.selectTargets(visible, scope, random).contains(5));
        }
    }

    @Test
    void soulLightUsesCasterMagicAndRecipientRecovery() {
        assumeTrue(Files.isRegularFile(Path.of(System.getProperty("bs2mc.gameDir", ""), "Data", "Skills.rvdata2")));
        var skill = Skills.raw(15);
        assertEquals(8, skill.i("scope"));
        assertEquals(12, skill.i("mp_cost"));
        assertEquals(37, skill.i("animation_id"));
        var formula = Formula.parse(skill.o("damage").s("formula"));
        int[] caster = {400, 40, 4, 5, 15, 7, 1, 1};
        int[] ally = {800, 20, 6, 8, 2, 3, 5, 4};
        assertEquals(90, Skills.recovery(formula, caster, ally, 1));
        assertEquals(67, Skills.recovery(formula, caster, ally, 0.75));
        assertEquals(0, Skills.recovery(formula, caster, ally, 0));
        assertEquals(12, Skills.recovery(formula, ally, caster, 1));
    }
}
