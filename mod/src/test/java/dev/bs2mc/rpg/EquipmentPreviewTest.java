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
        // The hunter's A6 coat applies 0.98 AGI after the saw's flat +5.
        assertEquals("ATK 45 → 33  AGI 44 → 39", preview.lines().findFirst().orElseThrow());
        assertEquals(sword.s("description").replace("\r", "").replace('\n', ' '), preview.split("\n", 2)[1]);
        var off = new Menus.Act(hero, 0, 0);
        assertTrue(off.preview(hero, before, Hero.dbItem('w', 222), MenuText.EN).startsWith("ATK 45 → 26  AGI 44 → 39\n"));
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
        assertEquals("HP 1699 → 599  MP 200 → 100  ATK 145 → 95  DEF 60 → 10  MAT 60 → 10  MDF 60 → 10  AGI 93 → 44  LUK 60 → 10",
                preview.lines().findFirst().orElseThrow());
        assertEquals(104, hero.equip(7));
        assertEquals(91, hero.equip(4));
    }

    @Test void percentageEffectsApplyToEveryRingSlotAndMatchTheEquippedResult() {
        hunter();
        hero.plus[2] = 3;
        for (int i = 4; i < Hero.SLOTS; i++) hero.equips[i] = 0;
        var before = Hero.params(hero, hero.equips);
        for (int finger = 4; finger < Hero.SLOTS; finger++) {
            var on = new Menus.Act(hero, finger, 143);
            String preview = on.preview(hero, before, Hero.dbItem('a', 143), MenuText.EN);
            assertEquals(0, hero.equip(finger));
            hero.equips[finger] = 143;
            int[] after = Hero.params(hero, hero.equips);
            assertEquals((int) (before[2] * 1.5), after[2]);
            assertEquals(before[6] / 2, after[6]);
            assertTrue(preview.contains("ATK " + before[2] + " → " + after[2]));
            assertTrue(preview.contains("AGI " + before[6] + " → " + after[6]));
            hero.equips[finger] = 0;
        }
        hero.equips[4] = 142;
        hero.equips[5] = 143;
        hero.equips[6] = 145;
        int[] stacked = Hero.params(hero, hero.equips);
        assertEquals(before[0] / 2, stacked[0]);
        assertEquals((int) (before[6] * .6), stacked[6]);
    }

    @Test void startingKnightArmorMultipliesFlatStatsBeforeTruncation() {
        hunter();
        hero.actor = 2;
        hero.level = 1;
        var raw = Hero.params(hero, new int[]{101, 0, 0, 0, 0, 0, 0, 0});
        int[] knight = {101, 51, 25, 17, 0, 0, 0, 0};
        var geared = Hero.params(hero, knight);
        assertEquals((int) (raw[3] * 1.08 * 1.15), geared[3]);
        assertEquals((int) (raw[6] * .98 * .97 * .95), geared[6]);
        assertEquals(32, geared[3]);
        assertEquals(36, geared[6]);
    }

    @Test void onlyManaCanReachZeroUnderAZeroRate() {
        hunter();
        int[] knight = {101, 51, 25, 17, 0, 0, 0, 0};
        System.arraycopy(knight, 0, hero.equips, 0, Hero.SLOTS);
        int[] initial = Hero.params(hero, hero.equips);
        var first = new Menus.Act(hero, 4, 113);
        assertTrue(first.preview(hero, initial, Hero.dbItem('a', 113), MenuText.EN).contains("MP " + initial[1] + " → 0"));
        hero.equips[4] = 113;
        int[] alone = Hero.params(hero, hero.equips);
        assertEquals(0, alone[1]);
        var second = new Menus.Act(hero, 5, 150);
        assertTrue(second.preview(hero, alone, Hero.dbItem('a', 150), MenuText.EN).contains("MAT " + alone[4] + " → 1"));
        hero.equips[5] = 150;
        int[] both = Hero.params(hero, hero.equips);
        assertEquals(0, both[1]);
        assertEquals(1, both[4]);
        hero.equips[4] = 0;
        assertEquals(initial[1], Hero.params(hero, hero.equips)[1]);
        assertEquals(1, Hero.params(hero, hero.equips)[4]);
    }

    @Test void oathPreviewShowsTheNextParameterAndHealingRatesWithoutPledging() {
        hunter();
        hero.equips[4] = 142; // HP x0.5
        var before = Hero.params(hero, hero.equips);
        var pledge = Menus.oathPreview(hero, 1, MenuText.EN);
        assertEquals(0, hero.partner);
        assertTrue(pledge.contains("100% → 200%"));
        hero.partner = 1;
        var after = Hero.params(hero, hero.equips);
        assertEquals(Menus.changes(before, after, MenuText.EN), pledge.lines().findFirst().orElseThrow());
        var remove = Menus.oathPreview(hero, 1, MenuText.EN);
        assertEquals(Menus.changes(after, before, MenuText.EN), remove.lines().findFirst().orElseThrow());
        assertTrue(remove.contains("200% → 100%"));
        assertTrue(Menus.oathPreview(hero, 65, MenuText.EN).contains("100% → 80%"));
        assertTrue(Menus.oathPreview(hero, 60, MenuText.EN).contains("×1 → ×2"));
        for (int spirit = 21; spirit <= 24; spirit++) {
            double fire = Hero.partnerRate(spirit, 11, 3);
            for (int id : new int[]{4, 5, 9, 10}) assertEquals(fire, Hero.partnerRate(spirit, 11, id));
            assertTrue(Menus.oathPreview(hero, spirit, MenuText.EN).contains("100% → " + Math.round(fire * 100) + "%"));
        }
        assertEquals(1, hero.partner);
        assertArrayEquals(after, Hero.params(hero, hero.equips));
    }
}
