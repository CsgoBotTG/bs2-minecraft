package dev.bs2mc.combat;

import static org.junit.jupiter.api.Assertions.*;

import dev.bs2mc.data.SkillData;
import java.util.Random;
import org.junit.jupiter.api.Test;

class BossWaveTest {
    private static BossMoves.Plan plan(int id, int scope, int repeats, boolean floor) {
        var skill = new SkillData(id, "", 1, "a.mat * 5", 20, 2, scope, 0, repeats, "");
        return BossMoves.plan(BossMoves.family(skill), skill, 0, 0, .6, 6, 0,
                new Random(1), (a, max) -> max, (x, z) -> floor);
    }

    @Test
    void clippedRainDoesNotConcentrateMissingCirclesOnOnePlayer() {
        var clipped = plan(29, 6, 1, false);
        var open = plan(29, 6, 1, true);
        assertEquals(4, clipped.cap());
        assertEquals(1, clipped.parts().size());
        assertTrue(open.parts().size() > 1);
        assertEquals(1, clipped.damageHits());
        assertEquals(1, open.damageHits());
        assertTrue(open.canHit(3, false));
        assertFalse(open.canHit(4, false));
    }

    @Test
    void overlappingRaysAreOneContactPerPlayerPerWave() {
        var storm = plan(144, 5, 2, true);
        assertEquals(6, storm.cap());
        assertEquals(5, storm.parts().stream().filter(p -> p.at() == 0 && p.zone().contains(1.0, 0, .3)).count());
        assertTrue(storm.canHit(0, false));
        assertFalse(storm.canHit(1, true));
        assertTrue(storm.canHit(0, false)); // another victim
        var lattice = plan(898, 2, 8, true);
        assertEquals(2, lattice.parts().stream().mapToDouble(BossMoves.Part::at).distinct().count());
        assertTrue(lattice.canHit(1, false));
    }

    @Test
    void singleSpinRetainsItsCombinedDamage() {
        var spin = plan(325, 2, 3, true);
        assertEquals(3, spin.damageHits());
    }
}
