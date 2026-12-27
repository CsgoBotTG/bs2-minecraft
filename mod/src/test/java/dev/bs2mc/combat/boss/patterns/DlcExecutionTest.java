package dev.bs2mc.combat.boss.patterns;

import dev.bs2mc.combat.AttackZone;
import dev.bs2mc.combat.Moves;
import dev.bs2mc.data.EnemyData;
import dev.bs2mc.data.GameFiles;
import dev.bs2mc.data.SkillData;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

class DlcExecutionTest {
    private static SkillData lethal(int id) {
        return new SkillData(id, "", 1, "0", 0, 0, 1, 0, 2, "", List.of(new SkillData.Effect(11, 1, -1, 0)));
    }

    @Test void forcedSkillsAndCountersCannotPickUpTheCardExecution() {
        assertNull(DlcExecution.plan(560, lethal(512), 1, false));
        assertNull(DlcExecution.plan(568, lethal(512), 1, true));
        assertNull(DlcExecution.plan(268, lethal(520), 1, true));
        assertNull(DlcExecution.plan(577, lethal(342), 1, true));
        assertNull(DlcExecution.plan(549, new SkillData(949,"",1,"0",0,0,1,0,1,""),1,true));
    }

    @Test void eachActorLeavesASafeRouteAndOnlyOneContact() throws IOException {
        Path dir = Path.of(System.getProperty("bs2mc.gameDir", ""));
        assumeTrue(Files.isDirectory(dir.resolve("Data")));
        var game = GameFiles.open(dir,null);
        var skills = SkillData.loadAll(game);
        var actors = new TreeSet<String>();
        for (var e : EnemyData.loadAll(game)) if (e != null) for (var action : e.actions()) {
            var s = skills.get(action.skillId());
            var p = DlcExecution.plan(e.id(),s,.5,true);
            if (p == null) continue;
            actors.add(e.id()+"/"+s.id());
            assertFalse(Moves.executes(s));
            assertEquals(1, p.hits());
            assertTrue(p.certain() && p.heavy() && !p.blockable() && !p.follow());
            assertEquals(Moves.RECOVER_CRIMSON, Moves.recoverTime(p));
            var zone = new AttackZone(p.shape(), p.onTarget() ? 4 : 0,0,0,p.radius(),p.half(),p.width());
            assertTrue(zone.contains(4,0,.225));
            assertFalse(zone.contains(-1,0,.225));
            assertFalse(zone.contains(4,5,.225));
            if (s.id() == 949) assertTrue(p.onTarget());
            if (s.id() == 512) assertTrue(p.shot());
        }
        assertEquals(Set.of("549/949","560/512","561/512","566/994","568/525"),actors);
    }
}
