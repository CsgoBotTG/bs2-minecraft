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
    void plainBlowHeavyBlowSureHit() {
        Moves.Plan plain = Moves.plan(Moves.PLAIN_ATTACK, Moves.Style.MELEE, false, 0.4);
        assertEquals(AttackZone.Shape.SECTOR, plain.shape());
        assertEquals(5.9, plain.radius(), 1e-9);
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
}
