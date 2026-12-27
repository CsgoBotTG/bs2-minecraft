package dev.bs2mc.guide.practice;

import dev.bs2mc.data.Bs2Game;
import dev.bs2mc.rpg.Hero;
import dev.bs2mc.rpg.Skills;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

class SparringTest {
    @Test void breakTargetAcceptsTheInterruptionAndSurvivesALethalSwing() {
        assumeTrue(Files.isRegularFile(Path.of(System.getProperty("bs2mc.gameDir",""),"Data/Enemies.rvdata2")));
        assertEquals(0.0,Bs2Game.enemy(13).breakRate());
        var target = Bs2Game.enemy(Sparring.opponent(11));
        assertTrue(target.breakRate() > 0);
        assertTrue(target.actions().stream().anyMatch(a -> a.skillId() == 58 && a.conditionType() == 0));
        assertTrue(Bs2Game.state(10).resistsDeath());
    }

    @Test void flameAndSawHaveDistinctCostsAndTheSawReallyGrantsTheArt() {
        assumeTrue(Files.isRegularFile(Path.of(System.getProperty("bs2mc.gameDir",""),"Data/Skills.rvdata2")));
        assertEquals(6,Skills.raw(132).i("mp_cost"));
        assertEquals(10,Skills.raw(117).i("mp_cost"));
        assertTrue(Hero.dbItem('w',222).list("features").stream()
                .anyMatch(v -> v instanceof dev.bs2mc.data.RObject f && f.i("code")==43 && f.i("data_id")==117));
    }
}
