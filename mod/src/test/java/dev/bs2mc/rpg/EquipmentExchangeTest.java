package dev.bs2mc.rpg;

import static org.junit.jupiter.api.Assertions.*;

import dev.bs2mc.story.StoryState;
import org.junit.jupiter.api.Test;

class EquipmentExchangeTest {
    @Test void slotFilterPreservesEveryRingPosition() {
        assertTrue(Menus.fitsSlot(0, 'w', 0));
        assertFalse(Menus.fitsSlot(0, 'a', 1));
        for (int slot = 1; slot < Hero.SLOTS; slot++) {
            assertFalse(Menus.fitsSlot(slot, 'w', 0));
            for (int type = 1; type <= 4; type++)
                assertEquals(Math.min(slot, 4) == type, Menus.fitsSlot(slot, 'a', type));
        }
        assertFalse(Menus.fitsSlot(8, 'a', 4));
    }

    private final StoryState bag = new StoryState();
    private final Hero.Data hero = new Hero.Data();

    @Test
    void oldRowCannotSelectAnItemInTheNextView() {
        var rows = new java.util.ArrayList<String>();
        rows.add(null);
        rows.add("one");
        var old = Menus.View.create("hero", rows);
        rows.set(1, "two");
        var next = Menus.View.create("hero", rows);
        assertEquals("one", old.pick(old.token(), 1));
        assertNull(next.pick(old.token(), 1));
        assertNull(next.pick("hero", 1));
        assertNull(next.pick(next.token(), 0));
        assertNull(next.pick(next.token(), 2));
        assertNull(next.pick(next.token(), -1));
        assertEquals("two", next.pick(next.token(), 1));
    }

    private void reject(Menus.Act act) {
        int version = bag.version();
        assertFalse(act.exchange(bag, hero, id -> fail("Unexpected equipment change")));
        assertEquals(version, bag.version());
    }

    @Test
    void fullStackBlocksRemovalAndReplacementWithoutSpending() {
        hero.equips[0] = 101;
        bag.add('w', 101, 98);
        bag.add('w', 112, 1);
        var remove = new Menus.Act(hero, 0, 0);
        var replace = new Menus.Act(hero, 0, 112);
        assertTrue(remove.canEquip(bag, hero));
        assertTrue(replace.canEquip(bag, hero));
        bag.add('w', 101, 1); // Another player fills the last space while the menu is open.
        reject(remove);
        reject(replace);
        reject(new Menus.Act(hero, 0, 101));
        assertEquals(101, hero.weapon());
        assertEquals(99, bag.count('w', 101));
        assertEquals(1, bag.count('w', 112));
        bag.add('w', 101, -1);
        assertTrue(replace.exchange(bag, hero, id -> hero.equips[0] = id));
        assertEquals(112, hero.weapon());
        assertEquals(99, bag.count('w', 101));
        assertEquals(0, bag.count('w', 112));
        reject(remove);
    }

    @Test
    void noOpAndStalePicksCannotChangeAnotherRingOrTakeTheLastCopyTwice() {
        hero.equips[4] = 101;
        bag.add('a', 101, 1);
        bag.add('w', 101, 99);
        reject(new Menus.Act(hero, 4, 101));
        var on = new Menus.Act(hero, 5, 101);
        var other = new Menus.Act(hero, 6, 101);
        assertTrue(on.exchange(bag, hero, id -> hero.equips[5] = id));
        reject(other);
        var off = new Menus.Act(hero, 5, 0);
        assertTrue(off.exchange(bag, hero, id -> hero.equips[5] = id));
        reject(off);
        hero.equips[5] = 152;
        reject(on);
        assertEquals(101, hero.equip(4));
        assertEquals(152, hero.equip(5));
        assertEquals(1, bag.count('a', 101));
        assertEquals(99, bag.count('w', 101));
    }

    private Menus.View<Menus.Act> worn() {
        var acts = new java.util.ArrayList<Menus.Act>();
        acts.add(null);
        for (int k = 0; k < Hero.SLOTS; k++) acts.add(new Menus.Act("slot", k, k, hero.equip(k)));
        return Menus.View.create("hero", acts);
    }

    @Test void exchangingTwoFingersDoesNotRequireSpaceInTheSharedBag() {
        hero.equips[4] = 141;
        hero.equips[6] = 142;
        bag.add('a', 141, 99);
        var view = worn();
        assertTrue(Menus.moveRing(view, view.token(), 5, 7, hero));
        assertEquals(142, hero.equip(4));
        assertEquals(141, hero.equip(6));
        assertEquals(99, bag.count('a', 141));
        assertFalse(Menus.moveRing(view, view.token(), 5, 7, hero));
        var refreshed = worn();
        assertTrue(Menus.moveRing(refreshed, refreshed.token(), 7, 8, hero));
        assertEquals(0, hero.equip(6));
        assertEquals(141, hero.equip(7));
    }

    @Test void invalidFingerStaleTargetOrWrongTokenCannotMoveAnItem() {
        hero.equips[4] = 141;
        var view = worn();
        assertFalse(Menus.moveRing(view, "hero", 5, 8, hero));
        assertFalse(Menus.moveRing(view, view.token(), 5, 4, hero));
        assertFalse(Menus.moveRing(view, view.token(), 5, 9, hero));
        assertFalse(Menus.moveRing(view, view.token(), 5, 5, hero));
        assertFalse(Menus.moveRing(view, view.token(), 7, 8, hero));
        hero.equips[7] = 142;
        assertFalse(Menus.moveRing(view, view.token(), 5, 8, hero));
        assertEquals(141, hero.equip(4));
        assertEquals(142, hero.equip(7));
    }
}
