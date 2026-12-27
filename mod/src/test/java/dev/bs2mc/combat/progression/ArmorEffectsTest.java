package dev.bs2mc.combat.progression;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import dev.bs2mc.data.GameFiles;
import dev.bs2mc.data.RObject;
import dev.bs2mc.data.SkillData;
import dev.bs2mc.data.StateData;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;

class ArmorEffectsTest {
    private static SkillData skill(int type, int hit) {
        return new SkillData(1, "hit", type, "10", 0, hit, 1, 0, 1, "");
    }

    @Test
    void classificationsAreBasedOnHitTypeAndNeverModifyRecoveryOrSureHits() {
        assertEquals(6, ArmorEffects.parameter(skill(1, 1)));
        assertEquals(7, ArmorEffects.parameter(skill(5, 2)));
        assertEquals(-1, ArmorEffects.parameter(skill(1, 0)));
        assertEquals(-1, ArmorEffects.parameter(skill(3, 1)));
        assertEquals(7, ArmorEffects.parameter(skill(6, 2)));
        assertEquals(6, ArmorEffects.parameter(skill(2, 1)));
        assertEquals(1, ArmorEffects.incoming(null, skill(1, 1)));
        assertEquals(1, ArmorEffects.guard(null));
        assertEquals(2, ArmorEffects.guardFactor(0));
    }

    @Test
    void ratesCombineMultiplicativelyAndRespectExplicitImmunity() {
        var state = new StateData(1, "", 0, 0, 0, 0, false, 0, "", "", List.of(
                new StateData.Feature(23, 6, .8), new StateData.Feature(23, 6, .5),
                new StateData.Feature(11, 6, 0), new StateData.Feature(23, 7, 0)));
        assertEquals(.4, ArmorEffects.stateRate(state, 6));
        assertEquals(0, ArmorEffects.stateRate(state, 7));
        assertEquals(1, ArmorEffects.stateRate(state, 1));
    }

    @Test
    void realShieldRingWeaponAndCovenant() throws IOException {
        var dir = Path.of(System.getProperty("bs2mc.gameDir", ""));
        assumeTrue(Files.isRegularFile(dir.resolve("Data/Armors.rvdata2")));
        var game = GameFiles.open(dir, null);
        var armor = (List<?>) game.loadData("Armors");
        var weapons = (List<?>) game.loadData("Weapons");
        var actors = (List<?>) game.loadData("Actors");
        assertEquals(.45, ArmorEffects.rate((RObject) weapons.get(243), 6));
        assertEquals(.8, ArmorEffects.rate((RObject) armor.get(82), 6));
        assertEquals(.5, ArmorEffects.rate((RObject) armor.get(58), 7));
        assertEquals(1, ArmorEffects.rate((RObject) armor.get(58), 6));
        assertEquals(2, ArmorEffects.rate((RObject) armor.get(112), 6));
        assertEquals(2, ArmorEffects.rate((RObject) armor.get(112), 7));
        assertEquals(1, ArmorEffects.rate((RObject) armor.get(65), 1));
        double guard = ArmorEffects.rate((RObject) armor.get(51), 1);
        assertEquals(.2, .5 * ArmorEffects.guardFactor(guard), 1e-6);
        assertEquals(1.5, ArmorEffects.rate((RObject) actors.get(29), 1));
        assertEquals(1, ArmorEffects.rate((RObject) actors.get(17), 1));
    }
}
