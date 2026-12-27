package dev.bs2mc.combat.progression;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class RiposteTest {
    @Test void onlyLiveOwnersSeeTheMatchingOpening() {
        var reply = new Riposte();
        var one = UUID.randomUUID();
        var two = UUID.randomUUID();
        var seen = new java.util.HashMap<UUID,Boolean>();
        reply.rolled(one, 3);
        reply.open(two, 3, 100);
        assertTrue(reply.signal(42, seen::put));
        assertEquals(java.util.Map.of(one,true,two,false), seen);
        seen.clear();
        assertTrue(reply.signal(43, seen::put));
        assertEquals(java.util.Map.of(two,false), seen);
        assertEquals(1, reply.spend(two,44));
        assertFalse(reply.signal(45, (id, roll) -> fail()));
    }

    @Test void perPlayerAndSourceAndNotStackable() {
        var boss = new Riposte();
        var p = UUID.randomUUID();
        var other = UUID.randomUUID();
        boss.open(p, 20, 100);
        boss.open(p, 25, 100);
        assertEquals(0, boss.spend(other, 26));
        assertEquals(0, new Riposte().spend(p, 26));
        assertEquals(1, boss.spend(p, 124));
        assertEquals(0, boss.spend(p, 124));
        boss.open(p, 130, 100);
        assertEquals(0, boss.spend(p, 230));
    }
    @Test void keepsEarlyBossesAndRewardsAttackThroughLateArmor() {
        assertEquals(0, Riposte.floor(5000, 6, 50, 30));
        double late = Riposte.floor(950000, 6, 198, 990);
        assertTrue(late > 0 && late < 950000 * 6 * .04);
        assertTrue(Riposte.floor(950000, 6, 199, 990) > late);
        assertTrue(Riposte.floor(950000, 6, 198, 991) < late);
    }
    @Test void rollIsShorterDoesNotBankOrOverwriteAGuard() {
        var p = UUID.randomUUID();
        var boss = new Riposte();
        boss.rolled(p, 0);
        assertEquals(.5, boss.spend(p, 39));
        assertEquals(0, boss.spend(p, 39));
        boss.rolled(p, 50);
        boss.rolled(p, 80);
        assertEquals(0, boss.spend(p, 90));
        boss.open(p, 100, 100);
        boss.rolled(p, 150);
        assertEquals(1, boss.spend(p, 199));
    }
    @Test void eliteAnswersShortenTheLongTailButCannotSkipAnEncounter() {
        for (double[] values : new double[][]{{20000,150},{60000,70},{35000,150},{70000,70},{90000,440}}) {
            double hit = Riposte.floor(values[0], 6, 166, values[1]);
            double share = hit / (values[0] * 2.5);
            assertTrue(share > .07 && share < .13);
        }
    }
}
