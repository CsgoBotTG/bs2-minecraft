package dev.bs2mc.combat;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.bs2mc.data.SkillData;
import java.util.Random;
import org.junit.jupiter.api.Test;

class MovesTest {
    private static SkillData skill(int id, int dmgType, String formula, int hitType, int scope, int speed, int repeats) {
        return new SkillData(id, "s" + id, dmgType, formula, 20, hitType, scope, speed, repeats, "");
    }

    @Test
    void streetEnemiesAndFirstBossKeepTheAdvertisedAttackGeometry() {
        org.junit.jupiter.api.Assumptions.assumeTrue(java.nio.file.Files.isDirectory(
                java.nio.file.Path.of(System.getProperty("bs2mc.gameDir", ""), "Data")));
        for (int[] pair : new int[][]{{1,58}, {13,58}, {14,58}, {5,57}, {7,57}, {184,59}, {184,164}, {185,1}}) {
            var enemy = dev.bs2mc.data.Bs2Game.enemy(pair[0]);
            assertTrue(enemy.actions().stream().anyMatch(a -> a.skillId() == pair[1]));
            var skill = dev.bs2mc.data.Bs2Game.skill(pair[1]);
            boolean boss = pair[0] >= 184;
            var plan = Moves.plan(skill, Moves.style(skill), boss, 0.4);
            var zone = new AttackZone(plan.shape(), 0, 0, 0, plan.radius(), plan.half(), plan.width());
            if (pair[1] == 57) {
                assertEquals(AttackZone.Shape.LINE, plan.shape());
                assertTrue(zone.contains(6, 0, 0.25));
                assertFalse(zone.contains(6, 1.2, 0.25));
            } else {
                assertEquals(AttackZone.Shape.SECTOR, plan.shape());
                double range = Moves.openingRange(plan, boss);
                assertTrue(zone.contains(range, 0, 0.25));
                assertFalse(zone.contains(range + 0.8, 0, 0.25));
                assertFalse(zone.contains(0, range, 0.25));
                assertEquals(boss ? 0 : 0.3, plan.radius() - range, 1e-8);
            }
        }
    }

    @Test
    void styles() {
        assertEquals(Moves.Style.MELEE, Moves.style(Moves.PLAIN_ATTACK));
        assertEquals(Moves.Style.GUARD, Moves.style(skill(2, 0, "0", 0, 11, 2000, 1)));
        assertEquals(Moves.Style.WAIT, Moves.style(skill(7, 0, "0", 0, 0, 0, 1)));
        assertEquals(Moves.Style.AREA, Moves.style(skill(50, 1, "a.atk * 4", 1, 2, 0, 1)));
        assertEquals(Moves.Style.PROJECTILE, Moves.style(skill(51, 1, "a.mat * 4", 2, 1, 0, 1)));
        assertEquals(Moves.Style.HEAL, Moves.style(skill(52, 3, "500", 0, 11, 0, 1)));
        assertEquals(Moves.Style.BUFF, Moves.style(skill(53, 0, "0", 0, 11, 0, 1)));
        assertEquals(Moves.Style.DEBUFF, Moves.style(skill(54, 0, "0", 2, 1, 0, 1)));
    }

    @Test
    void retreatBeyondTheBladeStopsTheSeries() {
        var plain = Moves.plan(Moves.PLAIN_ATTACK, Moves.Style.MELEE, false, 0.225);
        assertFalse(Moves.canChain(plain, false, 4.74 * 0.75, 0.225));
        assertTrue(Moves.canChain(plain, false, plain.radius() + 0.225, 0.225));
        assertTrue(Moves.canChain(plain, true, 4.74 * 0.75, 0.225));
    }

    @Test
    void compressOnlySlowOrdinaryOpeners() {
        var plain = Moves.plan(Moves.PLAIN_ATTACK, Moves.Style.MELEE, false, 0.4);
        assertEquals(0.7, Moves.openingTime(plain, false, false, 0.7));
        assertEquals(0.959, Moves.openingTime(plain, false, false, 1.33), 1e-9);
        assertEquals(1.2, Moves.openingTime(plain, false, false, 2.2));
        assertEquals(2.2, Moves.openingTime(plain, true, false, 2.2));
        assertEquals(2.2, Moves.openingTime(plain, false, true, 2.2));
        var heavy = Moves.plan(skill(55, 1, "a.atk * 8", 1, 1, 0, 1), Moves.Style.MELEE, false, 0.4);
        assertEquals(2.8, heavy.radius(), 1e-9);
        assertEquals(2.2, Moves.openingTime(heavy, false, false, 2.2));
    }

    @Test
    void plainBlowHeavyBlowSureHit() {
        Moves.Plan plain = Moves.plan(Moves.PLAIN_ATTACK, Moves.Style.MELEE, false, 0.4);
        assertEquals(AttackZone.Shape.SECTOR, plain.shape());
        assertEquals(3.1, plain.radius(), 1e-9);
        assertEquals(4.0, Moves.plan(Moves.PLAIN_ATTACK, Moves.Style.MELEE, true, 0.4).radius(), 1e-9);
        assertTrue(plain.blockable());
        assertFalse(plain.heavy());

        SkillData rush = skill(55, 1, "a.atk * 8 - b.def * 2", 1, 1, 0, 1);
        assertTrue(Moves.heavy(rush));
        Moves.Plan heavy = Moves.plan(rush, Moves.Style.MELEE, false, 0.4);
        assertFalse(heavy.blockable());
        assertEquals(1.15, heavy.half());

        Moves.Plan sure = Moves.plan(skill(56, 1, "500", 0, 1, 0, 1), Moves.Style.MELEE, true, 1.0);
        assertTrue(sure.certain());
        assertEquals(15.0, sure.radius(), 1e-9);

        Moves.Plan shot = Moves.plan(skill(57, 1, "a.mat * 4", 2, 1, 0, 1), Moves.Style.PROJECTILE, false, 0.4);
        assertEquals(AttackZone.Shape.LINE, shot.shape());
        assertTrue(shot.shot());

        Moves.Plan rain = Moves.plan(skill(58, 1, "a.mat * 4", 2, 2, 0, 1), Moves.Style.PROJECTILE, false, 0.4);
        assertTrue(rain.onTarget());
        assertNull(Moves.plan(skill(59, 3, "500", 0, 11, 0, 1), Moves.Style.HEAL, false, 0.4));
    }

    /** An instant death becomes a crimson execution; the opening after a blow grows with its weight. */
    @Test
    void executionsAndOpenings() {
        var behead = new dev.bs2mc.data.SkillData(151, "behead", 1, "a.atk * 3 - b.def * 2", 20, 1, 1, 0, 1, "",
                java.util.List.of(new dev.bs2mc.data.SkillData.Effect(21, 1, 0.3, 0)));
        assertTrue(Moves.executes(behead));
        assertFalse(Moves.executes(Moves.PLAIN_ATTACK));
        Moves.Plan plan = Moves.plan(behead, Moves.style(behead), false, 0.4).asExecution();
        assertTrue(plan.certain() && !plan.blockable() && plan.heavy());
        assertEquals(Moves.RECOVER_CRIMSON, Moves.recoverTime(plan));
        assertEquals(Moves.RECOVER_PLAIN, Moves.recoverTime(Moves.plan(Moves.PLAIN_ATTACK, Moves.Style.MELEE, false, 0.4)));
    }

    /** The game's own looks (bs2ids.js LOOK, by skill number): lobs, guns, death circles; wait and shot lists. */
    @Test
    void specialLooks() {
        SkillData gun = skill(17, 1, "a.atk * 4", 1, 1, 0, 1);         // a physical single blow, but a gun
        assertEquals(Moves.Look.GUN, Moves.look(gun));
        assertEquals(Moves.Style.PROJECTILE, Moves.style(gun));
        Moves.Plan shot = Moves.plan(gun, Moves.Style.PROJECTILE, false, 0.4);
        assertEquals(AttackZone.Shape.LINE, shot.shape());
        assertEquals(1.1, shot.width(), 1e-9);                          // narrower than a spell's 1.4
        assertTrue(shot.blockable());

        SkillData lob = skill(78, 1, "a.atk * 4", 1, 1, 0, 1);
        Moves.Plan thrown = Moves.plan(lob, Moves.style(lob), false, 0.4);
        assertEquals(AttackZone.Shape.CIRCLE, thrown.shape());
        assertTrue(thrown.onTarget());
        assertFalse(thrown.follow());
        assertFalse(thrown.blockable());
        assertEquals(1.7, thrown.radius(), 1e-9);

        SkillData death = skill(121, 1, "a.mat * 4", 2, 1, 0, 1);
        Moves.Plan circle = Moves.plan(death, Moves.style(death), true, 0.4);
        assertEquals(Moves.DEATH_LOCK, circle.lockAt(), 1e-9);
        assertEquals(2.2, circle.radius(), 1e-9);
        assertTrue(circle.onTarget());

        assertEquals(Moves.Look.DRAIN, Moves.look(skill(23, 5, "a.mat * 2", 2, 1, 0, 1)));
        assertEquals(Moves.Look.NONE, Moves.look(Moves.PLAIN_ATTACK));
        assertEquals(Moves.Style.WAIT, Moves.style(skill(222, 1, "100", 1, 1, 0, 1)));
        assertEquals(Moves.Style.PROJECTILE, Moves.style(skill(57, 1, "a.atk * 4", 1, 1, 0, 1)));
    }

    @Test
    void windup() {
        // a plain blow of an enemy with AGI 40: 1.1 s × 90/90
        assertEquals(1.1, Moves.windupTime(Moves.PLAIN_ATTACK, Moves.Style.MELEE, 40), 1e-9);
        // a big blow (×8) comes 1.3 times slower; a quick enemy (AGI 120) winds up faster (×0.75 at most)
        SkillData rush = skill(55, 1, "a.atk * 8 - b.def * 2", 1, 1, 0, 1);
        assertEquals(1.1 * 1.3 * 0.75, Moves.windupTime(rush, Moves.Style.MELEE, 120), 1e-9);
        assertEquals(3, Moves.hits(skill(60, 1, "1", 1, 5, 0, 1)));
        assertEquals(6, Moves.hits(skill(61, 1, "1", 1, 6, 0, 3)));
    }

    @Test
    void pickActionKeepsTheBestThree() {
        Random rnd = new Random(1);
        int[] counts = new int[3];
        for (int i = 0; i < 10000; i++) counts[Moves.pickAction(new int[] {5, 5, 9}, rnd)]++;
        // only ratings above 9 - 3 = 6 count: the 5s are never chosen
        assertEquals(0, counts[0] + counts[1]);
        counts = new int[3];
        for (int i = 0; i < 10000; i++) counts[Moves.pickAction(new int[] {5, 4, 6}, rnd)]++;
        // weights 2, 1, 3
        assertEquals(2.0 / 6, counts[0] / 10000.0, 0.02);
        assertEquals(1.0 / 6, counts[1] / 10000.0, 0.02);
    }

    @Test void earlyAimTracksAWalkButLeavesTheLastEightTicksToEvade() {
        var plain = Moves.plan(Moves.PLAIN_ATTACK, Moves.Style.MELEE, false, 0.3);
        for (int sign : new int[]{-1, 1}) {
            for (double speed : new double[]{0, 4.32, 6.91}) {
                double d = 3.5, aim = 0, angle = 0;
                for (int tick = 1; tick <= 17; tick++) {
                    angle = sign * speed * tick / (20 * d);
                    double next = Moves.openingAim(plain, false, 0, (17 - tick) / 20.0, 0, aim, angle);
                    if (tick >= 9) assertEquals(aim, next);
                    assertTrue(Math.abs(next - aim) <= 0.100001);
                    aim = next;
                }
                double x = Math.cos(angle) * d, z = Math.sin(angle) * d;
                assertEquals(speed == 0, AttackZone.sector(0, 0, 0, 3.97, plain.half()).contains(x, z, 0.3));
                var zone = AttackZone.sector(0, 0, aim, 3.97, plain.half());
                assertEquals(speed < 6, zone.contains(x, z, 0.3));
                assertFalse(zone.contains(d + 4.32 * 0.85, 0, 0.3));
            }
        }
    }

    @Test void openerDoesNotTurnBossesExecutionsFollowUpsOrHeavySwings() {
        var plain = Moves.plan(Moves.PLAIN_ATTACK, Moves.Style.MELEE, false, 0.3);
        assertEquals(0, Moves.openingAim(plain, true, 0, 1, 0, 0, 1));
        assertEquals(0, Moves.openingAim(plain, false, 1, 1, 0, 0, 1));
        assertEquals(0, Moves.openingAim(plain.asExecution(), false, 0, 1, 0, 0, 1));
        var heavy = new Moves.Plan(AttackZone.Shape.SECTOR, 3, 1, 0, false, false, false, false, true, false, 1);
        assertEquals(0, Moves.openingAim(heavy, false, 0, 1, 0, 0, 1));
        assertEquals(0.65, Moves.openingAim(plain, false, 0, 1, 0, 0.64, 2));
        assertEquals(3.2, Moves.openingAim(plain, false, 0, 1, 3.1, 3.1, -3), 1e-6);
    }

    @Test
    void directArrowsCannotBecomeAllRoundBlastsButGravelStillLandsOnTheFloor() throws java.io.IOException {
        var path = java.nio.file.Path.of(System.getProperty("bs2mc.gameDir", ""));
        org.junit.jupiter.api.Assumptions.assumeTrue(java.nio.file.Files.isDirectory(path.resolve("Data")));
        var skills = SkillData.loadAll(dev.bs2mc.data.GameFiles.open(path, null));
        boolean cover = Boolean.parseBoolean(System.getProperty("bs2mc.shotCover", "true"));
        for (int id : new int[]{101, 165}) {
            var arrow = skills.get(id);
            for (boolean boss : new boolean[]{false, true}) {
                var plan = Moves.plan(arrow, Moves.style(arrow), boss, .4);
                assertTrue(plan.certain() && plan.blockable());
                assertEquals(cover, plan.shot());
                assertEquals(cover ? AttackZone.Shape.LINE : AttackZone.Shape.CIRCLE, plan.shape());
            }
        }
        var gravel = skills.get(505);
        var lob = Moves.plan(gravel, Moves.style(gravel), false, .4);
        assertTrue(lob.onTarget() && lob.look() == Moves.Look.LOB);
        for (var s : skills) {
            if (!cover || s == null || s.hitType() != 0 || s.scope() != 1 || Moves.style(s) != Moves.Style.PROJECTILE
                    || Moves.look(s) == Moves.Look.LOB) continue;
            assertTrue(Moves.plan(s, Moves.style(s), false, .4).shot(), "S" + s.id());
        }
    }
}
