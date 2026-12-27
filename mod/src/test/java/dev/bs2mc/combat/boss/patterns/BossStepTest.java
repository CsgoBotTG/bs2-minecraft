package dev.bs2mc.combat.boss.patterns;

import dev.bs2mc.data.EnemyData;
import dev.bs2mc.data.GameFiles;
import dev.bs2mc.data.SkillData;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Random;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

class BossStepTest {
    @Test void onlyBesideOrBehindAndAlwaysOutsideTheBody() {
        var rng = new Random(621);
        for (int i = 0; i < 300; i++) {
            double yaw = i * .17;
            var spot = BossStep.find(8, -19, yaw, 1.5, 4.0 / 3, rng, (x,z) -> true);
            assertNotNull(spot);
            double dx = spot.x() - 8, dz = spot.z() + 19;
            double d = (Math.hypot(dx, dz) - 1.5) * .75;
            assertTrue(d >= 2.2 && d <= 3.4);
            assertTrue(dx * Math.cos(yaw) + dz * Math.sin(yaw) <= 0);
        }
    }

    @Test void noBlindFallbackOrUnboundedSearch() {
        var tries = new AtomicInteger();
        assertNull(BossStep.find(0, 0, .8, 1, 1, new Random(1), (x,z) -> tries.incrementAndGet() > 14));
        assertEquals(14, tries.get());
        tries.set(0);
        assertNotNull(BossStep.find(0, 0, .8, 1, 1, new Random(1), (x,z) -> tries.incrementAndGet() == 3));
        assertEquals(3, tries.get());
    }

    @Test void keepScriptedAndOffensiveActionsSeparate() throws IOException {
        Path path = Path.of(System.getProperty("bs2mc.gameDir", ""));
        assumeTrue(Files.isDirectory(path.resolve("Data")));
        var game = GameFiles.open(path, null);
        var skills = SkillData.loadAll(game);
        var steps = new TreeSet<Integer>();
        for (var enemy : EnemyData.loadAll(game)) if (enemy != null) for (var action : enemy.actions()) {
            var skill = skills.get(action.skillId());
            if (BossStep.available(enemy.id(), skill, true)) steps.add(skill.id());
            assertFalse(BossStep.available(enemy.id(), skill, false));
        }
        assertEquals(Set.of(12,87,107,234,526,530,648,690), steps);
        for (int id : Set.of(184,185,268,269)) assertFalse(BossStep.available(id, skills.get(12), true));
        for (int id : Set.of(527,830,972,980)) assertFalse(BossStep.available(528, skills.get(id), true));
    }
}
