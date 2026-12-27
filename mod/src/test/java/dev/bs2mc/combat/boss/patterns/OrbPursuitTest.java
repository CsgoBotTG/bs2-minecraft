package dev.bs2mc.combat.boss.patterns;

import dev.bs2mc.combat.AttackZone;
import dev.bs2mc.combat.BossMoves;
import dev.bs2mc.data.EnemyData;
import dev.bs2mc.data.GameFiles;
import dev.bs2mc.data.SkillData;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Random;
import java.util.TreeSet;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

class OrbPursuitTest {
    @Test void walkCanOutrunEverySizeAfterCommitment() {
        for (double radius : new double[]{3.6, 6.2, 3.6*.7, 6.2*.7}) {
            var c = AttackZone.circle(0,0,radius*4/3);
            int lock = OrbPursuit.lockTicks(c.radius());
            assertNull(OrbPursuit.advance(c,1,0,lock));
            assertNotNull(OrbPursuit.advance(c,1,0,lock+1));
            assertFalse(c.contains((lock-4)*.2,0,.3));
        }
    }

    @Test void noTeleportAndNoChangeInFragmentOffsets() {
        var c = AttackZone.circle(0,0,3.6);
        var side = AttackZone.circle(0,4,1.7);
        assertNull(OrbPursuit.advance(c,.1,0,80));
        assertNull(OrbPursuit.advance(c,9,0,80));
        var shift = OrbPursuit.advance(c,1,2,80);
        assertEquals(.36,Math.hypot(shift.x(),shift.z()),1e-9);
        assertEquals(4,shift.apply(side).z()-shift.apply(c).z(),1e-9);
        assertEquals(1.7,shift.apply(side).radius());
    }

    @Test void realOrbsAlwaysUseAnImmediateCentreAndCircularFragments() throws IOException {
        Path dir = Path.of(System.getProperty("bs2mc.gameDir", ""));
        assumeTrue(Files.isDirectory(dir.resolve("Data")));
        var game = GameFiles.open(dir,null);
        var skills = SkillData.loadAll(game);
        var ids = new TreeSet<Integer>();
        for (var e : EnemyData.loadAll(game)) if (e != null) for (var a : e.actions()) {
            var s = skills.get(a.skillId());
            if (BossMoves.family(s) != BossMoves.Family.FAR_ORB) continue;
            ids.add(s.id());
            for (int phase : new int[]{0,1}) {
                var p = BossMoves.plan(BossMoves.Family.FAR_ORB,s,0,0,.6,6,0,new Random(10),
                        (b,m)->m,(x,z)->true,phase);
                assertEquals(0,p.parts().getFirst().at());
                assertTrue(p.parts().stream().allMatch(q->q.zone().shape()==AttackZone.Shape.CIRCLE));
            }
        }
        assertTrue(ids.containsAll(java.util.List.of(79,141,951)));
    }
}
