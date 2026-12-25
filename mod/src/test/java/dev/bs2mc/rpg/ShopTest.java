package dev.bs2mc.rpg;

import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import dev.bs2mc.net.MenuPayload;
import dev.bs2mc.story.Interpreter;
import dev.bs2mc.story.StoryData;
import dev.bs2mc.story.StoryState;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.function.BooleanSupplier;
import org.junit.jupiter.api.Test;

class ShopTest implements Interpreter.Host {
    private final StoryState bag = new StoryState();
    private final Hero.Data hero = new Hero.Data();
    private Shop shop;
    private MenuPayload menu;
    private boolean personal = true;

    public StoryState state() { return bag; }
    public void transfer(int map, int x, int y, int dir) { fail("Unexpected transfer"); }
    public void message(String face, int index, int pos, String text, List<String> choices, int cancel) {
        fail("Unexpected message");
    }

    private void data() {
        assumeTrue(Files.isRegularFile(Path.of(System.getProperty("bs2mc.gameDir", ""), "Data", "Items.rvdata2")));
        hero.actor = 3;
        hero.level = 1;
    }

    @Override public BooleanSupplier shop(List<int[]> commands, boolean purchaseOnly) {
        shop = new Shop(commands, purchaseOnly, bag, MenuText.EN);
        menu = shop.open(bag, hero, personal);
        return () -> menu.entries().isEmpty();
    }

    private void pick(int index, String expected) {
        menu = shop.pick(menu.kind(), index, bag, hero, personal, gold -> hero.gold += gold);
        assertNotNull(menu);
        assertEquals(expected, menu.window());
    }

    @Test
    void refusesOverflowAndNeverSpendsAnUnavailableStack() {
        var good = new Shop.Offer('w', 101, 100, 0);
        bag.add('w', 101, 98);
        int version = bag.version();
        assertEquals(1, good.limit(bag, 500, true, false));
        assertEquals(0, good.limit(bag, 99, true, false));
        assertEquals(0, good.limit(bag, Hero.MAX_GOLD - 99, true, true));
        for (int n : new int[] {-1, 0, 2, Integer.MAX_VALUE}) {
            assertFalse(good.trade(bag, 500, true, false, n, amount -> fail()));
            assertFalse(good.trade(bag, Hero.MAX_GOLD - 100, true, true, n, amount -> fail()));
        }
        assertFalse(good.trade(bag, 0, false, true, 1, amount -> fail()));
        assertEquals(version, bag.version());
    }

    @Test
    void libraryShopWaitsForExitAndHonoursThe500SoulGiftExactlyOnce() {
        data();
        hero.gold = 500;
        var script = new Interpreter(this, 101, 5, StoryData.common(14).list());
        script.tick();
        assertEquals("shop", menu.window());
        pick(0, "shop_buy");
        assertEquals(4, menu.entries().size()); // V11=0: I3 / I30 / I51 / Back
        pick(0, "shop_buy_count");
        assertEquals(3, menu.entries().size()); // 1 / 2 / Back
        assertTrue(menu.entries().getFirst().icon() > 0);
        assertEquals("200", menu.entries().getFirst().right());
        assertEquals("400", menu.entries().get(1).right());
        assertTrue(menu.entries().get(1).about().contains("500 → 100"));
        pick(-1, "shop_buy");
        assertEquals(500, hero.gold);
        pick(0, "shop_buy_count");
        String stale = menu.kind();
        pick(0, "shop_buy");
        assertNull(shop.pick(stale, 0, bag, hero, true, amount -> fail()));
        assertNull(shop.pick("shop", 0, bag, hero, true, amount -> fail()));
        assertEquals(300, hero.gold);
        assertEquals(1, bag.count('i', 3));
        pick(1, "shop_buy_count");
        pick(0, "shop_buy");
        assertEquals(1, bag.count('i', 30));
        assertEquals(0, hero.gold);
        assertFalse(menu.entries().getFirst().enabled());
        pick(-1, "shop");
        script.tick();
        assertTrue(script.running());
        pick(-1, "close");
        script.tick();
        assertFalse(script.running());
    }

    @Test
    void sellUsesBagOnlyAndRoundsEachUnitsDatabasePriceBeforeMultiplying() {
        data();
        hero.equips[0] = 112;
        bag.add('i', 51, 4); // 25 each
        bag.add('i', 68, 1); // price 0
        bag.add('i', 273, 1); // a priced key item
        shop(List.of(new int[] {0, 51, 1, 77}), false);
        pick(1, "shop_sell");
        assertEquals(4, menu.entries().size()); // Equipped W112 is not in the bag.
        assertFalse(menu.entries().get(1).enabled());
        assertNull(shop.pick(menu.kind(), 1, bag, hero, true, amount -> fail()));
        pick(0, "shop_sell_count");
        String stale = menu.kind();
        pick(2, "shop_sell");
        assertNull(shop.pick(stale, 0, bag, hero, true, amount -> fail()));
        assertEquals(36, hero.gold);
        assertEquals(1, bag.count('i', 51));
        pick(2, "shop_sell_count");
        assertTrue(menu.entries().getFirst().about().contains("\n")); // key warning
        pick(0, "shop_sell");
        assertEquals(1036, hero.gold);
        assertEquals(0, bag.count('i', 273));
        assertEquals(1, bag.count('i', 68));
        assertEquals(112, hero.equip(0));
        pick(-1, "shop");
        pick(0, "shop_buy");
        pick(0, "shop_buy_count");
        pick(1, "shop_buy");
        assertEquals(882, hero.gold); // 2 × custom price 77
        assertEquals(3, bag.count('i', 51));
    }

    @Test
    void rechecksOwnershipAndStockAfterSelectingTheQuantityScreen() {
        data();
        bag.add('w', 255, 2);
        shop(List.of(new int[] {0, 3, 0, 0}), false);
        pick(1, "shop_sell");
        pick(0, "shop_sell_count");
        bag.add('w', 255, -1);
        pick(1, "shop_sell");
        assertEquals(1, bag.count('w', 255));
        assertEquals(0, hero.gold);
        assertTrue(menu.footer().contains(MenuText.EN.get("screen.bs2mc.trade_changed")));
        pick(0, "shop_sell_count");
        personal = false;
        pick(0, "shop");
        assertFalse(menu.entries().get(1).enabled());
        assertFalse(menu.entries().get(1).about().isBlank());
        assertNull(shop.pick(menu.kind(), 1, bag, hero, false, amount -> fail()));
        assertEquals(1, bag.count('w', 255));
        assertEquals(0, hero.gold);
    }

    @Test
    void combinedOfferShowsBothCostsAtTheSelectedQuantity() {
        data();
        var mixed = new Shop.Offer('i', 71, 15, 5);
        assertEquals("30 + " + Hero.dbItem('i', 49).s("name") + " ×10", mixed.cost(2));
        bag.add('i', 49, 10);
        assertEquals(1, mixed.limit(bag, 29, true, false));
        assertEquals(2, mixed.limit(bag, 30, true, false));
    }

    @Test
    void candyShopIsPurchaseOnlyAndZeroSoulPriceStillCostsMaterials() {
        data();
        bag.add('i', 49, 10);
        var commands = StoryData.event(152, 35).pages().getFirst().list().subList(11, 34);
        var script = new Interpreter(this, 152, 35, commands);
        script.tick();
        assertTrue(bag.sw(935));
        assertEquals("shop_buy", menu.window());
        assertEquals(22, menu.entries().size()); // All 21 material requirements were recognised.
        pick(0, "shop_buy_count");
        assertEquals(3, menu.entries().size()); // I71 costs five I49 each.
        assertTrue(menu.entries().getFirst().about().contains("10 → 5"));
        assertTrue(menu.entries().get(1).about().contains("10 → 0"));
        pick(1, "shop_buy");
        assertEquals(0, bag.count('i', 49));
        assertEquals(2, bag.count('i', 71));
        assertEquals(0, hero.gold);
        assertFalse(menu.entries().getFirst().enabled());
        pick(-1, "close");
        script.tick();
        assertFalse(bag.sw(935));
    }
}
