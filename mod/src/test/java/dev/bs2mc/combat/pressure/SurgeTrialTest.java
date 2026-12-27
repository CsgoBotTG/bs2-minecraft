package dev.bs2mc.combat.pressure;

import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import dev.bs2mc.combat.Moves;
import dev.bs2mc.combat.PlayerCombat;
import dev.bs2mc.data.EnemyData;
import dev.bs2mc.data.GameFiles;
import dev.bs2mc.data.SkillData;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.Random;
import org.junit.jupiter.api.Test;

/** One action per enemy, admitting up to two at a time. Assume every swing reaches a stationary target. */
class SurgeTrialTest {
    private static final int GAP = PlayerCombat.EVADE_COOLDOWN;
    private static final int TRIALS = 1000;

    @Test
    void earlierWarningsAndLongerWindupsAreNeverPulledForward() {
        assertEquals(9, PairedTempo.impact(0, 0, 9, 10, GAP));
        assertEquals(9, PairedTempo.impact(2, 0, 9, -1, GAP));
        assertEquals(15, PairedTempo.impact(1, 0, 9, 10, GAP));
        assertEquals(25, PairedTempo.impact(2, 0, 9, 10, GAP));
        assertEquals(15, PairedTempo.impact(2, 0, 9, 80, GAP));
        assertEquals(32, PairedTempo.impact(4, 0, 32, 10, GAP));
    }

    @Test
    void overlappingChains() throws IOException {
        var dir = Path.of(System.getProperty("bs2mc.gameDir", ""));
        assumeTrue(Files.isDirectory(dir.resolve("Data")));
        var db = GameFiles.open(dir, null);
        var skills = SkillData.loadAll(db);
        var enemies = EnemyData.loadAll(db);
        // T55 and T175 isolate the two skeletons and two dogs respectively, not the rest of the troop.
        for (int[] group : new int[][]{{22, 15, 70, 2}, {23, 15, 70, 3}, {55, 31, 111, 2},
                {167, 126, 67, 3}, {175, 11, 65, 2}}) {
            var e = enemies.get(group[1]);
            var s = skills.get(group[2]);
            assertTrue(e.actions().stream().anyMatch(a -> a.skillId() == s.id()));
            var p = Moves.plan(s, Moves.style(s), false, .5);
            int len = PatrolSeries.swings(s, p);
            assertTrue(len >= 2);
            var base = new Totals();
            var paired = new Totals();
            for (int seed = 0; seed < TRIALS; seed++) {
                var rng = new Random(100003L * seed);
                int[][] delays = new int[group[3]][len];
                for (var row : delays) {
                    double t = Moves.windupTime(s, Moves.style(s), e.agi()) * Moves.beat(p, false, rng);
                    row[0] = (int) Math.ceil(20 * Math.max(Moves.MIN_WINDUP, Moves.openingTime(p, false, false, t)));
                    for (int i = 1; i < len; i++) {
                        double beat = (.42 + rng.nextDouble() * .18) * Moves.beat(p, true, rng);
                        row[i] = (int) Math.ceil(20 * Math.max(Moves.MIN_COMBO_WINDUP, beat));
                    }
                }
                base.record(delays, false);
                paired.record(delays, true);
            }
            assertEquals(base.sharedParry, paired.sharedParry);
            assertTrue(paired.uncovered < base.uncovered);
            assertTrue(paired.worst <= base.worst);
            assertTrue(paired.span < base.span * 2);
            System.out.printf(Locale.ROOT, "T%d shared=%d peak=%d/%d meanSpan=%.2f/%.2f uncovered=%d/%d%n",
                    group[0], base.sharedParry, base.worst, paired.worst, (double) base.span / TRIALS,
                    (double) paired.span / TRIALS, base.uncovered, paired.uncovered);
        }
    }

    private static final class Totals {
        int worst, sharedParry, span, uncovered;

        void record(int[][] delays, boolean paired) {
            int[] due = {delays[0][0], delays[1][0]}, actor = {0, 1}, step = {0, 0};
            int next = 2, evade = -100, previous = -100, streak = 0, first = Math.min(due[0], due[1]);
            if (Math.abs(due[0] - due[1]) <= PlayerCombat.PERFECT_TICKS) sharedParry++;
            for (int k = 0; k < delays.length * delays[0].length; k++) {
                int a = due[0] <= due[1] ? 0 : 1;
                int now = due[a], other = due[1 - a];
                // Perfect dodge input on contact, ignoring stamina and network delay.
                if (now - evade >= GAP) evade = now;
                if (now - evade >= PlayerCombat.IFRAME_TICKS) uncovered++;
                streak = now - previous < GAP ? streak + 1 : 1;
                worst = Math.max(worst, streak);
                previous = now;
                if (++step[a] < delays[0].length) {
                    int when = now + delays[actor[a]][step[a]];
                    due[a] = paired && other != Integer.MAX_VALUE
                            ? (int) PairedTempo.impact(step[a], now, when, other, GAP) : when;
                } else if (next < delays.length) {
                    actor[a] = next++;
                    step[a] = 0;
                    due[a] = now + 1 + delays[actor[a]][0];
                } else due[a] = Integer.MAX_VALUE;
            }
            span += previous - first;
        }
    }
}
