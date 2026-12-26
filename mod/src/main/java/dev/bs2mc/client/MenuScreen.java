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
    private int previewRemoval = -1, ringDestination = -1;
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
        int movedTo = ringDestination;
        ringDestination = -1;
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
                else selected = MenuEquipmentLayout.initialChoice(m.entries(), GEAR_END + 1);
                previewRemoval = -1;
                return;
            }
            // Do not leave focus on a consumable after changing equipment.
            if (movedTo > 0) selected = movedTo;
            else if (previousSlot > 0) selected = previousSlot;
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
        int slot = filteredSlot();
        var layout = MenuEquipmentLayout.fit(w, h, slot > 0);
        boolean stats = layout.stats() > 0;
        if (stats) {
            MenuGear.status(g, font, x, y, layout.stats(), h, focused() > GEAR_END ? highlighted() : null);
            int rule = x + layout.stats() + 1;
            g.fill(rule, y + 3, rule + 1, y + h - 4, RULE);
        }
        int left = x + (stats ? layout.stats() + 6 : 0);
        int width = layout.gridWidth();
        details.gear(g, font, highlighted(), slot > 0 ? menu.entries().get(slot) : null,
                left, y, width, layout.description(), stats);
        int line = y + layout.description();
        g.fill(left + 4, line, left + width - 4, line + 1, RULE);
        int step = (width - 6) / MenuEquipmentLayout.COLUMNS;
        int cell = layout.cellHeight();
        for (int k = 0; k < GEAR_END - 1; k++) {
            int sx = left + 3 + k % MenuEquipmentLayout.COLUMNS * step;
            int sy = line + 4 + k / MenuEquipmentLayout.COLUMNS * cell;
            var entry = menu.entries().get(k + 1);
            int color = row(g, k + 1, sx, sy, step - 1, cell);
            if (!MenuGear.Slot.parse(entry.name()).empty())
                rows.addFirst(new Row(-10 - k, sx + step - 14, sy, sx + step - 1, sy + 13));
            MenuGear.cell(g, font, entry, k, sx, sy, step - 1, cell, color, hover == -10 - k);
        }
        if (slot < 0) return;
        int lx = x + layout.listX(), ly = y + layout.listY();
        if (layout.beside()) g.fill(lx - 3, y + 3, lx - 2, y + h - 4, RULE);
        replacements = new Row(-1, lx, ly, lx + layout.listWidth(), y + h - 22);
        choices(g, lx, ly, layout.listWidth(), layout.listHeight(), layout.beside());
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

    private int visibleStart(int first, int end, int visible) {
        int start = Math.clamp(top, first, Math.max(first, end - visible));
        if (selected < first || selected >= end) return start;
        return Math.clamp(start, selected - visible + 1, selected);
    }

    private void list(GuiGraphicsExtractor g, int first, int end, int x, int y, int w, int h) {
        int listHeight = filteredSlot() > 0 ? h - 21 : h;
        int visible = Math.max(1, (listHeight - 8) / ROW);
        var entries = menu.entries();
        top = visibleStart(first, end, visible);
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
            g.text(font, MenuGear.fitName(font, e.name(), w - 25 - right - pad), x + 9 + pad, ry + 3, color, true);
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

    private void choices(GuiGraphicsExtractor g, int x, int y, int w, int h, boolean beside) {
        int back = menu.entries().size() - 1, off = unequipIndex();
        int end = off < 0 ? back : off;
        if (beside) {
            String title = menu.entries().get(GEAR_END).name();
            g.text(font, fit(title, w - 45), x + 7, y + 5, GOLD, true);
            String count = Integer.toString(end - GEAR_END - 1);
            g.text(font, count, x + w - font.width(count) - 8, y + 5, BLUE, false);
            g.fill(x + 5, y + 17, x + w - 6, y + 18, RULE);
            y += 18;
            h -= 18;
            offers(g, GEAR_END + 1, end, x, y, w, h - 22);
        } else list(g, gearPage() ? GEAR_END + 1 : GEAR_END, end, x, y, w, h);
        if (end == GEAR_END + 1) {
            var empty = Component.translatable("screen.bs2mc.no_matching_gear");
            var lines = font.split(empty, w - 16);
            int ty = y + (h - 22 - lines.size() * (font.lineHeight + 1)) / 2;
            for (var line : lines) {
                g.text(font, line, x + (w - font.width(line)) / 2, ty, DIM, false);
                ty += font.lineHeight + 1;
            }
        }
        int half = (w - 12) / 2;
        if (off >= 0) actionButton(g, off, x + 4, y + h - 22, half, false);
        actionButton(g, back, x + w - half - 4, y + h - 22, half, true);
    }

    /** Two lines leave the item name free of both the count and the stat summary. */
    private void offers(GuiGraphicsExtractor g, int first, int end, int x, int y, int w, int h) {
        // Use the spare height in short lists to wrap long names without shrinking the icons.
        int stride = (end - first) * 40 <= h - 6 ? 40 : h >= 154 ? 32 : 28;
        int visible = Math.max(1, (h - 6) / stride);
        top = visibleStart(first, end, visible);
        for (int k = top; k < Math.min(end, top + visible); k++) {
            var entry = menu.entries().get(k);
            int sy = y + 3 + (k - top) * stride;
            int color = row(g, k, x + 4, sy, w - 10, stride);
            int size = Math.min(24, stride - 7);
            int left = x + 10 + icon(g, entry, x + 8, sy + (stride - size) / 2, size);
            int room = x + w - 10 - left;
            int ty = sy + (stride - 22) / 2;
            if (stride == 40 && font.width(entry.name()) > room) {
                var lines = font.split(Component.literal(entry.name()), room);
                if (lines.size() == 2) {
                    ty += 5;
                    g.text(font, lines.getFirst(), left, ty - 11, color, true);
                    g.text(font, lines.getLast(), left, ty, color, true);
                } else g.text(font, MenuGear.fitName(font, entry.name(), room), left, ty, color, true);
            } else g.text(font, MenuGear.fitName(font, entry.name(), room), left, ty, color, true);
            int right = x + w - 10 - font.width(entry.right());
            g.text(font, entry.right(), right, ty + 12, entry.enabled() ? GOLD : DIM, false);
            var changes = MenuGear.changes(entry.about());
            for (int n = 0; n < changes.size(); n++) {
                var change = changes.get(n);
                int length = font.width(change.delta());
                if (left + length + (n + 1 < changes.size() ? 18 : 4) > right) {
                    g.text(font, "…", left, ty + 12, DIM, false);
                    break;
                }
                g.text(font, change.delta(), left, ty + 12, change.color(), false);
                left += length + 7;
            }
        }
        scrollbar(g, x + w - 4, y + 3, h - 6, top - first, visible, end - first);
    }

    private void actionButton(GuiGraphicsExtractor g, int index, int x, int y, int w, boolean back) {
        boolean focus = focused() == index;
        rows.add(new Row(index, x, y, x + w, y + 18));
        if (focus || !back) MenuSkin.row(g, x, y, w, 18, focus);
        String label = label(back ? "bag" : "unequip");
        if (back && font.width(label + "  Esc") <= w - 8) label += "  Esc";
        boolean enabled = menu.entries().get(index).enabled();
        if (!back && font.width("×  " + label) <= w - 8) label = "×  " + label;
        int color = !enabled ? DIM : focus ? GOLD : back ? BLUE : LOSS;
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
            if (gearPage() && filteredSlot() > 0) {
                String slot = menu.entries().get(GEAR_END).name();
                String full = title + "  ·  " + slot;
                title = !info.isEmpty() && font.width(full) + font.width(info) > w - 30 ? slot : full;
            }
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
        int w = Math.min(menuWidth() - 18, combat ? Math.clamp(menuWidth() / 2 - 12, 144, 215) : gearPage() ? 634 : 516);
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
        if (gearPage()) {
            boolean ring = drag != null && drag.moving() && drag.row >= 5 && drag.row < GEAR_END;
            if (ring) info = label("gear_switch");
            else if (filteredSlot() < 0) info = label("gear_choose");
            else info = menu.entries().get(GEAR_END + 1).right().isEmpty() ? "" : label("gear_compare");
        }
        if (bagOnly && page >= 2) {
            info = selected >= bagStart() && selected < bagEnd()
                    ? (selected - bagStart() + 1) + " / " + (bagEnd() - bagStart()) : "";
        } else if (bagOnly && dev.bs2mc.net.HeroPayload.shown != null) {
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
            if (filteredSlot() > 0) choices(g, x + gear + 3, y, w - gear - 3, bodyH, false);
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
        int destination = equipmentTarget(drag.row);
        if (equipped && drag.row >= 5 || destination > 0) {
            int target = drag.target(rowAt(mouseX, mouseY));
            for (Row row : rows) {
                if (equipped ? !drag.canSwap(row.index) : row.index != destination) continue;
                boolean over = row.index == target;
                if (over) g.fill(row.left, row.top, row.right, row.bottom, 0x5084C9D8);
                g.fill(row.left, row.bottom - 2, row.right, row.bottom - 1, over ? GOLD : BLUE);
            }
        }
        if (drag.item.binding() == 0 && !equipped && destination < 0) return;
        g.fill(mouseX - 10, mouseY - 10, mouseX + 10, mouseY + 10, 0xE4141A20);
        if (icon(g, drag.item.icon(), mouseX - 9, mouseY - 9, 18) == 0)
            g.centeredText(font, fit(drag.item.name(), 18), mouseX, mouseY - 4, GOLD);
    }

    private int equipmentTarget(int row) {
        if (filteredSlot() < 0 || row <= GEAR_END || row >= menu.entries().size() - 1
                || !menu.entries().get(row).enabled() || menu.entries().get(row).right().isEmpty()) return -1;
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
                if (MenuGear.Slot.parse(item.name()).empty()) pick(row.index);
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
        int target = held.target(rowAt(e.x(), e.y()));
        if (held.moving() && inventory() && held.row > 0 && held.row < GEAR_END) {
            if (held.canSwap(target)) {
                ringDestination = target;
                ClientPacketDistributor.sendToServer(new MenuPickPayload("ring" + held.row + ":" + menu.kind(), target));
            } else if (replacements != null && replacements.contains(e.x(), e.y())) removal(held.row);
            return true;
        }
        int slot = shortcuts() ? Hotbar.hit(e.x(), e.y(), menuWidth(), menuHeight()) : -1;
        boolean overList = dropArea != null && dropArea.contains(e.x(), e.y());
        var drop = held.release(target, slot, overList, held.slot >= 0 ? Hotbar.binding(held.slot) : 0,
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
