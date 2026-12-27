package dev.bs2mc.combat.boss.patterns;

import dev.bs2mc.combat.AttackZone;
import dev.bs2mc.combat.BossMoves;
import dev.bs2mc.combat.Moves;
import dev.bs2mc.combat.boss.decision.BossDecision;
import dev.bs2mc.data.EnemyData;
import dev.bs2mc.data.GameFiles;
import dev.bs2mc.data.SkillData;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

class BossTechniqueTest {
    @Test void completedCutsCycleAndDoNotAffectTheOpeningEncounter() throws IOException {
        var path = Path.of(System.getProperty("bs2mc.gameDir", ""));
        assumeTrue(Files.isDirectory(path.resolve("Data")));
        var skills = SkillData.loadAll(GameFiles.open(path,null));
        var blade = skills.get(350);
        for (int e : new int[]{25,217}) {
            Set<Integer> states = Set.of();
            for (int id : new int[]{350,351,352,350}) {
                var attack = BossTechnique.variant(e,blade,states,skills::get);
                assertEquals(id,attack.id());
                var rider = BossTechnique.rider(e,attack,skills::get);
                assertNotNull(rider);
                int mark = rider.addsStates().getFirst().dataId();
                assertEquals(rider.id()-287,mark);
                states = Set.of(mark);
            }
            assertSame(blade,BossTechnique.variant(e,blade,Set.of(66,67,68),skills::get));
            assertSame(blade,BossTechnique.variant(e,blade,Set.of(66),id->null));
        }
        assertSame(blade,BossTechnique.variant(326,blade,Set.of(66),skills::get));
        assertNull(BossTechnique.rider(326,blade,skills::get));
    }

    @Test void butcherRiteReleasesFourSeparateCutsOnlyUnderTheActualState() throws IOException {
        var path = Path.of(System.getProperty("bs2mc.gameDir", ""));
        assumeTrue(Files.isDirectory(path.resolve("Data")));
        var skills = SkillData.loadAll(GameFiles.open(path,null));
        int state = skills.get(600).addsStates().getFirst().dataId();
        for (int id : new int[]{596,597}) {
            var original = skills.get(id);
            assertSame(original,BossTechnique.variant(194,original,Set.of(),skills::get));
            var active = BossTechnique.variant(194,original,Set.of(state),skills::get);
            assertEquals(id+2,active.id());
            var p = BossCadence.melee(active,Moves.plan(active,Moves.style(active),true,.6),.6);
            assertEquals(4,BossCadence.series(p) ? p.hits() : BossMoves.flurryLength(active,p));
        }
    }

    @Test void roarReachesOtherwiseUnavailableCharge() throws IOException {
        var path = Path.of(System.getProperty("bs2mc.gameDir", ""));
        assumeTrue(Files.isDirectory(path.resolve("Data")));
        var game = GameFiles.open(path,null);
        var skills = SkillData.loadAll(game);
        var actions = EnemyData.loadAll(game).get(447).actions();
        var rider = BossTechnique.rider(447,skills.get(672),skills::get);
        assertNotNull(rider);
        var state = rider.addsStates().getFirst().dataId();
        assertFalse(BossDecision.retain(BossDecision.pool(actions,3,Set.of(),.4,i->false),673));
        assertTrue(BossDecision.retain(BossDecision.pool(actions,3,Set.of(state),.4,i->false),673));
        var p = BossTechnique.warning(1);
        assertEquals(AttackZone.Shape.SECTOR,p.shape());
        assertTrue(p.blockable() && p.half()<Math.PI/2);
    }
}
