package dev.bs2mc.combat.progression;

import dev.bs2mc.data.GameFiles;
import dev.bs2mc.data.SkillData;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

class WeaponSweepTest {
    @Test
    void radiusUsesTheOtherBodyAndStopsBeforeASecondRing() {
        assertTrue(WeaponSweep.reaches(3 * 3, .8));
        assertFalse(WeaponSweep.reaches(3.01 * 3.01, .8));
        assertTrue(WeaponSweep.reaches(3.5 * 3.5, 2));
        assertFalse(WeaponSweep.reaches(5 * 5, 1));
    }

    @Test
    void aSingleOriginForAllContactsOfOnePlayerButNotTheirPartner() {
        var gate = new WeaponSweep<String>();
        var ball = new SkillData(131, "", 1, "1", 0, 1, 2, 0, 1, "");
        assertTrue(gate.begin("a", 12, ball));
        assertFalse(gate.begin("a", 12, ball));
        assertTrue(gate.begin("b", 12, ball));
        assertTrue(gate.begin("a", 13, ball));
        assertFalse(gate.begin("a", 14, null));
        assertFalse(gate.begin("a", 14, ball));
    }

    @Test
    void realReplacementsOnly() throws IOException {
        var dir = Path.of(System.getProperty("bs2mc.gameDir", ""));
        assumeTrue(Files.isRegularFile(dir.resolve("Data/Skills.rvdata2")));
        var s = SkillData.loadAll(GameFiles.open(dir, null));
        var gate = new WeaponSweep<String>();
        assertTrue(gate.begin("a", 10, s.get(131)));
        assertTrue(gate.begin("a", 11, s.get(967)));
        assertFalse(gate.begin("a", 12, s.get(842)));
        assertFalse(gate.begin("a", 13, s.get(496)));
        assertFalse(gate.begin("a", 14, s.get(1)));
    }
}
