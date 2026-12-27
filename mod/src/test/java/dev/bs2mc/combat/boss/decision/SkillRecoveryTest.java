package dev.bs2mc.combat.boss.decision;

import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;
import dev.bs2mc.data.*;
import java.nio.file.*;
import java.util.Set;
import org.junit.jupiter.api.Test;

class SkillRecoveryTest {
    @Test void notes() {
        assertEquals(90, SkillRecovery.ticks("<クールタイム： 3 >"));
        assertEquals(0, SkillRecovery.ticks(null));
        assertEquals(0, SkillRecovery.ticks("<クールタイム:-1>"));
    }

    @Test void edithCanAttackAgainBetweenFlights() throws Exception {
        var path = Path.of(System.getProperty("bs2mc.gameDir", ""));
        assumeTrue(Files.isDirectory(path.resolve("Data")));
        var game = GameFiles.open(path, null);
        var actions = EnemyData.loadAll(game).get(195).actions();
        var timer = new SkillRecovery();
        timer.start(SkillData.loadAll(game).get(280), 100);
        var attacks = BossDecision.pool(timer.filter(actions, 189), 11, Set.of(71, 42), .35, i -> false);
        assertEquals(Set.of(269, 278, 279), attacks.stream().map(EnemyData.Action::skillId).collect(java.util.stream.Collectors.toSet()));
        assertSame(actions, new SkillRecovery().filter(actions, 160));
        assertSame(actions, timer.filter(actions, 190));
    }
}
