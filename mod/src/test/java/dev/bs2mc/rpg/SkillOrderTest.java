package dev.bs2mc.rpg;

import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import dev.bs2mc.data.StateData;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtIo;
import org.junit.jupiter.api.Test;

class SkillOrderTest {
    private static final List<Integer> HUNTER = List.of(20, 117, 118, 341);
    private final CompoundTag player = new CompoundTag();

    @Test
    void oldWorldKeepsItsSelectionUntilTheDraftIsSaved() {
        player.putInt("bs2mc_quick_skill", 341);
        var draft = SkillOrder.toggle(List.of(), 20);
        draft = SkillOrder.toggle(draft, 117);
        draft = SkillOrder.toggle(draft, 20);
        draft = SkillOrder.toggle(draft, 20);
        assertEquals(List.of(117, 20), draft);
        assertFalse(SkillOrder.custom(player));
        assertEquals(341, SkillOrder.at(player, SkillOrder.choices(player, HUNTER), 0));
        assertTrue(SkillOrder.save(player, draft, HUNTER));
        assertEquals(117, SkillOrder.at(player, SkillOrder.choices(player, HUNTER), 0));
        SkillOrder.automatic(player);
        assertEquals(HUNTER, SkillOrder.choices(player, HUNTER));
        assertEquals(20, SkillOrder.at(player, HUNTER, 0));
    }

    @Test
    void orderAndSelectionRoundTripThroughPlayerNbtAndWrapBothWays() throws IOException {
        var order = List.of(117, 341, 20);
        assertTrue(SkillOrder.save(player, order, HUNTER));
        SkillOrder.select(player, 20);
        var bytes = new ByteArrayOutputStream();
        NbtIo.write(player, new DataOutputStream(bytes));
        var loaded = NbtIo.read(new DataInputStream(new ByteArrayInputStream(bytes.toByteArray())));
        var choices = SkillOrder.choices(loaded, HUNTER);
        assertEquals(order, choices);
        assertEquals(20, SkillOrder.at(loaded, choices, 0));
        assertEquals(117, SkillOrder.at(loaded, choices, 1));
        assertEquals(341, SkillOrder.at(loaded, choices, -1));
        SkillOrder.select(loaded, 117);
        assertEquals(20, SkillOrder.at(loaded, choices, -1));
        assertEquals(HUNTER, SkillOrder.choices(new CompoundTag(), HUNTER));
    }

    @Test
    void staleOrCorruptPreferencesCannotGrantOrDuplicateSkills() {
        assertTrue(SkillOrder.save(player, List.of(20), HUNTER));
        assertFalse(SkillOrder.save(player, List.of(), HUNTER));
        assertFalse(SkillOrder.save(player, List.of(117, 117), HUNTER));
        assertFalse(SkillOrder.save(player, List.of(117, 13), HUNTER));
        assertEquals(List.of(20), SkillOrder.choices(player, HUNTER));
        player.putIntArray("bs2mc_skill_order", new int[]{117, 13, 117, -1, 9999});
        assertEquals(List.of(117), SkillOrder.choices(player, HUNTER));
    }

    @Test
    void previousMenuCannotSaveTheEditorOrApplyAnotherSkill() {
        var old = Menus.View.create("skills", List.of(117, 20));
        var fresh = Menus.View.create("skills", java.util.Arrays.asList(-2, null, 20, 117));
        assertNull(fresh.pick(old.token(), 0));
        assertNull(fresh.pick("skills", 2));
        assertNull(fresh.pick(fresh.token(), 1));
        assertNull(fresh.pick(fresh.token(), -1));
        assertEquals(117, fresh.pick(fresh.token(), 3));
    }

    private static Hero.Data hunter() {
        Path data = Path.of(System.getProperty("bs2mc.gameDir", ""), "Data");
        assumeTrue(Files.isRegularFile(data.resolve("Actors.rvdata2")));
        var d = new Hero.Data();
        d.actor = 8;
        var actor = Hero.dbActor(d.actor);
        d.level = actor.i("initial_level");
        var start = actor.list("equips");
        for (int i = 0; i < start.size(); i++) d.equips[i] = ((Number) start.get(i)).intValue();
        return d;
    }

    @Test
    void ringOmitsSpellsButIncludesTheSawBuffAndPreservesSelectionOnReorder() {
        var d = hunter();
        var arts = Skills.arts(d, Skills.available(d, List.of()));
        assertEquals(List.of(20, 117, 118), arts);
        SkillOrder.select(player, 117);
        var moved = SkillOrder.move(arts, 20, -1);
        assertEquals(List.of(118, 117, 20), moved);
        assertTrue(SkillOrder.save(player, moved, arts));
        assertEquals(117, SkillOrder.at(player, moved, 0));
        assertEquals(arts, SkillOrder.move(moved, 20, 1));
    }

    @Test
    void bothHandsSupplyArtsButTheSawBuffDoesNotWaitForABlow() {
        var d = hunter();
        assertEquals(HUNTER, Skills.available(d, List.of()));
        assertEquals(222, Skills.grant(d, 117).i("id"));
        assertEquals(65, Skills.grant(d, 20).i("id"));
        assertTrue(Skills.weaponArt(Skills.raw(117), d));
        assertTrue(Skills.weaponArt(Skills.raw(20), d));
        assertFalse(Skills.weaponArt(Skills.raw(118), d));
        assertFalse(Skills.weaponArt(Skills.raw(343), d));
        d.equips[0] = 367;
        assertTrue(Skills.available(d, List.of()).contains(343));
        assertTrue(Skills.weaponArt(Skills.raw(343), d));
    }

    @Test
    void swappingEquipmentFiltersTheCycleWithoutLosingItsOrderOrCastingAnUnrelatedSpell() {
        var d = hunter();
        assertTrue(SkillOrder.save(player, List.of(117, 20), Skills.available(d, List.of())));
        d.equips[0] = 0;
        assertEquals(List.of(20), SkillOrder.choices(player, Skills.available(d, List.of())));
        d.equips[1] = 0;
        var available = Skills.available(d, List.of());
        assertTrue(available.contains(13)); // sealed by the silver pistol
        assertEquals(0, SkillOrder.at(player, SkillOrder.choices(player, available), 0));
        d.equips[1] = 65;
        d.equips[0] = 222;
        assertEquals(List.of(117, 20), SkillOrder.choices(player, Skills.available(d, List.of())));
    }

    @Test
    void aChargedArtExpiresAndIsRecheckedForBothHandsSealsAndForgetting() {
        var d = hunter();
        var art = Skills.Armed.on(d, 117, 100);
        assertTrue(art.valid(d, HUNTER, 159));
        assertFalse(art.valid(d, HUNTER, 160));
        d.equips[1] = 0;
        assertFalse(art.valid(d, Skills.available(d, List.of()), 101));
        d.equips[1] = 65;
        var seal = new StateData(1, "", 0, 0, 0, 0, false, 0, "", "", List.of(new StateData.Feature(44, 117, 1)));
        assertFalse(art.valid(d, Skills.available(d, List.of(seal)), 101));
        d.forgotten.add(117);
        assertFalse(art.valid(d, Skills.available(d, List.of()), 101));
        d.forgotten.clear();
        d.equips[0] = 255;
        assertFalse(art.valid(d, HUNTER, 101));
    }

    @Test void savingTheEditorChecksTheTokenAndBothHandsAgain() {
        var view = Menus.View.create("skills", java.util.Arrays.asList(-2, -3, 20, 117, 118, null, 341));
        var token = view.token();
        var rows = List.of(6, 3, 2);
        SkillOrder.select(player, 117);
        assertFalse(SkillOrder.saveRows(player, view, "skills#stale", rows, HUNTER));
        assertFalse(SkillOrder.saveRows(player, view, token, rows, List.of(20, 117)));
        for (var bad : List.of(List.of(2, 2), List.of(0), List.of(1), List.of(5), List.of(7), List.of(-1)))
            assertFalse(SkillOrder.saveRows(player, view, token, bad, HUNTER));
        assertFalse(SkillOrder.custom(player));
        assertTrue(SkillOrder.saveRows(player, view, token, rows, HUNTER));
        assertEquals(List.of(341, 117, 20), SkillOrder.choices(player, HUNTER));
        assertEquals(117, SkillOrder.at(player, SkillOrder.choices(player, HUNTER), 0));
    }
}
