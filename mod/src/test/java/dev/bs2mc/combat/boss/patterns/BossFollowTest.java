package dev.bs2mc.combat.boss.patterns;

import dev.bs2mc.combat.Moves;
import dev.bs2mc.data.EnemyData;
import dev.bs2mc.data.GameFiles;
import dev.bs2mc.data.SkillData;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;
import java.util.TreeSet;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

class BossFollowTest {
    private static SkillData source(int id, String note) {
        return new SkillData(id, "", 1, "a.atk * 4", 0, 1, 1, 0, 1, note);
    }

    @Test void evidenceAndChanceMatter() {
        var second = source(825,"");
        var first = source(824,"<使用後追加行動:825,-2,50>");
        assertSame(second,BossFollow.next(525,first,id->second,.49));
        assertNull(BossFollow.next(525,first,id->second,.5));
        assertNull(BossFollow.next(525,first,id->null,.1));
        assertNull(BossFollow.next(184,first,id->second,.1));
        assertNull(BossFollow.next(525,source(824,"<使用後追加行動:825,0,100>"),id->second,0));
        assertNull(BossFollow.next(525,source(824,"<使用後追加行動:826,-2,100>"),id->second,0));
    }

    @Test void chainsAreBoundToActorAndChance() throws IOException {
        Path dir = Path.of(System.getProperty("bs2mc.gameDir", ""));
        assumeTrue(Files.isDirectory(dir.resolve("Data")));
        var skills = SkillData.loadAll(GameFiles.open(dir, null));
        for (int[] chain : new int[][]{{481,748,749,750,751}, {525,824,825,826}, {543,931,932,936,937,933}}) {
            for (int i = 1; i < chain.length - 1; i++) {
                var first = skills.get(chain[i]);
                var next = BossFollow.next(chain[0], first, skills::get, .49);
                assertNotNull(next);
                assertEquals(chain[i+1],next.id());
                if (i > 1 && first.id() != 932) {
                    assertTrue(BossFollow.continues(chain[0], first.id()));
                    assertNull(BossFollow.next(1, first, skills::get, 0));
                }
            }
            assertNull(BossFollow.next(chain[0], skills.get(chain[chain.length-1]), skills::get, 0));
        }
        assertNull(BossFollow.next(525, skills.get(825), skills::get, .50));
        assertNull(BossFollow.next(558, skills.get(991), skills::get, 0));
    }

    @Test void verifiedLinksNeverCreateAnEndlessSeries() throws IOException {
        Path dir = Path.of(System.getProperty("bs2mc.gameDir", ""));
        assumeTrue(Files.isDirectory(dir.resolve("Data")));
        var game = GameFiles.open(dir,null);
        var skills = SkillData.loadAll(game);
        var sourceIds = new TreeSet<Integer>();
        for (var enemy : EnemyData.loadAll(game)) if (enemy != null) for (var action : enemy.actions()) {
            var s = skills.get(action.skillId());
            var next = BossFollow.next(enemy.id(),s,skills::get,0);
            if (next == null) continue;
            sourceIds.add(s.id());
            assertNotEquals(s.id(),next.id());
            assertFalse(Moves.executes(next));
            var visited = new TreeSet<Integer>();
            for (var step = s; step != null; step = BossFollow.next(enemy.id(), step, skills::get, 0))
                assertTrue(visited.add(step.id()) && visited.size() <= 6, visited.toString());
            var plan = BossFollow.ordinary(next,Moves.plan(next,Moves.style(next),true,.6),.6);
            if (plan != null && plan.shape() == dev.bs2mc.combat.AttackZone.Shape.CIRCLE)
                assertTrue(plan.radius()<4);
        }
        assertEquals(Set.of(624,983,954,959,982,659,592,628,618,621,698,726,745,746,747,748,797,783,
                802,801,824,914,931,977),sourceIds);
        assertEquals(932,BossFollow.next(543,skills.get(931),skills::get,0).id());
        assertEquals(936,BossFollow.next(543,skills.get(932),skills::get,0).id());
        assertNull(BossFollow.next(549,skills.get(949),skills::get,0));
        assertNull(BossFollow.next(545,skills.get(939),skills::get,0));
    }
}
