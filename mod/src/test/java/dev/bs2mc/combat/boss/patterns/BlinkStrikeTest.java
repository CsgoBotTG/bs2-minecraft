package dev.bs2mc.combat.boss.patterns;

import dev.bs2mc.combat.AttackZone;
import dev.bs2mc.combat.BossMoves;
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

class BlinkStrikeTest {
    private static BossMoves.Plan original() {
        return new BossMoves.Plan(BossMoves.Family.BLINK_CHAIN,
                List.of(new BossMoves.Part(AttackZone.line(-4,0,0,10,2),0)), 1, false, false,
                true, 1, BossMoves.Motion.BLINK);
    }

    @Test void narrowPassageOnlyUsesVisibleOrigins() {
        var hall = BlinkStrike.arrange(original(),939,0,.6,0,0,(x,z) -> Math.abs(z)<.1 && x<0 && x>=-3.3);
        assertEquals(1, hall.parts().size());
        var strike = hall.parts().getFirst();
        assertEquals(-3.2, strike.zone().x(),.001);
        assertEquals(1.1, strike.zone().width(),.001);
        assertTrue(strike.zone().contains(0,0,.25));
        assertTrue(BlinkStrike.arrange(original(),947,0,.6,0,0,(x,z)->false).parts().isEmpty());
    }

    @Test void laterFormReversesDirectionAndOtherBossesRetainTheirPlans() {
        var base = original();
        var first = BlinkStrike.arrange(base,953,0,.6,0,0,(x,z)->true);
        var late = BlinkStrike.arrange(base,953,1,.6,0,0,(x,z)->true);
        assertEquals(-first.parts().get(1).zone().aim(),late.parts().get(1).zone().aim());
        assertSame(base,BlinkStrike.arrange(base,901,0,.5,0,0,(x,z)->true));
    }

    @Test void realLanceAndSanctionsHaveDistinctAttacksWithOneSharedContact() throws IOException {
        Path path = Path.of(System.getProperty("bs2mc.gameDir", ""));
        assumeTrue(Files.isDirectory(path.resolve("Data")));
        var skills = SkillData.loadAll(GameFiles.open(path,null));
        for (int id : new int[]{939,947,953}) for (int phase : new int[]{0,1}) {
            var s = skills.get(id);
            var base = BossMoves.plan(BossMoves.family(s),s,0,0,.6,5,0,new Random(42),
                    (a,max)->max,(x,z)->true,phase);
            var plan = BlinkStrike.arrange(base,id,phase,.6,5,0,(x,z)->true);
            assertEquals(3,plan.parts().size());
            assertEquals(1,plan.cap());
            assertEquals(base.blockable(),plan.blockable());
            assertEquals(base.certain(),plan.certain());
            assertEquals(3,plan.parts().stream().map(p->p.zone().aim()).distinct().count());
            for (var p : plan.parts()) {
                assertTrue(p.zone().contains(5,0,.225));
                if (id==939) {
                    assertEquals(AttackZone.Shape.LINE,p.zone().shape());
                    assertEquals(22.2,p.zone().radius(),.001);
                } else {
                    assertTrue(plan.heavy());
                    assertEquals(AttackZone.Shape.SECTOR,p.zone().shape());
                    assertFalse(p.zone().contains(5+Math.cos(p.zone().aim())*2,Math.sin(p.zone().aim())*2,.225));
                }
            }
        }
    }
}
