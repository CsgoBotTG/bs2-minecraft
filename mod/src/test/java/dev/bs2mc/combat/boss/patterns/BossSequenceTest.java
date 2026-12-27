package dev.bs2mc.combat.boss.patterns;

import dev.bs2mc.combat.AttackZone;
import dev.bs2mc.combat.BossMoves;
import dev.bs2mc.combat.Moves;
import dev.bs2mc.data.EnemyData;
import dev.bs2mc.data.GameFiles;
import dev.bs2mc.data.SkillData;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;
import java.util.TreeSet;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

class BossSequenceTest {
    private static SkillData skill(int id, int hits) {
        return new SkillData(id, "", 1, "a.atk * 5", 0, 0, 1, 0, hits, "");
    }

    @Test void alternateSidesDoNotTrackOrCloseTheBack() {
        var s = skill(61, 3);
        var first = BossSequence.CUTS.plan(s, 0, 0, 1, 5, 0, 0, (x,z) -> true);
        var last = BossSequence.CUTS.plan(s, 0, 0, 1, 5, 0, 1, (x,z) -> true);
        assertEquals(3, first.parts().size());
        assertEquals(-first.parts().getFirst().zone().aim(), last.parts().getFirst().zone().aim());
        for (var p : first.parts()) {
            assertTrue(p.zone().contains(5, 0, .25));
            assertFalse(p.zone().contains(-2, 0, .25));
        }
        assertFalse(first.parts().getFirst().zone().contains(2, -2, .25));
        assertFalse(first.parts().get(1).zone().contains(2, 2, .25));
    }

    @Test void blockedMarksAreDroppedWithoutStackingDamage() {
        var s = skill(465, 5);
        var clipped = BossSequence.TRAIL.plan(s, 0, 0, 1, 5, 0, 1, (x,z) -> Math.abs(z) < .5);
        assertEquals(1, clipped.parts().size());
        assertEquals(1, clipped.cap());
        assertEquals(1, clipped.damageHits());
        var empty = BossSequence.RING.plan(s, 0, 0, 1, 5, 0, 0, (x,z) -> false);
        assertTrue(empty.parts().isEmpty());
        assertNull(BossSequence.of(560, skill(431, 6)));
        assertNull(BossSequence.of(567, skill(773, 4)));
        assertNull(BossSequence.of(268, skill(465, 5)));
    }

    @Test void onlyUnassignedSureHitsKeepGuardAndRepeatBudget() throws IOException {
        Path path = Path.of(System.getProperty("bs2mc.gameDir", ""));
        assumeTrue(Files.isDirectory(path.resolve("Data")));
        var game = GameFiles.open(path, null);
        var skills = SkillData.loadAll(game);
        var covered = new TreeSet<Integer>();
        for (var e : EnemyData.loadAll(game)) if (e != null) for (var action : e.actions()) {
            var s = skills.get(action.skillId());
            var sequence = BossSequence.of(e.id(), s);
            if (sequence == null) continue;
            covered.add(s.id());
            assertNull(BossMoves.family(s));
            var ordinary = Moves.plan(s, Moves.style(s), true, 1);
            assertEquals(AttackZone.Shape.CIRCLE, ordinary.shape());
            assertTrue(ordinary.blockable() && ordinary.certain());
            assertTrue(sequence.ordinary(ordinary, 1).radius() < ordinary.radius());
            for (int phase : new int[]{0,1,2}) {
                var p = sequence.plan(s, 0, 0, 1, 5, 0, phase, (x,z) -> true);
                assertEquals(ordinary.hits(), p.cap());
                assertEquals(p.cap(), p.parts().size());
                assertEquals(1, p.damageHits());
                assertTrue(p.certain() && p.blockable());
                assertTrue(p.parts().getFirst().zone().contains(5, 0, .25));
                double prior = -1;
                for (var part : p.parts()) {
                    assertTrue(part.at() - prior >= .8);
                    prior = part.at();
                }
            }
        }
        assertEquals(Set.of(61,402,704,723,266,431,437,716,773,299,465,774,814,817,
                319,439,468,999,268,331,552,565,762,765,929), covered);
    }
}
