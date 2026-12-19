package dev.bs2mc.entity;

import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import dev.bs2mc.combat.AttackZone;
import dev.bs2mc.combat.BossMoves;
import dev.bs2mc.combat.Moves;
import dev.bs2mc.data.Bs2Game;
import dev.bs2mc.data.EnemyData;
import dev.bs2mc.data.SkillData;
import dev.bs2mc.story.Interpreter;
import dev.bs2mc.story.StoryData;
import dev.bs2mc.story.StoryState;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.Test;

class BeastChargeTest {
    private final StoryState state = new StoryState();
    private final Random random = new Random(1);

    @Test
    void switchIsCheckedBeforeRating() {
        var actions = List.of(new EnemyData.Action(53, 9, 6, 24, 0), new EnemyData.Action(59, 5, 0, 0, 0));
        state.setSw(80, true);
        assertEquals(59, EnemyCombatGoal.chooseAction(actions, 1, state, random));
        state.setSw(24, true);
        assertEquals(53, EnemyCombatGoal.chooseAction(actions, 1, state, random));
        state.setSw(24, false);
        assertEquals(59, EnemyCombatGoal.chooseAction(actions, 0.1, state, random));
    }

    @Test
    void beastWaitsForTheLineInsteadOfUsingTheSureHitCircle() {
        SkillData skill = new SkillData(53, "", 1, "a.atk * 100", 20, 0, 1, 0, 1, "");
        var fallback = Moves.plan(skill, Moves.style(skill), true, 0.6);
        assertEquals(AttackZone.Shape.CIRCLE, fallback.shape());
        assertTrue(fallback.certain());
        assertTrue(EnemyCombatGoal.requiresCharge(184, skill));
        assertFalse(EnemyCombatGoal.requiresCharge(184, Moves.PLAIN_ATTACK));
        assertFalse(EnemyCombatGoal.requiresCharge(185, skill));
        var plan = BossMoves.plan(BossMoves.family(skill), skill, 0, 0, 0.6, 6, 0, random,
                (angle, distance) -> distance, (x, z) -> true);
        assertEquals(BossMoves.Motion.CHARGE, plan.motion());
        assertFalse(plan.certain()); // the boss's charge allows dodge frames
        assertFalse(plan.blockable());
        AttackZone zone = plan.parts().getFirst().zone();
        assertEquals(AttackZone.Shape.LINE, zone.shape());
        assertTrue(zone.contains(6, 0, 0.3));
        assertFalse(zone.contains(6, 3, 0.3));
    }

    @Test
    void dinahUsesClawsThenChargesAndReleasesUnlessInterrupted() {
        assumeTrue(Files.isDirectory(Path.of(System.getProperty("bs2mc.gameDir", ""), "Data")));
        for (int id : List.of(268, 269)) {
            var actions = Bs2Game.enemy(id).actions();
            int[] cycle = {518, 519, 520, 521, 518, 522, 518};
            for (int turn = 1; turn <= cycle.length; turn++) {
                var ready = EnemyCombatGoal.dinahActions(actions, turn, turn == 3 ? java.util.Set.of(34) : java.util.Set.of());
                assertEquals(cycle[turn - 1], EnemyCombatGoal.chooseAction(ready, 1, state, random));
            }
            var interrupted = EnemyCombatGoal.dinahActions(actions, 3, java.util.Set.of());
            assertEquals(12, EnemyCombatGoal.chooseAction(interrupted, 1, state, random));
        }
        var wave = Bs2Game.skill(520);
        EnemyCombatGoal.chargeEvents(Bs2Game.skill(519), state);
        assertTrue(state.sw(24));
        EnemyCombatGoal.chargeEvents(wave, state);
        assertFalse(state.sw(24));
        assertEquals(990, EnemyCombatGoal.waveDamage(wave, 1000, 1));
        assertEquals(49, EnemyCombatGoal.waveDamage(wave, 100, 0.5));
        var plan = Moves.plan(wave, Moves.style(wave), true, 0.9);
        assertFalse(plan.blockable());
        assertFalse(plan.certain());
    }

    @Test
    void originalPreparationArmsOneReleaseAndRetryClearsAnUnusedCharge() {
        assumeTrue(Files.isDirectory(Path.of(System.getProperty("bs2mc.gameDir", ""), "Data")));
        var pages = StoryData.troop(174).pages();
        var actions = Bs2Game.enemy(184).actions();
        assertEquals(59, EnemyCombatGoal.chooseAction(actions, 1, state, random));
        var force = pages.get(1).list().stream().filter(c -> c.code() == 339).findFirst().orElseThrow();
        assertEquals(52, force.i(2));
        SkillData prepare = Bs2Game.skill(force.i(2));
        EnemyCombatGoal.chargeEvents(prepare, state);
        assertTrue(state.sw(24));
        assertTrue(state.sw(80));
        assertEquals(53, EnemyCombatGoal.chooseAction(actions, 1, state, random));
        EnemyCombatGoal.chargeEvents(Bs2Game.skill(53), state);
        assertFalse(state.sw(24));
        assertTrue(state.sw(80));
        assertEquals(59, EnemyCombatGoal.chooseAction(actions, 1, state, random));

        EnemyCombatGoal.chargeEvents(prepare, state);
        assertTrue(state.sw(24));
        Interpreter.Host host = new Interpreter.Host() {
            public StoryState state() { return state; }
            public void message(String face, int index, int pos, String text, List<String> choices, int cancel) {}
            public void transfer(int map, int x, int y, int dir) {}
        };
        new Interpreter(host, 0, 0, pages.getFirst().list()).troop((code, cmd) -> {}).tick();
        assertFalse(state.sw(24));
        assertTrue(state.sw(80));
    }
}
