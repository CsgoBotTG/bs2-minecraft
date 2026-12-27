package dev.bs2mc.combat.boss.patterns;

import dev.bs2mc.combat.BossMoves;
import dev.bs2mc.combat.BossMoves.Plan;
import dev.bs2mc.combat.boss.patterns.BossSpread.Spot;
import dev.bs2mc.data.GameFiles;
import dev.bs2mc.data.SkillData;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

class BossSpreadTest {
    private static SkillData skill(int id) throws IOException {
        Path dir = Path.of(System.getProperty("bs2mc.gameDir", ""));
        assumeTrue(Files.isDirectory(dir.resolve("Data")));
        return SkillData.loadAll(GameFiles.open(dir, null)).get(id);
    }

    private static Plan prepare(SkillData s, int phase) {
        return BossMoves.plan(BossMoves.family(s), s, 0, 0, .6, 8, 0, new Random(2),
                (a, m) -> m, (x, z) -> true, phase);
    }

    private static boolean marked(Plan p, Spot s) {
        return p.parts().stream().anyMatch(part -> part.zone().x() == s.x() && part.zone().z() == s.z());
    }

    @Test void scopesChooseDifferentPlayersWithoutChangingCadence() throws IOException {
        var spots = List.of(new Spot(0, 10), new Spot(-10, 0), new Spot(0, -10));
        for (int id : new int[]{133, 142, 29, 300, 11, 957}) {
            var s = skill(id);
            for (int phase : new int[]{0, 1, 2}) {
                var base = prepare(s, phase);
                int limit = BossSpread.targets(base, s);
                assertEquals(s.scope() == 2 ? base.parts().size() : s.scope() - 2, limit);
                var group = BossSpread.place(base, limit, 8, 0, spots);
                assertTrue(marked(group, new Spot(8, 0)));
                assertEquals(Math.min(3, limit - 1), spots.stream().filter(spot -> marked(group, spot)).count());
                assertEquals(base.parts().size(), group.parts().size());
                assertEquals(base.length(), group.length());
                assertEquals(base.cap(), group.cap());
                assertEquals(base.certain(), group.certain());
                for (int i = 0; i < base.parts().size(); i++) {
                    assertEquals(base.parts().get(i).at(), group.parts().get(i).at());
                    assertEquals(base.parts().get(i).zone().radius(), group.parts().get(i).zone().radius());
                }
            }
        }
    }

    @Test void noNewOverlapOrSoloChanges() throws IOException {
        var base = prepare(skill(29), 1);
        assertSame(base, BossSpread.place(base, 4, 8, 0, List.of()));
        assertSame(base, BossSpread.place(base, 4, 8, 0, List.of(new Spot(6, 0))));
        var other = new Spot(-10, 0);
        var near = new Spot(-9, 1);
        var group = BossSpread.place(base, 4, 8, 0, List.of(other, near));
        assertTrue(marked(group, other));
        assertFalse(marked(group, near));
    }

    @Test void singleTargetAndOtherShapesStayIntact() throws IOException {
        var base = prepare(skill(29), 0);
        assertEquals(1, BossSpread.targets(base, skill(851)));
        var volley = skill(419);
        assertEquals(1, BossSpread.targets(prepare(volley, 1), volley));
    }
}
