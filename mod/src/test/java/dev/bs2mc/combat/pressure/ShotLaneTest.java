package dev.bs2mc.combat.pressure;

import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import dev.bs2mc.combat.AttackZone;
import dev.bs2mc.combat.BossMoves.Family;
import dev.bs2mc.combat.Moves;
import dev.bs2mc.data.GameFiles;
import dev.bs2mc.data.SkillData;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;

class ShotLaneTest {
    @Test
    void certainLinesStopTurningWhileDodgeInvulnerabilityRemainsDisabled() throws IOException {
        var path = Path.of(System.getProperty("bs2mc.gameDir", ""));
        assumeTrue(Files.isDirectory(path.resolve("Data")));
        var skills = SkillData.loadAll(GameFiles.open(path, null));
        for (int id : new int[]{18, 19, 554, 782}) {
            var skill = skills.get(id);
            var plan = Moves.plan(skill, Moves.style(skill), false, .5);
            assertTrue(plan.certain() && plan.shot(), "S" + id);
            assertTrue(ShotLane.tracks(plan, .6, true));
            assertFalse(ShotLane.tracks(plan, .55, true));
            assertTrue(ShotLane.tracks(plan, 0, false));
        }
    }

    @Test
    void lateCoverCanOnlyShortenTheWarning() {
        var shot = AttackZone.line(1, 2, 0, 12, 1.1);
        assertTrue(shot.contains(8, 2, .3));
        var closed = ShotLane.limit(shot, 3.5);
        assertFalse(closed.contains(8, 2, .3));
        assertTrue(closed.contains(4, 2, .3));
        assertSame(closed, ShotLane.limit(closed, 20));
        assertTrue(ShotLane.direct(Family.VOLLEY));
        assertTrue(ShotLane.direct(Family.STAR_SPIN));
        assertFalse(ShotLane.direct(Family.LATTICE));
        assertFalse(ShotLane.direct(Family.CHARGE));
    }
}
