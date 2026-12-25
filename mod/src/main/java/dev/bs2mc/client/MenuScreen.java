package dev.bs2mc.client;

import static dev.bs2mc.client.MenuSkin.*;

import com.mojang.blaze3d.platform.InputConstants;
import dev.bs2mc.net.MenuPayload;
import dev.bs2mc.net.MenuPickPayload;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import net.neoforged.neoforge.common.NeoForge;
import org.lwjgl.glfw.GLFW;

/**
 * A list menu from the server (dev.bs2mc.rpg.Menus): the game's shop, the hero's menu (Esc). Movement keys / arrows / mouse to choose,
 * Enter / click to pick (the list stays: the server sends it again as it changes), Esc to close. Under the list: the
 * line about the one chosen.
 */
public class MenuScreen extends ScaledMenu {
    public static final KeyMapping KEY = new KeyMapping("key.bs2mc.hero", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_I, EvadeKey.CATEGORY);
    /** The hero's skills (dev.bs2mc.rpg.Skills): V. */
    public static final KeyMapping SKILLS = new KeyMapping("key.bs2mc.skills", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_V, EvadeKey.CATEGORY);
    private static final int ROW = 16;
    private final MenuDetails details = new MenuDetails();
    private MenuPayload menu;
    private int selected = -1, top;
    private HeroScreen parent;
    private boolean bagOnly, gearOnly;
    private boolean gearChanged;
    private MenuDrag drag;
    private MenuArtEditor editor;
    private Row dropArea;
    private int previewRemoval = -1;
    private int hover = -1;
    private MenuGrid grid;
    private int firstLine;
    private static final int TAB = -100;
    private int page, pendingTab = -1;
    private int confirmationKey = GLFW.GLFW_KEY_UNKNOWN;
    private boolean allowSale;
    private java.util.List<MenuGrid.Page> pages = java.util.List.of();
    private java.util.Map<String, MenuGrid.Bookmark> positions = new java.util.HashMap<>();

    private void fromHero(HeroScreen home) {
        parent = home;
        if (!inventory()) return;
        gearOnly = home.section == 0;
        bagOnly = !gearOnly;
        positions = home.positions;
        if (bagOnly) openBag(home.section == HeroScreen.MAGIC ? 1 : 0);
    }

    private void openBag(int index) {
        pages = MenuGrid.pages(menu.entries(), GEAR_END);
        page = Math.clamp(index, 0, pages.size() - 1);
        restore();
    }

    private int bagStart() { return pages.get(page).first(); }
    private int bagEnd() { return pages.get(page).end(); }

    private boolean shopList() {
        return menu.window().equals("shop_buy") || menu.window().equals("shop_sell");
    }

    private String bookmark() { return bagOnly ? "bag" + page : menu.window(); }

    private void remember() {
        if (menu == null || !tiled() || selected < 0 || shopList() && selected == menu.entries().size() - 1) return;
        int offset = selected - (bagOnly ? bagStart() : 0);
        positions.put(bookmark(), new MenuGrid.Bookmark(menu.entries().get(selected), offset, firstLine));
    }

    private void restore() {
        grid = null;
        rows.clear();
        hover = -1;
        var mark = positions.get(bookmark());
        int first = bagOnly ? bagStart() : 0;
        int end = bagOnly ? bagEnd() : menu.entries().size() - 1;
        selected = mark == null ? (first < end ? first : -1) : mark.find(menu.entries(), first, end);
        firstLine = mark == null ? 0 : mark.firstLine();
    }

    private void switchTab(int index) {
        if (bagOnly) {
            remember();
            page = index;
            restore();
        } else if (shopList() && allowSale && index != (menu.window().equals("shop_sell") ? 1 : 0)) {
            // Go back through the server's live root view, which rechecks permission to sell.
            pendingTab = index;
            close();
        }
    }

    private boolean shortcuts() {
        return combatItems() || menu.window().equals("skills") && !menu.footer().startsWith("↕") || inventory() && !gearOnly && filteredSlot() < 0;
    }

    public MenuScreen(MenuPayload menu) {
        super(Component.translatable("screen.bs2mc.hero"));
        show(menu);
    }

    public MenuPayload displayed() { return menu; }

    private void show(MenuPayload m) {
        int bagChoice = bagOnly && selected >= 0 ? menu.entries().get(selected).binding() : 0;
        remember();
        details.reset();
        rows.clear();
        drag = null;
        grid = null;
        hover = -1;
        int previousSlot = filteredSlot();
        gearChanged = false;
        this.menu = m;
        if (editor != null) selected = 0;
        editor = null;
        if (m.window().equals("skills") && m.entries().size() >= 2 && m.footer().startsWith("↕") && minecraft.player != null
                && minecraft.player.connection.hasChannel(dev.bs2mc.net.SkillOrderPayload.TYPE)) {
            editor = new MenuArtEditor(m);
            return;
        }
        if (menu.window().equals("shop")) {
            allowSale = m.entries().size() >= 3 && m.entries().get(1).enabled();
            selected = Math.max(0, pendingTab);
            if (pendingTab >= 0 && m.entries().get(pendingTab).enabled()) pick(pendingTab);
            pendingTab = -1;
            return;
        }
        if (shopList()) { restore(); return; }
        if (quantity()) { selected = 0; return; }
        if (inventory()) {
            top = GEAR_END;
            if (filteredSlot() > 0) bagOnly = false;
            else if (parent != null && !gearOnly) bagOnly = true;
            if (bagOnly) { openBag(page); return; }
            if (filteredSlot() > 0) {
                selected = GEAR_END;
                if (bagChoice > 0) {
                    selected = MenuGrid.replacement(m.entries(), GEAR_END + 1, bagChoice);
                    gearChanged = selected == m.entries().size() - 1;
                } else if (previousSlot == filteredSlot()) {
                    // The exchange was refused. Do not select the next player's remaining item.
                    selected = previousSlot;
                    gearChanged = true;
                } else if (previewRemoval == filteredSlot() && unequipIndex() >= 0) selected = unequipIndex();
                else move(1);
                previewRemoval = -1;
                return;
            }
            // Do not leave focus on a consumable after changing equipment.
            if (previousSlot > 0) selected = previousSlot;
        }
        if (selected < 0 || selected >= m.entries().size() || m.entries().get(selected).header()) {
            selected = -1;
            for (int k = 0; k < m.entries().size() && selected < 0; k++) if (!m.entries().get(k).header()) selected = k;
        }
    }

    /** Hooked up from Bs2McClient. */
    public static void register(IEventBus modEventBus) {
        MenuPayload.receiver = p -> Minecraft.getInstance().execute(() -> {
            Minecraft mc = Minecraft.getInstance();
            if (p.entries().isEmpty()) {
                if (mc.screen instanceof MenuScreen s && (p.kind().equals("close") || s.menu.window().equals(p.window())))
                    mc.setScreen(null);
            } else if (mc.screen instanceof MenuScreen s && (s.menu.window().equals(p.window())
                    || s.menu.window().startsWith("shop") && p.window().startsWith("shop"))) s.show(p);
            else if (mc.screen instanceof HeroScreen home && home.accept(p.window())) {
                MenuScreen next = new MenuScreen(p);
                next.fromHero(home);
                mc.setScreen(next);
            } else if (mc.screen == null || !(p.window().equals("hero") || p.window().equals("skills")
                    || p.window().equals("combat_items"))) mc.setScreen(new MenuScreen(p));
        });
        NeoForge.EVENT_BUS.addListener(HeroScreen::opening);
        NeoForge.EVENT_BUS.addListener(HeroScreen::releaseEscape);
        modEventBus.addListener((RegisterKeyMappingsEvent event) -> { event.register(KEY); event.register(SKILLS); });
        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post e) -> {
            Minecraft mc = Minecraft.getInstance();
            while (KEY.consumeClick())
                if (mc.player != null && mc.screen == null) {
                    if (mc.level != null && mc.level.dimension() == dev.bs2mc.map.MapWorld.WONDERLAND) {
                        var home = new HeroScreen();
                        mc.setScreen(home);
                        home.inventory();
                    } else ClientPacketDistributor.sendToServer(new MenuPickPayload("hero", -2));
                }
            while (SKILLS.consumeClick())
                if (mc.player != null && mc.screen == null) ClientPacketDistributor.sendToServer(new MenuPickPayload("skills", -2));
        });
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float a) {
        g.fill(0, 0, width, height, combatItems() ? 0x30000000 : 0x80000000);
    }

    private static final int GEAR_END = 9; // header, eight equipment slots, then the bag header
    private record Row(int index, int left, int top, int right, int bottom) {
        boolean contains(double x, double y) { return x >= left && x < right && y >= top && y < bottom; }
    }
    private final java.util.List<Row> rows = new java.util.ArrayList<>();

    private int filteredSlot() {
        if (menu != null && inventory()) {
            for (int i = 1; i < GEAR_END; i++)
                if (!menu.entries().get(i).right().isEmpty()) return i;
        }
        return -1;
    }

    private boolean inventory() {
        return menu.window().equals("hero") && menu.entries().size() > GEAR_END && menu.entries().get(GEAR_END).header();
    }

    private boolean combatItems() {
        return menu.window().equals("combat_items");
    }

    private String fit(String text, int w) {
        return MenuSkin.fit(font, text, w);
    }

    private int row(GuiGraphicsExtractor g, int i, int x, int y, int w, int h) {
        var e = menu.entries().get(i);
        rows.add(new Row(i, x, y, x + w, y + h));
        MenuSkin.row(g, x, y, w, h - 1, focused() == i);
        return e.enabled() ? PAPER : DIM;
    }

    static int icon(GuiGraphicsExtractor g, MenuPayload.Entry item, int x, int y, int size) {
        if (item.icon() >= 0) return icon(g, item.icon(), x, y, size);
        var spirit = dev.bs2mc.rpg.Hero.spirit(-item.icon());
        return spirit != null && MenuSkin.face(g, spirit.s("face_name"), spirit.i("face_index"), x, y, size) ? size + 3 : 0;
    }

    static int icon(GuiGraphicsExtractor g, int index, int x, int y, int size) {
        if (index <= 0) return 0;
        var image = BattlerTextures.system("IconSet");
        int[] dim = BattlerTextures.size(image);
        int cols = dim[0] / 24;
        if (cols == 0 || index >= cols * (dim[1] / 24)) return 0;
        g.blit(net.minecraft.client.renderer.RenderPipelines.GUI_TEXTURED, image, x, y,
                (index % cols) * 24, (index / cols) * 24, size, size, 24, 24, dim[0], dim[1]);
        return size + 3;
    }

    private boolean gearPage() {
        return parent != null && inventory() && !bagOnly;
    }

    private Row replacements;

    private void gearPage(GuiGraphicsExtractor g, int x, int y, int w, int h) {
        boolean choosing = filteredSlot() > 0;
        if (w >= 396 && h >= 185) {
            int side = Math.min(132, w - 290);
            MenuGear.status(g, font, x, y, side, h, focused() > GEAR_END ? highlighted() : null);
            g.fill(x + side + 1, y + 3, x + side + 2, y + h - 4, RULE);
            x += side + 6;
            w -= side + 6;
        }
        int desc = choosing ? Math.clamp(h / 4, 41, 64) : Math.clamp(h / 3, 54, 80);
        details.draw(g, font, highlighted(), x, y, w, desc, false, true, false);
        g.fill(x + 4, y + desc, x + w - 4, y + desc + 1, RULE);
        int start = y + desc + 5;
        int available = h - desc - 6;
        int rowHeight = choosing ? Math.clamp((available - 50) / 3, 24, 55) : available / 2;
        int step = (w - 6) / 4;
        for (int k = 0; k < 8; k++) {
            int left = x + 3 + (k % 4) * step;
            int top = start + (k / 4) * rowHeight;
            gearCell(g, k, left, top, step - 1, rowHeight);
        }
        if (choosing) {
            int top = start + rowHeight * 2 + 2;
            replacements = new Row(-1, x, top, x + w, y + h - 22);
            choices(g, x, top, w, y + h - top);
        }
    }

    private void gearCell(GuiGraphicsExtractor g, int k, int x, int y, int w, int h) {
        var entry = menu.entries().get(k + 1);
        int color = row(g, k + 1, x, y, w, h);
        if (!entry.right().isEmpty()) g.fill(x, y + h - 2, x + w, y + h - 1, GOLD);
        boolean empty = entry.name().endsWith("—");
        int split = entry.name().indexOf(": ");
        String type = split < 0 ? "" : entry.name().substring(0, split);
        String name = split < 0 ? entry.name() : entry.name().substring(split + 2);
        int room = w - (empty ? 9 : 18);
        if (k >= 4 && font.width(type) > room) type = fit(type.substring(0, type.length() - 1), room - 9) + " " + (k - 3);
        g.text(font, fit(type, room), x + 5, y + 3, BLUE, false);
        if (!empty) {
            int remove = x + w - 13;
            rows.addFirst(new Row(-10 - k, remove, y, x + w, y + 13));
            g.text(font, "×", remove + 3, y + 3, hover == -10 - k ? LOSS : DIM, false);
        }
        if (h >= 46) {
            int size = Math.min(32, h - 28);
            icon(g, entry.icon(), x + (w - size) / 2, y + (h - size) / 2, size);
            g.centeredText(font, fit(name, w - 6), x + w / 2, y + h - 12, empty ? DIM : color);
        } else {
            int size = Math.min(18, h - 14);
            int pad = icon(g, entry.icon(), x + 4, y + (h + 11 - size) / 2, size);
            g.text(font, fit(name, w - 8 - pad), x + 4 + pad, y + (h + 1) / 2, empty ? DIM : color, true);
        }
    }

    private void equipment(GuiGraphicsExtractor g, int x, int y, int w, int h) {
        g.centeredText(font, fit(menu.entries().getFirst().name(), w - 10), x + w / 2, y + 5, GOLD);
        int cell = (w - 10) / 2, slot = (h - 20) / 4;
        for (int k = 0; k < 8; k++) {
            var entry = menu.entries().get(k + 1);
            int sx = x + 4 + k % 2 * (cell + 2), sy = y + 17 + k / 2 * slot;
            int color = row(g, k + 1, sx, sy, cell, slot);
            if (!entry.right().isEmpty()) g.fill(sx, sy + slot - 2, sx + cell, sy + slot - 1, GOLD);
            if (!entry.name().endsWith("—") && cell > 66 && slot >= 22) {
                int remove = sx + cell - 14;
                rows.addFirst(new Row(-10 - k, remove, sy, sx + cell, sy + 12));
                g.text(font, "×", remove + 3, sy + 2, PAPER, false);
            }
            int size = Math.min(16, slot - 3);
            int pad = icon(g, entry.icon(), sx + 4, sy + (slot - size) / 2, size);
            String name = entry.name();
            if (slot < 22) {
                g.text(font, fit(name, cell - 8 - pad), sx + 5 + pad, sy + (slot - 10) / 2, color, false);
                continue;
            }
            int split = name.indexOf(": ");
            if (split > 0) {
                g.text(font, fit(name.substring(0, split), cell - 19 - pad), sx + 5 + pad, sy + 2, GOLD, false);
                name = name.substring(split + 2);
            }
            g.text(font, fit(name, cell - 8 - pad), sx + 5 + pad, sy + slot - 11, color, false);
        }
    }

    private boolean tiled() {
        return bagOnly || shopList();
    }

    private MenuGrid grid() {
        if (grid == null) grid = new MenuGrid(menu.entries(), bagOnly ? bagStart() : 0,
                bagOnly ? bagEnd() : menu.entries().size() - 1);
        return grid;
    }

    private void tiles(GuiGraphicsExtractor g, int x, int y, int w, int h) {
        var layout = grid();
        int count = layout.lines.size(), focus = layout.lineOf(selected);
        int cell = (w - 12) / 2, stride = h >= 170 ? 31 : 26;
        int visible = Math.max(1, (h - 8) / stride);
        firstLine = Math.clamp(firstLine, 0, Math.max(0, count - visible));
        if (focus >= 0) firstLine = Math.clamp(firstLine, Math.max(0, focus - visible + 1), focus);
        for (int i = firstLine; i < Math.min(count, firstLine + visible); i++) {
            var line = layout.lines.get(i);
            int sy = y + 4 + (i - firstLine) * stride;
            if (line.header()) {
                g.text(font, fit(menu.entries().get(line.left()).name(), w - 16), x + 7, sy + 8, GOLD, false);
                g.fill(x + 6, sy + 21, x + w - 8, sy + 22, 0x80574C46);
            } else {
                tile(g, line.left(), x + 4, sy, cell, stride);
                if (line.right() >= 0) tile(g, line.right(), x + 6 + cell, sy, cell, stride);
            }
        }
        scrollbar(g, x + w - 4, y + 4, h - 8, firstLine, visible, count);
    }

    private void tile(GuiGraphicsExtractor g, int index, int x, int y, int w, int h) {
        var entry = menu.entries().get(index);
        int color = row(g, index, x, y, w, h);
        int size = h >= 30 ? 24 : 20;
        int pad = icon(g, entry, x + 5, y + (h - size) / 2, size);
        int room = w - pad - 10;
        int ty = y + (h - 22) / 2;
        g.text(font, fit(entry.name(), room), x + pad + 5, entry.right().isEmpty() ? ty + 6 : ty, color, true);
        String value = fit(entry.right(), room);
        int right = x + w - 5 - font.width(value);
        g.text(font, value, right, ty + 12, MenuDetails.ready(entry) ? GOLD : DIM, false);
        int slot = Hotbar.assigned(entry.binding());
        if (slot >= 0) {
            String key = "[" + Hotbar.keyLabel(slot) + "]";
            g.text(font, fit(key, right - x - pad - 9), x + pad + 5, ty + 12, BLUE, false);
        }
    }

    private void list(GuiGraphicsExtractor g, int first, int end, int x, int y, int w, int h) {
        int listHeight = filteredSlot() > 0 ? h - 21 : h;
        int visible = Math.max(1, (listHeight - 8) / ROW);
        var entries = menu.entries();
        top = Math.clamp(top, first, Math.max(first, end - visible));
        if (selected >= first && selected < top) top = selected;
        if (selected < end && selected >= top + visible) top = selected - visible + 1;
        for (int k = top; k < Math.min(end, top + visible); k++) {
            var e = entries.get(k);
            int ry = y + 4 + (k - top) * ROW;
            if (e.header()) {
                g.text(font, fit(e.name(), w - 14), x + 6, ry + 2, GOLD, false);
                continue;
            }
            int color = row(g, k, x + 4, ry, w - 10, ROW);
            int right = font.width(e.right());
            if (gearPage() && k > GEAR_END && w >= 220) {
                var changes = MenuGear.changes(e.about());
                if (!changes.isEmpty()) {
                    var firstChange = changes.getFirst();
                    String delta = firstChange.delta();
                    right += font.width(delta) + 10;
                    g.text(font, delta, x + w - 10 - right, ry + 3, firstChange.color(), true);
                }
            }
            int pad = icon(g, e, x + 8, ry + 1, ROW - 3);
            g.text(font, fit(e.name(), w - 25 - right - pad), x + 9 + pad, ry + 3, color, true);
            if (right > 0) g.text(font, e.right(), x + w - 10 - font.width(e.right()), ry + 3, e.enabled() ? GOLD : DIM, false);
        }
        int count = end - first;
        scrollbar(g, x + w - 4, y + 4, listHeight - 8, top - first, visible, count);
    }

    // Filtered hero views end in Back, optionally preceded by Unequip.
    // Every actual item has a quantity in the right column, even if disabled.
    private int unequipIndex() {
        int i = menu.entries().size() - 2;
        return i > GEAR_END && menu.entries().get(i).right().isEmpty() ? i : -1;
    }

    private void choices(GuiGraphicsExtractor g, int x, int y, int w, int h) {
        int back = menu.entries().size() - 1, off = unequipIndex();
        int end = off < 0 ? back : off;
        list(g, gearPage() ? GEAR_END + 1 : GEAR_END, end, x, y, w, h);
        if (end == GEAR_END + 1) {
            var empty = Component.translatable("screen.bs2mc.no_matching_gear");
            int ty = y + (h - 32) / 2;
            for (var line : font.split(empty, w - 16)) {
                g.text(font, line, x + (w - font.width(line)) / 2, ty, DIM, false);
                ty += font.lineHeight + 1;
            }
        }
        int half = (w - 12) / 2;
        if (off >= 0) actionButton(g, off, x + 4, y + h - 22, half, false);
        actionButton(g, back, x + w - half - 4, y + h - 22, half, true);
    }

    private void actionButton(GuiGraphicsExtractor g, int index, int x, int y, int w, boolean back) {
        boolean focus = focused() == index;
        rows.add(new Row(index, x, y, x + w, y + 18));
        MenuSkin.row(g, x, y, w, 18, focus);
        String label = Component.translatable(back ? "screen.bs2mc.bag" : "screen.bs2mc.unequip").getString();
        if (back && font.width(label + "  Esc") <= w - 8) label += "  Esc";
        int color = menu.entries().get(index).enabled() ? (focus ? GOLD : PAPER) : DIM;
        g.centeredText(font, fit(label, w - 6), x + w / 2, y + 5, color);
    }

    private boolean quantity() {
        return menu.window().equals("shop_buy_count") || menu.window().equals("shop_sell_count");
    }

    private void adjust(int amount) {
        selected = Math.clamp(selected + amount, 0, menu.entries().size() - 2);
    }

    private void quantity(GuiGraphicsExtractor g, int x, int y, int w, int h) {
        int last = menu.entries().size() - 1, cx = x + w / 2, cy = y + h / 3;
        var item = menu.entries().get(selected);
        int cell = Math.min(46, w / 7);
        String[] steps = {"−10", "−1", "+1", "+10"};
        for (int i = 0; i < 4; i++) {
            int sx = cx + (i < 2 ? i - 3 : i - 1) * cell;
            rows.add(new Row(-i - 2, sx, cy - 10, sx + cell - 1, cy + 10));
            boolean enabled = i < 2 ? selected > 0 : selected < last - 1;
            MenuSkin.row(g, sx, cy - 10, cell - 1, 20, enabled && hover == -i - 2);
            g.centeredText(font, steps[i], sx + cell / 2, cy - 4, enabled ? GOLD : DIM);
        }
        int size = h >= 174 ? 34 : 24;
        int pad = item.icon() > 0 ? size + 8 : 0;
        int top = y + (cy - y - size - 10) / 2;
        String unit = label("trade_unit") + "  " + menu.entries().getFirst().right();
        String name = fit(item.name(), w - pad - 12);
        int left = cx - (Math.max(font.width(name), font.width(unit)) + pad) / 2;
        if (pad > 0) icon(g, item.icon(), left, top, size);
        g.text(font, name, left + pad, top + size / 2 - 11, PAPER, true);
        g.text(font, unit, left + pad, top + size / 2 + 3, BLUE, false);
        g.centeredText(font, (selected + 1) + " / " + last, cx, cy - 4, PAPER);
        int total = cy + h / 8;
        g.centeredText(font, label("trade_total_label") + "  " + item.right(), cx, total, GOLD);
        int ty = total + h / 9;
        for (var line : font.split(Component.literal(item.about()), w - 12)) {
            g.text(font, line, cx - font.width(line) / 2, ty, PAPER, true);
            ty += 11;
        }
        int by = y + h - Math.max(26, h / 5);
        row(g, selected, cx - cell * 3, by, 3 * cell - 2, 23);
        row(g, last, cx + 1, by, 3 * cell - 2, 23);
        g.centeredText(font, menu.title() + " ×" + (selected + 1), cx - 3 * cell / 2, by + 7, GOLD);
        g.centeredText(font, menu.entries().get(last).name() + "  Esc", cx + 3 * cell / 2, by + 7, hover == last ? GOLD : BLUE);
    }

    private void shopRoot(GuiGraphicsExtractor g, int x, int y, int w, int h) {
        int button = Math.min(w - 18, 230), left = x + (w - button) / 2;
        int height = Math.min(32, h / 5);
        for (int i = 0; i < menu.entries().size(); i++) {
            int top = y + 6 + i * height;
            int color = row(g, i, left, top, button, height);
            g.centeredText(font, menu.entries().get(i).name(), x + w / 2, top + (height - 9) / 2,
                    i == focused() && menu.entries().get(i).enabled() ? GOLD : color);
        }
        int ty = y + height * 3 + 14;
        for (var line : font.split(Component.literal(highlighted().about()), w - 14)) {
            g.text(font, line, x + (w - font.width(line)) / 2, ty, DIM, false);
            ty += 11;
        }
    }

    private String label(String key) { return Component.translatable("screen.bs2mc." + key).getString(); }

    private void tab(GuiGraphicsExtractor g, int index, int x, int y, int w, String title, boolean active) {
        rows.add(new Row(TAB - index, x, y, x + w, y + 18));
        if (hover == TAB - index) MenuSkin.row(g, x, y, w, 18, false);
        if (active) g.fill(x + 2, y + 17, x + w - 2, y + 19, GOLD);
        g.centeredText(font, fit(title, w - 4), x + w / 2, y + 5, active ? GOLD : BLUE);
    }

    private void header(GuiGraphicsExtractor g, int x, int y, int w, String info) {
        int left = x + 11, end = x + w - 11;
        if (bagOnly) {
            int maximum = Math.min(87, (w - 22) / pages.size());
            for (int i = 0; i < pages.size(); i++) {
                String title = i == 0 ? label("inventory") : menu.entries().get(pages.get(i).first() - 1).name();
                int step = w < 424 ? Math.min(maximum, font.width(title) + 13) : maximum;
                tab(g, i, left, y + 6, step - 1, title, page == i);
                left += step;
            }
        } else if (shopList() && allowSale) {
            tab(g, 0, left, y + 6, 74, label("trade_buy"), menu.window().equals("shop_buy"));
            tab(g, 1, left + 76, y + 6, 74, label("trade_sell"), menu.window().equals("shop_sell"));
            left += 150;
        } else {
            String title = gearPage() ? label("equipment") : menu.title();
            if (gearPage() && filteredSlot() > 0) title += "  ·  " + menu.entries().get(GEAR_END).name();
            if (gearChanged) title = menu.entries().get(GEAR_END).name() + "  ·  " + label("gear_changed");
            String text = fit(title, w - 22);
            g.text(font, text, left, y + 11, GOLD, true);
            left += font.width(text);
        }
        if (bagOnly && left + 6 + font.width(info) > end && info.contains(" / "))
            info = info.substring(0, info.indexOf(" / "));
        if (left + 6 + font.width(info) <= end)
            g.text(font, info, end - font.width(info), y + 11, menu.window().startsWith("shop") ? GOLD : BLUE, true);
        g.fill(x + 10, y + 26, x + w - 10, y + 27, RULE);
    }

    private MenuPayload.Entry highlighted() {
        int focus = focused();
        return focus >= 0 ? menu.entries().get(focus) : null;
    }

    @Override
    public void mouseMoved(double x, double y) {
        if (editor != null) { editor.mouseMoved(); return; }
        if (drag != null) return;
        double mx = local(x), my = local(y);
        if (!details.contains(mx, my)) hover = rowAt(mx, my);
        if (hover <= -10 && -hover - 9 == filteredSlot()) hover = unequipIndex();
    }

    @Override
    void drawMenu(GuiGraphicsExtractor g, int mouseX, int mouseY, float a) {
        if (editor != null) { editor.draw(g, font, menuWidth(), menuHeight(), mouseX, mouseY); return; }
        rows.clear();
        boolean combat = combatItems();
        int viewport = menuHeight() - (shortcuts() ? 24 : 0);
        int w = Math.min(menuWidth() - 18, combat ? Math.clamp(menuWidth() / 2 - 12, 144, 215) : 516);
        int h = Math.min(viewport - 12, combat ? 88 + Math.min(5, menu.entries().size()) * ROW : 309);
        if (bagOnly && w >= 424) {
            // Fixed while switching tabs, without reserving eight empty rows in a new game.
            int lines = 0;
            for (var section : pages) lines = Math.max(lines, (section.end() - section.first() + 1) / 2);
            h = Math.min(h, Math.max(212, 45 + lines * 31));
        }
        if (shopList() || quantity()) h = Math.min(h, 226);
        if (quantity()) w = Math.min(w, 344);
        if (menu.window().equals("shop")) {
            h = Math.min(h, 202);
            w = Math.min(w, 328);
        }
        int x = combat ? 9 : (menuWidth() - w) / 2;
        int y = (viewport - h) / 2;
        panel(g, x, y, w, h);
        String info = menu.footer();
        if (gearPage() && w >= 424 && h >= 222) {
            boolean ring = drag != null && drag.moving() && drag.row >= 5 && drag.row < GEAR_END;
            info = label(ring ? "gear_switch" : filteredSlot() > 0 ? "gear_compare" : "gear_choose");
        }
        if (bagOnly && dev.bs2mc.net.HeroPayload.shown != null) {
            var stats = dev.bs2mc.net.HeroPayload.shown;
            info = "MP  " + stats.mp() + " / " + stats.mmp();
            if (minecraft.player != null && page == 0) {
                int hp = Math.round(minecraft.player.getHealth() / Math.max(1F, minecraft.player.getMaxHealth()) * stats.mhp());
                info = "HP  " + hp + " / " + stats.mhp() + (w < 424 ? "" : "    " + info);
            }
        }
        int heading = shopList() && allowSale ? 150 : font.width(menu.title());
        boolean hint = !info.isEmpty() && (info.startsWith("↕") || !inventory()
                && heading + font.width(info) > w - 28);
        header(g, x, y, w, hint ? "" : info);
        x += 7;
        w -= 14;
        y += 29;
        h -= 37;
        if (hint) {
            var lines = font.split(Component.literal(info), w - 12);
            h -= 4 + lines.size() * 10;
            int at = y + h + 4;
            for (var line : lines) {
                g.text(font, line, x + 6, at, BLUE, true);
                at += 10;
            }
        }
        dropArea = replacements = null;
        if (gearPage()) {
            gearPage(g, x, y, w, h);
            drawDrag(g, mouseX, mouseY);
            return;
        }
        if (menu.window().equals("shop")) {
            shopRoot(g, x, y, w, h);
            return;
        }
        if (quantity()) {
            quantity(g, x, y, w, h);
            return;
        }
        boolean side = w >= 410 && (tiled() || menu.window().equals("skills"));
        int detail = combat ? 38 : Math.clamp(h * 2 / 5, 58, 90);
        int bodyW = side ? w * 62 / 100 : w;
        int bodyH = side ? h : h - detail - 2;
        if (shortcuts()) dropArea = new Row(-1, x, y, x + bodyW, y + bodyH);
        if (tiled()) {
            tiles(g, x, y, bodyW, bodyH - (shopList() ? 22 : 0));
            if (shopList()) {
                int back = menu.entries().size() - 1;
                int by = y + bodyH - 20;
                row(g, back, x + 4, by, bodyW - 10, 19);
                g.centeredText(font, menu.entries().get(back).name() + "  Esc", x + bodyW / 2, by + 5, BLUE);
            }
            if (selected < 0) g.centeredText(font, Component.translatable("screen.bs2mc.empty"), x + bodyW / 2, y + bodyH / 2, DIM);
        } else if (inventory() && bodyH >= 108) {
            int gear = w / 2;
            equipment(g, x, y, gear, bodyH);
            if (filteredSlot() > 0) choices(g, x + gear + 3, y, w - gear - 3, bodyH);
            else list(g, GEAR_END, menu.entries().size(), x + gear + 3, y, w - gear - 3, bodyH);
        } else list(g, 0, menu.entries().size(), x, y, bodyW, bodyH);
        if (side) g.fill(x + bodyW, y + 3, x + bodyW + 1, y + h - 4, RULE);
        else g.fill(x + 4, y + bodyH, x + w - 4, y + bodyH + 1, RULE);
        details.draw(g, font, highlighted(), side ? x + bodyW + 2 : x, side ? y : y + bodyH + 2,
                side ? w - bodyW - 2 : w, side ? h : detail, side, inventory() || shopList(), tiled() || side);
        drawDrag(g, mouseX, mouseY);
    }

    private int focused() {
        return !quantity() && hover >= 0 && drag == null ? hover : selected;
    }

    private void drawDrag(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        if (drag != null && drag.moving()) {
            mouseX = drag.x();
            mouseY = drag.y();
        }
        if (shortcuts()) {
            int chosen = focused() < 0 ? 0 : menu.entries().get(focused()).binding();
            int target = Hotbar.hit(mouseX, mouseY, menuWidth(), menuHeight());
            Hotbar.render(g, chosen, menuWidth(), menuHeight(), target, drag);
        }
        if (drag == null || !drag.moving()) return;
        if (drag.slot >= 0 && dropArea != null && dropArea.contains(mouseX, mouseY)) {
            g.fill(dropArea.left, dropArea.top, dropArea.right, dropArea.bottom, 0x2F83B1C9);
            g.fill(dropArea.left, dropArea.top, dropArea.left + 2, dropArea.bottom, GOLD);
        }
        boolean equipped = inventory() && drag.row > 0 && drag.row < GEAR_END;
        if (equipped && drag.row >= 5 || equipmentTarget(drag.row) > 0) {
            int target = rowAt(mouseX, mouseY);
            for (Row row : rows) if (row.index == target && (equipped ? row.index >= 5 && row.index < GEAR_END
                    && row.index != drag.row : row.index == filteredSlot()))
                g.fill(row.left, row.top, row.right, row.bottom, 0x5084C9D8);
        }
        if (drag.item.binding() == 0 && !equipped && equipmentTarget(drag.row) < 0) return;
        g.fill(mouseX - 10, mouseY - 10, mouseX + 10, mouseY + 10, 0xE4141A20);
        if (icon(g, drag.item.icon(), mouseX - 9, mouseY - 9, 18) == 0)
            g.centeredText(font, fit(drag.item.name(), 18), mouseX, mouseY - 4, GOLD);
    }

    private int equipmentTarget(int row) {
        if (filteredSlot() < 0 || row <= GEAR_END || row >= menu.entries().size() - 1
                || menu.entries().get(row).right().isEmpty()) return -1;
        return filteredSlot();
    }

    private void move(int d) {
        if (quantity()) { adjust(d); return; }
        var entries = menu.entries();
        if (bagOnly || gearOnly && filteredSlot() < 0) {
            int from = bagOnly ? bagStart() : 1, to = bagOnly ? bagEnd() : GEAR_END;
            int k = selected < from ? from : selected;
            for (int i = from; i < to; i++) {
                k = from + Math.floorMod(k - from + d, to - from);
                if (!entries.get(k).header()) { selected = k; return; }
            }
            return;
        }
        int n = entries.size(), k = selected;
        for (int i = 0; i < n; i++) {
            k = (k + d + n) % n;
            if (!entries.get(k).header()) { selected = k; return; }
        }
    }

    private void navigate(MenuDirection direction) {
        if (quantity()) { adjust(direction.quantityStep); return; }
        if (tiled() && (direction == MenuDirection.UP || direction == MenuDirection.DOWN)) {
            selected = shopList() && selected == menu.entries().size() - 1
                    ? 0 : grid().vertical(selected, direction.step);
            return;
        }
        if (!inventory() || bagOnly) { move(direction.step); return; }
        if (selected > 0 && selected < GEAR_END) {
            selected = direction.gearSlot(selected, GEAR_END, gearPage() ? 4 : 2);
            if (selected == GEAR_END) {
                if (gearOnly && filteredSlot() < 0) selected = 1;
                else move(1);
            }
            return;
        }
        int slot = filteredSlot();
        int off = slot > 0 ? unequipIndex() : -1;
        if (direction == MenuDirection.LEFT) {
            selected = off >= 0 && selected == off + 1 ? off : Math.max(1, slot);
        } else if (direction == MenuDirection.RIGHT) {
            if (off >= 0 && selected == off) selected++;
        } else move(direction.step);
    }

    @Override
    public boolean keyPressed(KeyEvent e) {
        if (e.isEscape() && HeroScreen.repeatEscape()) return true;
        // Holding Enter through a server refresh must not equip, buy or consume another item.
        if (e.key() != GLFW.GLFW_KEY_UNKNOWN && (e.isSelection() || TalkKey.KEY.matches(e))) {
            if (confirmationKey == e.key()) return true;
            if (InputConstants.isKeyDown(minecraft.getWindow(), e.key())) confirmationKey = e.key();
        }
        if (editor != null) return editor.key(e);
        if (drag != null) {
            if (e.isEscape()) drag = null;
            return true;
        }
        if (e.key() == GLFW.GLFW_KEY_TAB && (bagOnly || shopList() && allowSale)) {
            int current = bagOnly ? page : menu.window().equals("shop_sell") ? 1 : 0;
            switchTab(Math.floorMod(current + (minecraft.hasShiftDown() ? -1 : 1), bagOnly ? pages.size() : 2));
            return true;
        }
        if ((e.key() == GLFW.GLFW_KEY_PAGE_UP || e.key() == GLFW.GLFW_KEY_PAGE_DOWN)
                && details.scroll(e.key() == GLFW.GLFW_KEY_PAGE_UP ? -3 : 3)) return true;
        int focus = focused();
        if (shortcuts() && focus >= 0 && Hotbar.bind(menu, focus, key -> key.matches(e))) return true;
        var direction = MenuDirection.from(e);
        if (direction != MenuDirection.NONE) {
            selected = focus;
            hover = -1;
            navigate(direction);
            return true;
        }
        if (e.isSelection() || TalkKey.KEY.matches(e)) {
            pick(focus);
            return true;
        }
        if (e.isEscape() && filteredSlot() > 0) { pick(menu.entries().size() - 1); return true; }
        if (e.isEscape() || (KEY.matches(e) && menu.window().equals("hero")) || (SKILLS.matches(e) && menu.window().equals("skills"))) { close(); return true; }
        return super.keyPressed(e);
    }

    @Override public boolean keyReleased(KeyEvent e) {
        if (e.key() == confirmationKey) confirmationKey = GLFW.GLFW_KEY_UNKNOWN;
        return super.keyReleased(e);
    }

    private void removal(int slot) {
        if (filteredSlot() != slot) {
            previewRemoval = slot;
            pick(slot);
        } else if (unequipIndex() >= 0) {
            selected = unequipIndex();
            hover = -1;
        }
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent e, boolean doubleClick) {
        e = local(e);
        if (editor != null) return editor.click(e);
        if (drag != null) {
            if (e.button() == 1) drag = null;
            return true;
        }
        int slot = shortcuts() ? Hotbar.hit(e.x(), e.y(), menuWidth(), menuHeight()) : -1;
        if (slot >= 0 && (e.button() == 0 || e.button() == 1)) {
            if (Hotbar.binding(slot) != 0) {
                if (e.button() == 1) Hotbar.send(slot, 0);
                else drag = new MenuDrag(e.x(), e.y(), -1, slot, MenuPayload.hotbar.get(slot), false);
            }
            return true;
        }
        if (e.button() != 0 && TalkKey.KEY.matchesMouse(e)) { pick(focused()); return true; }
        if (e.button() > 1) {
            if (KEY.matchesMouse(e) && menu.window().equals("hero")
                    || SKILLS.matchesMouse(e) && menu.window().equals("skills")) {
                close();
                return true;
            }
            int focus = focused();
            var button = e;
            return shortcuts() && focus >= 0 && Hotbar.bind(menu, focus, key -> key.matchesMouse(button));
        }
        if (e.button() == 1) {
            int over = rowAt(e.x(), e.y());
            if (over >= 0 && menu.window().equals("skills") && QuickSkillHud.edit(menu, over, 0)) return true;
            if (over <= TAB) return true;
            if (over <= -10) over = -over - 9;
            if (inventory() && over > 0 && over < GEAR_END) {
                removal(over);
                return true;
            }
            if (filteredSlot() > 0) pick(menu.entries().size() - 1);
            else close();
            return true;
        }
        if (e.button() != 0) return false;
        for (Row row : rows) if (row.contains(e.x(), e.y())) {
            if (row.index <= TAB) switchTab(TAB - row.index);
            else if (inventory() && row.index <= -10) removal(-row.index - 9);
            else if (quantity() && row.index < 0) adjust(switch (row.index) {
                case -2 -> -10;
                case -3 -> -1;
                case -4 -> 1;
                default -> 10;
            });
            else if ((quantity() || shopList()) && row.index == menu.entries().size() - 1) close();
            else if (quantity()) { if (!doubleClick) pick(selected); }
            else if (menu.window().equals("shop")) pick(row.index);
            else if (inventory() && row.index > 0 && row.index < GEAR_END) {
                var item = menu.entries().get(row.index);
                if (item.name().endsWith("—")) pick(row.index);
                else {
                    drag = new MenuDrag(e.x(), e.y(), row.index, -1, item, true);
                    selected = row.index;
                }
            }
            else if (shortcuts() || filteredSlot() > 0) {
                boolean activate = selected == row.index || filteredSlot() > 0 && row.index == menu.entries().size() - 1;
                drag = new MenuDrag(e.x(), e.y(), row.index, -1, menu.entries().get(row.index), activate);
                selected = row.index;
            } else if (row.index == selected) pick(selected); else selected = row.index;
            return true;
        }
        return false;
    }

    private int rowAt(double x, double y) {
        for (Row row : rows) if (row.contains(x, y)) return row.index;
        return -1;
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent e, double dx, double dy) {
        if (editor != null) return editor.move(local(e), false);
        if (drag == null || e.button() != 0) return super.mouseDragged(e, dx, dy);
        drag.move(local(e.x()), local(e.y()));
        return true;
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent e) {
        if (editor != null) return editor.move(local(e), true);
        if (drag == null || e.button() != 0) return super.mouseReleased(e);
        e = local(e);
        MenuDrag held = drag;
        drag = null;
        hover = -1;
        held.move(e.x(), e.y());
        if (held.moving() && inventory() && held.row > 0 && held.row < GEAR_END) {
            int to = rowAt(e.x(), e.y());
            if (held.row >= 5 && to >= 5 && to < GEAR_END && to != held.row) {
                selected = to;
                ClientPacketDistributor.sendToServer(new MenuPickPayload("ring" + held.row + ":" + menu.kind(), to));
            } else if (replacements != null && replacements.contains(e.x(), e.y())) removal(held.row);
            return true;
        }
        int slot = shortcuts() ? Hotbar.hit(e.x(), e.y(), menuWidth(), menuHeight()) : -1;
        boolean overList = dropArea != null && dropArea.contains(e.x(), e.y());
        var drop = held.release(rowAt(e.x(), e.y()), slot, overList, held.slot >= 0 ? Hotbar.binding(held.slot) : 0,
                equipmentTarget(held.row));
        if (drop.row() >= 0) pick(drop.row());
        else if (drop.slot() >= 0 && Hotbar.binding(drop.slot()) != drop.binding()) Hotbar.send(drop.slot(), drop.binding());
        return true;
    }

    @Override
    protected void init() {
        super.init();
        if (editor != null) editor.reset();
        drag = null;
        rows.clear();
        hover = -1;
    }

    @Override
    public boolean mouseScrolled(double x, double y, double scrollX, double scrollY) {
        if (scrollY == 0) return false;
        if (editor != null) return editor.scroll(local(x), local(y), scrollY);
        if (drag != null) return true;
        if (details.contains(local(x), local(y)) && details.scroll(scrollY < 0 ? 1 : -1)) return true;
        hover = -1;
        int over = rowAt(local(x), local(y));
        if (minecraft.hasShiftDown() && over >= 0 && menu.window().equals("skills")
                && QuickSkillHud.edit(menu, over, scrollY < 0 ? 1 : -1)) return true;
        if (tiled()) navigate(scrollY < 0 ? MenuDirection.DOWN : MenuDirection.UP);
        else move(scrollY < 0 ? 1 : -1);
        return true;
    }

    @Override
    public boolean shouldCloseOnEsc() {
        return false;
    }

    private void pick(int k) {
        if (k < 0 || !menu.entries().get(k).enabled()) return;
        if (bagOnly) selected = k;
        ClientPacketDistributor.sendToServer(new MenuPickPayload(menu.kind(), k));
    }

    private void close() {
        remember();
        ClientPacketDistributor.sendToServer(new MenuPickPayload(menu.kind(), -1));
        if (menu.window().equals("skills") && menu.footer().startsWith("↕")) {
            ClientPacketDistributor.sendToServer(new MenuPickPayload("skills", -2));
        } else if (parent != null) minecraft.setScreen(parent);
        else if (!menu.window().startsWith("shop")) onClose();
    }
}
