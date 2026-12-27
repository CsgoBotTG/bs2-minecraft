package dev.bs2mc.combat.progression;

import dev.bs2mc.data.GameFiles;
import dev.bs2mc.data.RObject;
import dev.bs2mc.data.SkillData;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

class ArtChainTest {
    private static GameFiles game() throws IOException {
        var dir = Path.of(System.getProperty("bs2mc.gameDir", ""));
        assumeTrue(Files.isRegularFile(dir.resolve("Data/Skills.rvdata2")));
        return GameFiles.open(dir, null);
    }

    @Test
    void aTagWithoutASelfMarkerCannotForceState() {
        var art = new SkillData(350, "", 1, "1", 0, 1, 1, 0, 1, "<使用者効果 353>");
        assertEquals(0, ArtChain.stage(art, i -> null));
        assertEquals(0, ArtChain.stage(art, i -> art));
    }

    @Test
    void tripleSlashCyclesAndPerfectMiddleHitBypassesArmor() throws IOException {
        var game = game();
        var s = SkillData.loadAll(game);
        var raw = (List<?>) game.loadData("Skills");
        for (int base : new int[]{350, 357}) {
            int marker = 0;
            int[] hits = base == 350 ? new int[]{2,1,3,2} : new int[]{3,1,4,3};
            for (int k = 0; k < hits.length; k++) {
                int current = marker;
                var art = WeaponEffects.select(s.get(base), id -> id == current, s::get);
                assertEquals(base + k % 3, art.id());
                assertEquals(hits[k], art.repeats());
                assertTrue(ArtChain.compatible((RObject) raw.get(base), (RObject) raw.get(art.id())));
                marker = ArtChain.stage(art, s::get);
                assertEquals((base == 350 ? 66 : 123) + k % 3, marker);
            }
        }
        assertEquals(100, WeaponEffects.penetration(s.get(358)));
        assertFalse(ArtChain.compatible((RObject) raw.get(350), (RObject) raw.get(358)));
    }

    @Test
    void slaughterSelectsFourHitsForBothArtsAndKeepsOriginalCosts() throws IOException {
        var game = game();
        var s = SkillData.loadAll(game);
        var raw = (List<?>) game.loadData("Skills");
        for (int id : new int[]{596,597}) {
            var base = s.get(id);
            assertEquals(1, WeaponEffects.select(base, i -> false, s::get).repeats());
            var art = WeaponEffects.select(base, i -> i == 127, s::get);
            assertEquals(id + 2, art.id());
            assertEquals(4, art.repeats());
            assertTrue(ArtChain.compatible((RObject) raw.get(id), (RObject) raw.get(id + 2)));
            assertFalse(ArtChain.compatible((RObject) raw.get(id), (RObject) raw.get(id == 596 ? 599 : 598)));
        }
        int[] p = {1000,50,105,10,10,10,10,10};
        assertEquals(1200, WeaponAttack.damage(s.get(599), p, p, 1000, 100, 1000, false));
    }
}
