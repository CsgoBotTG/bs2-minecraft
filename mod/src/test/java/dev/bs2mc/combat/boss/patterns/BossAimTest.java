package dev.bs2mc.combat.boss.patterns;

import dev.bs2mc.combat.BossMoves;
import dev.bs2mc.combat.BossMoves.Plan;
import dev.bs2mc.data.GameFiles;
import dev.bs2mc.data.SkillData;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Random;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

class BossAimTest {
    private static boolean covers(Plan p, double x, double z) {
        return p.parts().stream().anyMatch(q -> q.zone().contains(x, z, .225));
    }

    @Test void missesCanOnlyBeReplacedWithAnEscapableLockedWarning() throws IOException {
        Path dir = Path.of(System.getProperty("bs2mc.gameDir", ""));
        assumeTrue(Files.isDirectory(dir.resolve("Data")));
        var skills = SkillData.loadAll(GameFiles.open(dir, null));
        for (int id : new int[]{24,403,687,764,25,30,144,461,581,691,728,907,911,943,531,748,776,942}) {
            var s = skills.get(id);
            int changed = 0;
            for (int i = 0; i < 72; i++) {
                double angle = Math.toRadians(i * 5), dx = Math.cos(angle), dz = Math.sin(angle);
                int phase = i % 2;
                double tx = 3 + 10 * dx, tz = -7 + 10 * dz;
                var base = BossMoves.plan(BossMoves.family(s), s, 3, -7, .6, tx, tz, new Random(i * 523582L),
                        (a, max) -> max, (x, z) -> true, phase);
                var aimed = BossAim.align(base, phase, 3, -7, tx, tz, .225, (a, max) -> max, (x, z) -> true);
                if (covers(base, tx, tz)) assertSame(base, aimed);
                if (base == aimed) continue;
                changed++;
                assertTrue(covers(aimed, tx, tz));
                assertTrue(!covers(aimed, tx - dz * 1.5, tz + dx * 1.5) || !covers(aimed, tx + dz * 1.5, tz - dx * 1.5));
                assertEquals(base.cap(), aimed.cap());
                assertEquals(base.windup(), aimed.windup());
                assertEquals(base.parts().size(), aimed.parts().size());
                for (int j = 0; j < base.parts().size(); j++) {
                    assertEquals(base.parts().get(j).at(), aimed.parts().get(j).at());
                    assertEquals(base.parts().get(j).zone().width(), aimed.parts().get(j).zone().width());
                }
                // A hole halfway across the escape, even with room at its far end.
                assertSame(base, BossAim.align(base, phase, 3, -7, tx, tz, .225,
                        (a, max) -> max, (x, z) -> Math.abs(Math.hypot(x-tx, z-tz) - .75) > .1));
                if (base.family() != BossMoves.Family.LATTICE)
                    assertSame(base, BossAim.align(base, phase, 3, -7, tx, tz, .225, (a, max) -> 2, (x, z) -> true));
            }
            assertTrue(changed > 0, "no changes S" + id);
        }
    }
}
