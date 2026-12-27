package dev.bs2mc.combat.progression;

import dev.bs2mc.data.*;
import java.nio.file.*;
import java.util.Set;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

class CounterStanceTest {
    @Test void reactionDoesNotKeepBlackOnTurnTwo() {
        var w = new CounterStance.Window();
        assertTrue(w.available(19354));
        w.spend(19354);
        for (long tick : new long[]{19387, 19418, 19450, 19479}) assertFalse(w.available(tick));
        w.nextAction();
        assertTrue(w.available(19480));
        w.spend(19480);
        w.nextAction();
        assertFalse(w.available(19497));
        assertTrue(w.available(19498));
        w.reset();
        assertTrue(w.available(0));
    }

    @Test void singleBlockableReply() {
        var p = CounterStance.plan(true, .5, false);
        assertEquals(1, p.hits());
        assertTrue(p.blockable());
        assertFalse(CounterStance.plan(true, .5, true).blockable());
        assertEquals(0, CounterStance.response(.5, Set.of(), i -> null, .5));
    }

    @Test void physicalOnlyAndHighestSkill() throws Exception {
        var path = Path.of(System.getProperty("bs2mc.gameDir", ""));
        assumeTrue(Files.isDirectory(path.resolve("Data")));
        var g = GameFiles.open(path, null);
        var s = SkillData.loadAll(g);
        var z = StateData.loadAll(g);
        assertTrue(CounterStance.physical(s.get(1)));
        assertFalse(CounterStance.physical(s.get(28)));
        assertEquals(1, CounterStance.response(0, Set.of(20), z::get, .99));
        assertEquals(0, CounterStance.response(0, Set.of(20, 7), z::get, .1));
        assertEquals(939, CounterStance.response(0, Set.of(202, 151), z::get, .1));
        assertEquals(.5, EnemyRates.read(g).get(556)[1]);
    }
}
