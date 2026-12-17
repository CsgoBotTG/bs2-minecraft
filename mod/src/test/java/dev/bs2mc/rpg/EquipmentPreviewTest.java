package dev.bs2mc.rpg;

import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import dev.bs2mc.data.RObject;
import dev.bs2mc.story.StoryState;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;

class EquipmentPreviewTest {
    private final Hero.Data hero = new Hero.Data();

    @Test
    void showsOnlyChangedTotalsInDatabaseOrder() {
        int[] before = {300, 30, 2, 4, 6, 8, 10, 12};
        int[] after = {300, 33, 2, 4, 0, 9, 10, 2};
        assertEquals("MP 30 → 33  MAT 6 → 0  MDF 8 → 9  LUK 12 → 2", Menus.changes(before, after, MenuText.EN));
        assertFalse(Menus.changes(before, before, MenuText.EN).isBlank());
    }

    @Test
    void targetsTheFirstFreeRingThenReplacesOnlyTheFirst() {
        var ring = new RObject("RPG::Armor");
        ring.fields.put("etype_id", 4);
        for (int k = 4; k < Hero.SLOTS; k++) {
            var on = Menus.Act.putOn(hero, 'a', 91, ring);
            assertEquals(k, on.slot());
            assertEquals(0, on.worn());
            hero.equips[k] = 86 + k;
        }
        var on = Menus.Act.putOn(hero, 'a', 94, ring);
        assertEquals(4, on.slot());
        assertEquals(hero.equips[4], on.worn());
    }

    private void hunter() {
        Path data = Path.of(System.getProperty("bs2mc.gameDir", ""), "Data");
        assumeTrue(Files.isRegularFile(data.resolve("Actors.rvdata2")));
        hero.actor = 8;
        var actor = Hero.dbActor(hero.actor);
        hero.level = actor.i("initial_level");
        var start = actor.list("equips");
        for (int i = 0; i < start.size(); i++) hero.equips[i] = ((Number) start.get(i)).intValue();
    }

    @Test
    void huntersSawToBrokenSwordKeepsTheOffHandAndMatchesTheActualExchange() {
        hunter();
        int[] before = Hero.params(hero, hero.equips);
        int[] saved = hero.equips.clone();
        var sword = Hero.dbItem('w', 255);
        var on = Menus.Act.putOn(hero, 'w', 255, sword);
        String preview = on.preview(hero, before, sword, MenuText.EN);
        assertEquals("ATK 45 → 33  AGI 45 → 40", preview.lines().findFirst().orElseThrow());
        assertEquals(sword.s("description").replace("\r", "").replace('\n', ' '), preview.split("\n", 2)[1]);
        var off = new Menus.Act(hero, 0, 0);
        assertTrue(off.preview(hero, before, Hero.dbItem('w', 222), MenuText.EN).startsWith("ATK 45 → 26  AGI 45 → 40\n"));
        assertArrayEquals(saved, hero.equips);

        StoryState bag = new StoryState();
        bag.add('w', 255, 1);
        assertTrue(on.exchange(bag, hero, id -> hero.equips[on.slot()] = id));
        assertEquals(65, hero.equip(1));
        assertEquals(Menus.changes(before, Hero.params(hero, hero.equips), MenuText.EN), preview.lines().findFirst().orElseThrow());
    }

    @Test
    void fullSetOfRingsPreviewsBothTheLostAndTheGainedBonus() {
        hunter();
        hero.equips[4] = 91;  // +50 ATK
        hero.equips[5] = 86;
        hero.equips[6] = 98;
        hero.equips[7] = 99;
        int[] before = Hero.params(hero, hero.equips);
        var ring = Hero.dbItem('a', 94); // +50 DEF
        var on = Menus.Act.putOn(hero, 'a', 94, ring);
        assertTrue(on.preview(hero, before, ring, MenuText.EN).lines().findFirst().orElseThrow()
                .endsWith("  ATK 95 → 45  DEF 10 → 60"));
        assertEquals(91, hero.equip(4));
    }

    @Test
    void fourthRingRemovalUsesPermanentStatsAndCovenantRounding() {
        hunter();
        hero.equips[4] = 91;  // +50 ATK stays
        hero.equips[7] = 104; // +1000 HP, +100 MP, +50 each other param
        hero.plus[0] = 7;
        hero.partner = 1;    // Nod, HP x1.1
        int[] before = Hero.params(hero, hero.equips);
        var off = new Menus.Act(hero, 7, 0);
        String preview = off.preview(hero, before, Hero.dbItem('a', 104), MenuText.EN);
        assertEquals("HP 1699 → 599  MP 200 → 100  ATK 145 → 95  DEF 60 → 10  MAT 60 → 10  MDF 60 → 10  AGI 95 → 45  LUK 60 → 10",
                preview.lines().findFirst().orElseThrow());
        assertEquals(104, hero.equip(7));
        assertEquals(91, hero.equip(4));
    }
}
