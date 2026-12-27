package dev.bs2mc.combat.progression;

import dev.bs2mc.data.GameFiles;
import dev.bs2mc.data.SkillData;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

class EnemyDebuffsTest {
    static GameFiles game() throws IOException {
        var dir = Path.of(System.getProperty("bs2mc.gameDir", ""));
        assumeTrue(Files.isRegularFile(dir.resolve("Data/Enemies.rvdata2")));
        return GameFiles.open(dir, null);
    }

    static int[] stats(EnemyDebuffs d, long now) {
        int[] p = {1000,250,100,100,100,100,100,100};
        d.scale(p, now);
        return p;
    }

    @Test
    void capRefreshAndExpiryOnTheAffectedTargetOnly() {
        var s = new SkillData(105, "", 1, "1", 0, 0, 1, 0, 1, "", List.of(
                new SkillData.Effect(32, 2, 5, 0), new SkillData.Effect(32, 0, 5, 0)));
        var d = new EnemyDebuffs();
        d.lower(s, 100, i -> 1);
        assertEquals(75, stats(d, 101)[2]);
        d.lower(s, 110, i -> 1);
        d.lower(s, 120, i -> 1);
        assertEquals(50, stats(d, 319)[2]);
        assertEquals(1000, stats(d, 319)[0]);
        assertEquals(100, stats(new EnemyDebuffs(), 319)[2]);
        assertEquals(100, stats(d, 320)[2]);
        d.lower(s, 320, i -> 1);
        assertEquals(75, stats(d, 321)[2]);
        d.clear();
        assertEquals(100, stats(d, 322)[2]);
    }

    @Test
    void axeDoubleArmorBreakSwampAndDinahAgilityImmunity() throws IOException {
        var game = game();
        var rates = EnemyRates.read(game);
        var s = SkillData.loadAll(game);
        var d = new EnemyDebuffs();
        d.lower(s.get(985), 0, i -> 1);
        assertArrayEquals(new int[]{1000,250,100,50,100,100,100,100}, stats(d, 1));
        d.clear();
        d.lower(s.get(841), 10, i -> EnemyRates.rate(rates, 268, i, List.of(), id -> null));
        assertArrayEquals(new int[]{1000,250,75,75,75,75,100,75}, stats(d, 11));
        d.clear();
        d.lower(s.get(240), 10, i -> EnemyRates.rate(rates, 208, i, List.of(), id -> null));
        assertArrayEquals(stats(new EnemyDebuffs(), 11), stats(d, 11));
    }

    @Test
    void rapierAndSwampHaveDifferentDispelLists() throws IOException {
        var s = SkillData.loadAll(game());
        var removed = new ArrayList<Integer>();
        EnemyDebuffs.dispel(s.get(968), removed::add);
        assertEquals(List.of(204,205,206,207), removed);
        removed.clear();
        EnemyDebuffs.dispel(s.get(841), removed::add);
        assertEquals(List.of(16,39), removed);
        removed.clear();
        EnemyDebuffs.dispel(s.get(967), removed::add);
        assertEquals(30, removed.size());
        assertFalse(removed.contains(10));
    }
}
