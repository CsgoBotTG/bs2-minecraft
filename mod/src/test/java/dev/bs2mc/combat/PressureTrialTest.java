package dev.bs2mc.combat;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import dev.bs2mc.combat.pressure.AttackTempo;
import dev.bs2mc.combat.pressure.AttackTempo.Contact;
import dev.bs2mc.data.EnemyData;
import dev.bs2mc.data.GameFiles;
import dev.bs2mc.data.SkillData;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import org.junit.jupiter.api.Test;

/** Timing experiment only. Every first attack reaches one stationary player, with no interrupts or combos. */
class PressureTrialTest {
    private static final int TRIALS = 1000;
    private record Attack(SkillData skill, int agility, Moves.Plan plan) {}

    @Test
    void compareTheSameOpeningRollsWithAndWithoutImpactSpacing() throws IOException {
        var dir = Path.of(System.getProperty("bs2mc.gameDir", ""));
        assumeTrue(Files.isDirectory(dir.resolve("Data")));
        var game = GameFiles.open(dir, null);
        var enemies = EnemyData.loadAll(game);
        var skills = SkillData.loadAll(game);
        var group = new ArrayList<Attack>();
        for (int[] pair : new int[][]{{1, 58}, {5, 57}, {3, 55}, {2, 1}, {7, 57}}) {
            var enemy = enemies.get(pair[0]);
            var skill = skills.get(pair[1]);
            assertTrue(enemy.actions().stream().anyMatch(action -> action.skillId() == skill.id()));
            group.add(new Attack(skill, enemy.agi(), Moves.plan(skill, Moves.style(skill), false, 0.5)));
        }
        for (int n : new int[]{1, 2, 3, 5}) {
            var base = simulate(group.subList(0, n), 0);
            var spaced = simulate(group.subList(0, n), PlayerCombat.EVADE_COOLDOWN);
            if (n == 1) {
                assertEquals(base.first, spaced.first);
                assertEquals(base.stamina, spaced.stamina);
            } else {
                assertTrue(base.simultaneous > 0);
                assertTrue(base.exposed > 0);
                assertTrue(spaced.spamExposed > spaced.exposed);
            }
            assertEquals(0, spaced.simultaneous);
            assertEquals(0, spaced.exposed);
        }
    }

    private static final class Totals {
        long first, last, maxDelay;
        int simultaneous, exposed, worst, spamExposed;
        double stamina;
    }

    private static Totals simulate(List<Attack> group, int gap) {
        var totals = new Totals();
        for (int seed = 0; seed < TRIALS; seed++) {
            var random = new Random(seed * 100003L);
            var contacts = new ArrayList<Contact>();
            for (var attack : group) {
                // MAX_ATTACKERS = 2. Start the next windup one tick after the earlier of the two releases.
                int n = contacts.size();
                long start = n < 2 ? 0 : contacts.stream().mapToLong(Contact::tick).sorted().toArray()[n - 2] + 1;
                var skill = attack.skill();
                double time = Moves.windupTime(skill, Moves.style(skill), attack.agility())
                        * Moves.beat(attack.plan(), false, random);
                time = Moves.openingTime(attack.plan(), false, false, time);
                long proposed = start + (long) Math.ceil(20 * Math.max(Moves.MIN_WINDUP, time));
                var active = contacts.stream().filter(c -> c.tick() > start).toList();
                long tick = AttackTempo.impact(proposed, 1, active, gap);
                totals.maxDelay = Math.max(totals.maxDelay, tick - proposed);
                contacts.add(new Contact(1, tick));
            }
            long[] hits = contacts.stream().mapToLong(Contact::tick).sorted().toArray();
            totals.first += hits[0];
            totals.last += hits[hits.length - 1];
            for (int i = 1; i < hits.length; i++) if (hits[i] == hits[i - 1]) totals.simultaneous++;
            var careful = respond(hits, false);
            totals.exposed += careful.exposed();
            totals.worst = Math.max(totals.worst, careful.exposed());
            totals.stamina += careful.left();
            totals.spamExposed += respond(hits, true).exposed();
        }
        System.out.printf(Locale.ROOT, "pressure n=%d gap=%d trials=%d simultaneous=%d first=%.2f last=%.2f "
                        + "maxDelay=%d exposed=%d worst=%d stamina=%.3f spamExposed=%d%n",
                group.size(), gap, TRIALS, totals.simultaneous, (double) totals.first / TRIALS,
                (double) totals.last / TRIALS, totals.maxDelay, totals.exposed, totals.worst,
                totals.stamina / TRIALS, totals.spamExposed);
        return totals;
    }

    private record Response(int exposed, double left) {}

    // Mirror PlayerCombat without a server. Regenerate first, then optional weak swing, then dodge on the flash.
    private static Response respond(long[] hits, boolean spam) {
        var dodge = new PlayerCombat.Dodge();
        var stamina = new Stamina();
        int exposed = 0;
        for (long now = 0; now <= hits[hits.length - 1]; now++) {
            if (now >= stamina.resume) stamina.left = Math.min(1, stamina.left + PlayerCombat.STAMINA_REGEN / 20);
            if (spam && now % 3 == 0) stamina.spend(now, PlayerCombat.BLOW_STAMINA, PlayerCombat.BLOW_WAIT);
            for (long hit : hits) if (hit - TelegraphData.FLASH_TICKS == now && dodge.begin(now, stamina.left))
                stamina.spend(now, PlayerCombat.DODGE_STAMINA, PlayerCombat.DODGE_WAIT);
            for (long hit : hits) if (hit == now && !dodge.active(now)) exposed++;
        }
        return new Response(exposed, stamina.left);
    }

    private static final class Stamina {
        double left = 1;
        long resume;

        void spend(long now, double cost, double wait) {
            double before = left;
            left = Math.max(0, left - cost);
            if (before > PlayerCombat.EMPTY_STAMINA && left <= PlayerCombat.EMPTY_STAMINA)
                wait = Math.max(wait, PlayerCombat.EMPTY_WAIT);
            resume = Math.max(resume, now + Math.round(wait * 20));
        }
    }
}
