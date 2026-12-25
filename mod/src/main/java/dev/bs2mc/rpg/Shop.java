package dev.bs2mc.rpg;

import dev.bs2mc.data.RObject;
import dev.bs2mc.net.MenuPayload;
import dev.bs2mc.story.StoryState;
import java.util.ArrayList;
import java.util.List;
import java.util.function.IntConsumer;
import java.util.regex.Pattern;

/** A single event's shop, owned by its initiating player. Only the server knows the offers behind a row. */
final class Shop {
    private static final int PAGE_SIZE = 500; // MenuPayload permits 512 rows, including navigation.
    private static final int COMPOSE = 935, CANDY = 49;
    // All 21 entries in the game's one EasyCompose shop (152/e35) cost candy, not souls.
    private static final Pattern RECIPE = Pattern.compile("合成設定[:：]0,49,([0-9]+)");

    record Offer(char kind, int id, int price, int candy) {
        static Offer buy(int[] command, boolean compose) {
            char kind = switch (command[0]) { case 0 -> 'i'; case 1 -> 'w'; case 2 -> 'a'; default -> 0; };
            if (kind == 0) return null;
            RObject o = Hero.dbItem(kind, command[1]);
            if (o == null) return null;
            int price = command[2] == 0 ? o.i("price") : command[3];
            if (price < 0) return null;
            int candy = 0;
            if (compose) {
                var recipe = RECIPE.matcher(o.s("note"));
                if (!recipe.find()) return null; // An unsupported recipe must never become a free item.
                candy = Integer.parseInt(recipe.group(1));
                if (candy <= 0) return null;
            }
            return new Offer(kind, command[1], price, candy);
        }

        /** Scene_Shop#selling_price uses the database price, even when the merchant overrides the buy price. */
        static Offer sell(char kind, int id, RObject o) {
            return new Offer(kind, id, o.i("price") / 2, 0);
        }

        int limit(StoryState bag, int souls, boolean personal, boolean sell) {
            int held = bag.count(kind, id);
            if (sell) {
                if (!personal || price <= 0) return 0;
                return Math.min(held, (Hero.MAX_GOLD - souls) / price);
            }
            int space = 99 - held;
            if (price > 0) space = Math.min(space, souls / price);
            if (candy > 0) return personal ? Math.min(space, bag.count('i', CANDY) / candy) : 0;
            return space;
        }

        /** Recheck capacity, funding and ownership on the server tick that accepts the quantity. */
        boolean trade(StoryState bag, int souls, boolean personal, boolean sell, int number, IntConsumer changeGold) {
            if (number <= 0 || number > limit(bag, souls, personal, sell)) return false;
            if (candy > 0) bag.add('i', CANDY, -candy * number);
            bag.add(kind, id, sell ? -number : number);
            changeGold.accept((sell ? price : -price) * number);
            return true;
        }

        String cost(int n) {
            if (candy <= 0) return String.valueOf(price * n);
            String material = Hero.dbItem('i', CANDY).s("name") + " ×" + (candy * n);
            return price > 0 ? (price * n) + " + " + material : material;
        }
    }

    private enum Mode { MAIN, BUY, SELL, CLOSE }

    /** The offer is present on a goods row and on its confirmations. Only the latter have a positive quantity. */
    private record Choice(Mode mode, int page, Offer offer, int number) {
        Choice(Mode mode, int page) { this(mode, page, null, 0); }
    }

    private static final Choice MAIN = new Choice(Mode.MAIN, 0), EXIT = new Choice(Mode.CLOSE, 0);
    private final List<Offer> goods = new ArrayList<>();
    private final boolean purchaseOnly, compose;
    private Menus.View<Choice> view;
    private Choice back;

    private final MenuText ui;

    Shop(List<int[]> commands, boolean purchaseOnly, StoryState bag, MenuText ui) {
        this.ui = ui;
        this.purchaseOnly = purchaseOnly;
        this.compose = bag.sw(COMPOSE);
        for (int[] g : commands) {
            Offer o = Offer.buy(g, compose);
            if (o != null) goods.add(o);
        }
    }

    private String text(String key, Object... args) {
        return ui.get("screen.bs2mc." + key, args);
    }

    /** Rows and actions must stay in lockstep. Disabled rows have no underlying action. */
    private static final class Panel {
        final List<MenuPayload.Entry> rows = new ArrayList<>();
        final List<Choice> actions = new ArrayList<>();

        void add(String name, String about, String right, Choice choice) {
            add(name, about, right, choice, 0);
        }

        void add(String name, String about, String right, Choice choice, int icon) {
            rows.add(new MenuPayload.Entry(name, about, right, choice != null, false, icon));
            actions.add(choice);
        }
    }

    private MenuPayload send(Panel panel, String window, String title, int souls, Choice cancel) {
        back = cancel;
        if (cancel.mode != Mode.CLOSE) panel.add(text("trade_back"), "", "", cancel);
        else panel.add(text("trade_exit"), "", "", EXIT);
        view = Menus.View.create(window, panel.actions);
        return new MenuPayload(view.token(), title, ui.get("hud.bs2mc.hero_souls", souls), panel.rows);
    }

    MenuPayload open(StoryState bag, Hero.Data hero, boolean personal) {
        if (purchaseOnly) return list(bag, hero, personal, Mode.BUY, 0);
        var panel = new Panel();
        panel.add(text("trade_buy"), "", "", new Choice(Mode.BUY, 0));
        panel.add(text("trade_sell"), personal ? "" : text("trade_shared"), "", personal ? new Choice(Mode.SELL, 0) : null);
        return send(panel, "shop", text("shop"), hero.gold(), EXIT);
    }

    // Window_ItemCategory / Window_ShopSell include priced key items. Equipped gear is outside the bag.
    private List<Offer> offersToSell(StoryState bag) {
        List<Offer> result = new ArrayList<>(), keys = new ArrayList<>();
        for (char kind : new char[] {'i', 'w', 'a'}) for (int id : bag.owned(kind)) {
            RObject o = Hero.dbItem(kind, id);
            if (o == null || o.s("name").isBlank()) continue;
            (key(kind, o) ? keys : result).add(Offer.sell(kind, id, o));
        }
        result.addAll(keys);
        return result;
    }

    private static boolean key(char kind, RObject o) {
        return kind == 'i' && o.i("itype_id") == 2;
    }

    private MenuPayload list(StoryState bag, Hero.Data hero, boolean personal, Mode mode, int page) {
        boolean sell = mode == Mode.SELL;
        List<Offer> offers = sell ? offersToSell(bag) : goods;
        page = Math.min(page, Math.max(0, offers.size() - 1) / PAGE_SIZE);
        int start = page * PAGE_SIZE, end = Math.min(start + PAGE_SIZE, offers.size());
        var panel = new Panel();
        int[] ps = Hero.params(hero, hero.equips());
        for (Offer offer : offers.subList(start, end)) {
            RObject o = Hero.dbItem(offer.kind, offer.id);
            String about = !sell && offer.kind != 'i'
                    ? Menus.Act.putOn(hero, offer.kind, offer.id, o).preview(hero, ps, o, ui) : Menus.description(o);
            int owned = bag.count(offer.kind, offer.id);
            int max = offer.limit(bag, hero.gold(), personal, sell);
            if (sell && offer.price <= 0) about = text("trade_unsellable");
            else if (sell && max == 0) about = text("trade_wallet_full");
            else if (sell && key(offer.kind, o)) about = text("trade_key") + "\n" + about;
            else if (offer.candy > 0 && !personal) about = text("trade_shared");
            else if (!sell && owned >= 99) about = text("trade_stack_full");
            else if (!sell && max == 0) about = text(offer.price > hero.gold() ? "trade_short" : "trade_material_short") + "\n" + about;
            panel.add(o.s("name"), about, offer.cost(1) + "  [×" + owned + "]",
                    max > 0 ? new Choice(mode, page, offer, 0) : null, o.i("icon_index"));
        }
        if (panel.rows.isEmpty()) panel.add(text("trade_empty"), "", "", null);
        if (page > 0) panel.add(text("trade_prev"), "", "", new Choice(mode, page - 1));
        if (end < offers.size()) panel.add(text("trade_next"), "", "", new Choice(mode, page + 1));
        return send(panel, sell ? "shop_sell" : "shop_buy", text(sell ? "trade_sell" : "trade_buy"),
                hero.gold(), purchaseOnly ? EXIT : MAIN);
    }

    private MenuPayload quantity(StoryState bag, Hero.Data hero, boolean personal, Choice choice) {
        Offer offer = choice.offer;
        boolean sell = choice.mode == Mode.SELL;
        int max = offer.limit(bag, hero.gold(), personal, sell);
        if (max == 0) return list(bag, hero, personal, choice.mode, choice.page);
        var panel = new Panel();
        RObject o = Hero.dbItem(offer.kind, offer.id);
        int held = bag.count(offer.kind, offer.id);
        String warning = sell && key(offer.kind, o) ? text("trade_key") + "\n" : "";
        for (int n = 1; n <= max; n++) {
            int balance = hero.gold() + (sell ? 1 : -1) * offer.price * n;
            String about = warning + text("trade_total", held, held + (sell ? -n : n), hero.gold(), balance);
            if (offer.candy > 0) {
                int candy = bag.count('i', CANDY);
                about += "\n" + text("trade_material", Hero.dbItem('i', CANDY).s("name"), candy, candy - offer.candy * n);
            }
            panel.add(o.s("name") + " ×" + n, about, offer.cost(n), new Choice(choice.mode, choice.page, offer, n), o.i("icon_index"));
        }
        return send(panel, sell ? "shop_sell_count" : "shop_buy_count", text(sell ? "trade_sell" : "trade_buy"),
                hero.gold(), new Choice(choice.mode, choice.page));
    }

    /** Null ignores a stale or invalid packet. An empty payload ends the interpreter's wait. */
    MenuPayload pick(String token, int index, StoryState bag, Hero.Data hero, boolean personal, IntConsumer changeGold) {
        if (view == null || !view.token().equals(token)) return null;
        Choice choice = index == -1 ? back : view.pick(token, index);
        if (choice == null) return null;
        view = null; // Consume before changing inventory, even if a callback sends the same packet.
        if (choice.mode == Mode.CLOSE || bag.sw(COMPOSE) != compose) return closed();
        if (choice.mode == Mode.MAIN || (choice.mode == Mode.SELL && (!personal || purchaseOnly)))
            return open(bag, hero, personal);
        if (choice.offer != null) {
            if (choice.number == 0) return quantity(bag, hero, personal, choice);
            if (!choice.offer.trade(bag, hero.gold(), personal, choice.mode == Mode.SELL, choice.number, changeGold)) {
                var current = list(bag, hero, personal, choice.mode, choice.page);
                return new MenuPayload(current.kind(), current.title(), text("trade_changed") + "  ·  " + current.footer(), current.entries());
            }
        }
        return list(bag, hero, personal, choice.mode, choice.page);
    }

    static MenuPayload closed() {
        return new MenuPayload("close", "", "", List.of());
    }
}
