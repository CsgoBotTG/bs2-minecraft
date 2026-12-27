package dev.bs2mc.combat.progression;

import dev.bs2mc.data.GameFiles;
import dev.bs2mc.data.SkillData;
import dev.bs2mc.data.StateData;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

class CurseTest {
    static GameFiles game() throws IOException {
        var dir = Path.of(System.getProperty("bs2mc.gameDir", ""));
        assumeTrue(Files.isRegularFile(dir.resolve("Data/Enemies.rvdata2")));
        return GameFiles.open(dir, null);
    }

    @Test
    void onlyHpEffectsOfKnownOffensiveSkills() {
        var s = new SkillData(841, "", 1, "0", 0, 0, 1, 0, 1, "", List.of(
                new SkillData.Effect(12, 1, -.5, 0), new SkillData.Effect(11, 1, .5, 0)));
        assertEquals(0, SpellDamage.hpCut(s, 10000));
        assertEquals(0, SpellDamage.hpCut(null, 10000));
    }

    @Test
    void swampRainWaveAndBisectionIgnoreTheZeroBaseAndDoNotDoubleScythes() throws IOException {
        var spells = SkillData.loadAll(game());
        assertEquals(300, SpellDamage.hpCut(spells.get(841), 10000));
        assertEquals(200, SpellDamage.hpCut(spells.get(842), 10000));
        assertEquals(1500, SpellDamage.hpCut(spells.get(848), 10000));
        assertEquals(500, SpellDamage.hpCut(spells.get(896), 10000));
        assertEquals(500, SpellDamage.hpCut(spells.get(37), 10000));
        assertEquals(0, SpellDamage.hpCut(spells.get(493), 10000));
        assertEquals(0, SpellDamage.hpCut(spells.get(226), 10000));
    }

    @Test
    void immutableBaseImmunityAndTemporaryRecoveryLock() throws IOException {
        var game = game();
        var base = EnemyRates.read(game);
        var states = StateData.loadAll(game);
        assertEquals(.5, EnemyRates.rate(base, 517, 0, List.of(), states::get));
        assertEquals(0, EnemyRates.rate(base, 541, 0, List.of(), states::get));
        assertEquals(0, EnemyRates.rate(base, 517, 0, List.of(143), states::get));
        assertEquals(0, EnemyRates.rate(base, 268, 6, List.of(), states::get));
        assertEquals(1, EnemyRates.rate(base, 268, 3, List.of(), states::get));
        assertEquals(0, EnemyRates.rate(base, 1, 3, List.of(16), states::get));
        assertEquals(5, EnemyRates.rate(base, 1, 3, List.of(151), states::get));
    }
}
