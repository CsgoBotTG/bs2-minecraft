package dev.bs2mc.rpg;

import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import dev.bs2mc.data.RObject;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;

class ItemMenuTest {
    @Test
    void combatBagAcceptsOnlyConsumableRecoveryForTheUser() {
        RObject item = new RObject("RPG::Item");
        RObject effect = new RObject("RPG::UsableItem::Effect");
        item.fields.put("effects", List.of(effect));
        item.fields.put("scope", 7);
        item.fields.put("occasion", 0);
        item.fields.put("consumable", true);
        for (int recovery : List.of(11, 12, 22)) {
            effect.fields.put("code", recovery);
            assertTrue(Menus.canUseInBattle(item));
        }
        effect.fields.put("code", 44);
        assertFalse(Menus.canUseInBattle(item));
        effect.fields.put("code", 11);
        RObject event = new RObject("RPG::UsableItem::Effect");
        event.fields.put("code", 44);
        item.fields.put("effects", List.of(effect, event));
        assertFalse(Menus.canUseInBattle(item));
        item.fields.put("effects", List.of(effect));
        item.fields.put("scope", 1);
        assertFalse(Menus.canUseInBattle(item));
        item.fields.put("scope", 11);
        item.fields.put("occasion", 2);
        assertFalse(Menus.canUseInBattle(item));
        item.fields.put("occasion", 1);
        assertTrue(Menus.canUseInBattle(item));
        item.fields.put("consumable", false);
        assertFalse(Menus.canUseInBattle(item));
    }

    @Test
    void keyCategoryDoesNotOverrideOccasionOrTarget() {
        RObject item = new RObject("RPG::Item");
        item.fields.put("itype_id", 2);
        item.fields.put("scope", 11);
        item.fields.put("occasion", 2);
        assertFalse(Menus.canUseFromMenu(item));
        RObject effect = new RObject("RPG::UsableItem::Effect");
        effect.fields.put("code", 44);
        item.fields.put("effects", List.of(effect));
        assertTrue(Menus.canUseFromMenu(item));
        for (int when : List.of(1, 3)) {
            item.fields.put("occasion", when);
            assertFalse(Menus.canUseFromMenu(item));
        }
        item.fields.put("occasion", 0);
        for (int target = 1; target <= 6; target++) {
            item.fields.put("scope", target);
            assertFalse(Menus.canUseFromMenu(item));
        }
    }

    @Test
    void ashesCanReturnToTheHubButTheBloodyKeyCannotBeConsumed() {
        assumeTrue(Files.isRegularFile(Path.of(System.getProperty("bs2mc.gameDir", ""), "Data", "Items.rvdata2")));
        RObject ashes = Hero.dbItem('i', 67);
        assertTrue(Menus.canUseFromMenu(ashes));
        assertFalse(ashes.b("consumable"));
        RObject effect = (RObject) ashes.list("effects").getFirst();
        assertEquals(44, effect.i("code"));
        assertEquals(36, effect.i("data_id"));
        for (int id : List.of(1, 3, 17)) assertTrue(Menus.canUseFromMenu(Hero.dbItem('i', id)), "I" + id);
        for (int id : List.of(30, 49, 68)) assertFalse(Menus.canUseFromMenu(Hero.dbItem('i', id)), "I" + id);
        assertTrue(Menus.canUseInBattle(Hero.dbItem('i', 3)));
        for (int id : List.of(30, 49, 67, 68)) assertFalse(Menus.canUseInBattle(Hero.dbItem('i', id)), "I" + id);
    }
}
