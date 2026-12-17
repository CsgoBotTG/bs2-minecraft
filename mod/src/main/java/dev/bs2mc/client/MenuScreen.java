package dev.bs2mc.client;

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
    private static final int ROW = 14, PAD = 8;
    private MenuPayload menu;
    private int selected = -1, top;
    private HeroScreen parent;
    private boolean bagOnly, gearOnly;
    private int drag = -1;
    private boolean activateOnRelease;
    private int previewRemoval = -1;
    private int previousX = -1, previousY = -1;
    private int hover = -1;
    private MenuGrid grid;
    private int firstLine;

    private void fromHero(HeroScreen home) {
        parent = home;
        if (!inventory()) return;
        gearOnly = home.section == 0;
        bagOnly = !gearOnly;
        if (bagOnly) {
            selected = -1;
            top = bagStart();
            for (int i = top; i < bagEnd(); i++) if (!menu.entries().get(i).header()) { selected = i; break; }
        }
    }

    private boolean magic() { return bagOnly && parent.section == HeroScreen.MAGIC; }

    private int bagStart() {
        if (magic()) for (int i = GEAR_END; i < menu.entries().size(); i++)
            if (menu.entries().get(i).header() && menu.entries().get(i).right().equals("magic")) return i;
        return magic() ? menu.entries().size() : GEAR_END;
    }

    private int bagEnd() {
        if (magic()) for (int i = bagStart() + 1; i < menu.entries().size(); i++)
            if (menu.entries().get(i).header()) return i;
        return menu.entries().size();
    }

    private boolean shortcuts() {
        return combatItems() || menu.window().equals("skills") || inventory() && !gearOnly && filteredSlot() < 0;
    }

    public MenuScreen(MenuPayload menu) {
        super(Component.translatable("screen.bs2mc.hero"));
        show(menu);
    }

    public MenuPayload displayed() { return menu; }

    private void show(MenuPayload m) {
        rows.clear();
        drag = -1;
        grid = null;
        hover = -1;
        int previousSlot = filteredSlot();
        this.menu = m;
        if (inventory()) {
            top = GEAR_END;
            if (filteredSlot() > 0) bagOnly = false;
            else if (parent != null && !gearOnly) bagOnly = true;
            if (bagOnly) {
                if (previousSlot > 0 || selected < bagStart() || selected >= bagEnd() || m.entries().get(selected).header()) fromHero(parent);
                return;
            }
            if (filteredSlot() > 0) {
                selected = GEAR_END;
                move(1);
                if (previewRemoval == filteredSlot() && unequipIndex() >= 0) selected = unequipIndex();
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
            } else if (mc.screen instanceof MenuScreen s && s.menu.window().equals(p.window())) s.show(p);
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

    private static final int GOLD = 0xFFD9B778, INK = 0xE413181D, PAPER = 0xFFF4E7CF, DIM = 0xFF93887F;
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

    private void frame(GuiGraphicsExtractor g, int x, int y, int w, int h) {
        g.fill(x, y, x + w, y + h, 0xDE787971);
        g.fill(x + 1, y + 1, x + w - 1, y + h - 1, INK);
        for (int l : new int[]{x, x + w - 6}) {
            g.fill(l, y, l + 6, y + 1, GOLD);
            g.fill(l, y + h - 1, l + 6, y + h, GOLD);
        }
    }

    private String fit(String text, int w) {
        if (font.width(text) <= w) return text;
        return font.plainSubstrByWidth(text, Math.max(0, w - font.width("…"))) + "…";
    }

    private int row(GuiGraphicsExtractor g, int i, int x, int y, int w, int h) {
        var e = menu.entries().get(i);
        rows.add(new Row(i, x, y, x + w, y + h));
        g.fill(x, y, x + w, y + h - 1, selected == i ? 0xFF344A59 : 0xAB212830);
        if (selected == i) g.fill(x, y, x + 2, y + h - 1, GOLD);
        return e.enabled() ? PAPER : DIM;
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

    private void equipment(GuiGraphicsExtractor g, int x, int y, int w, int h) {
        frame(g, x, y, w, h);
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
        return bagOnly || menu.window().equals("shop_buy") || menu.window().equals("shop_sell");
    }

    private MenuGrid grid() {
        if (grid == null) grid = new MenuGrid(menu.entries(), bagOnly ? bagStart() : 0,
                bagOnly ? bagEnd() : menu.entries().size());
        return grid;
    }

    private void tiles(GuiGraphicsExtractor g, int x, int y, int w, int h) {
        frame(g, x, y, w, h);
        var layout = grid();
        int count = layout.lines.size(), focus = layout.lineOf(selected);
        int cell = (w - 12) / 2, stride = 26;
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
        if (count > visible) {
            int thumb = Math.max(5, (h - 8) * visible / count);
            int pos = y + 4 + (h - 8 - thumb) * firstLine / (count - visible);
            g.fill(x + w - 4, pos, x + w - 2, pos + thumb, GOLD);
        }
    }

    private void tile(GuiGraphicsExtractor g, int index, int x, int y, int w, int h) {
        var entry = menu.entries().get(index);
        int color = row(g, index, x, y, w, h);
        int pad = icon(g, entry.icon(), x + 5, y + 3, 19);
        int room = w - pad - 10;
        g.text(font, fit(entry.name(), room), x + pad + 5, y + (entry.right().isEmpty() ? 8 : 3), color, true);
        String value = fit(entry.right(), room);
        g.text(font, value, x + w - 5 - font.width(value), y + 14, entry.enabled() ? GOLD : DIM, false);
    }

    private void list(GuiGraphicsExtractor g, int first, int end, int x, int y, int w, int h) {
        frame(g, x, y, w, h);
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
            int pad = icon(g, e.icon(), x + 8, ry + 1, ROW - 3);
            g.text(font, fit(e.name(), w - 25 - right - pad), x + 9 + pad, ry + 2, color, true);
            if (right > 0) g.text(font, e.right(), x + w - 10 - right, ry + 2, e.enabled() ? GOLD : DIM, false);
        }
        int count = end - first;
        if (count > visible) {
            int thumb = Math.max(5, (listHeight - 8) * visible / count);
            int pos = y + 4 + (listHeight - 8 - thumb) * (top - first) / (count - visible);
            g.fill(x + w - 4, pos, x + w - 2, pos + thumb, GOLD);
        }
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
        list(g, GEAR_END, end, x, y, w, h);
        if (end == GEAR_END + 1) {
            var empty = Component.translatable("screen.bs2mc.no_matching_gear");
            int ty = y + (h - 12) / 2;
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
        boolean focus = selected == index;
        rows.add(new Row(index, x, y, x + w, y + 18));
        g.fill(x, y, x + w, y + 18, focus ? GOLD : 0xFF574C46);
        g.fill(x + 1, y + 1, x + w - 1, y + 17, back ? 0xFF222A2E : 0xFF344A59);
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
        frame(g, x, y, w, h);
        int last = menu.entries().size() - 1, cx = x + w / 2, cy = y + (h - 18) / 2;
        var item = menu.entries().get(selected);
        int cell = Math.min(42, w / 8);
        String[] steps = {"−10", "−1", "+1", "+10"};
        for (int i = 0; i < 4; i++) {
            int sx = cx + (i < 2 ? i - 3 : i - 1) * cell;
            rows.add(new Row(-i - 1, sx, cy - 10, sx + cell - 1, cy + 10));
            g.fill(sx, cy - 10, sx + cell - 1, cy + 10, 0xFF242E35);
            boolean enabled = i < 2 ? selected > 0 : selected < last - 1;
            g.centeredText(font, steps[i], sx + cell / 2, cy - 4, enabled ? GOLD : DIM);
        }
        g.centeredText(font, fit(item.name(), w - 12), cx, cy - 27, PAPER);
        row(g, selected, cx - cell, cy - 10, 2 * cell - 1, 21);
        g.centeredText(font, (selected + 1) + " / " + last, cx, cy - 4, PAPER);
        g.centeredText(font, "◆  " + item.right(), cx, cy + 16, GOLD);
        row(g, last, x + 5, y + h - 19, w - 10, 15);
        g.centeredText(font, menu.entries().get(last).name(), cx, y + h - 16, GOLD);
    }

    private void details(GuiGraphicsExtractor g, int x, int y, int w, int h) {
        frame(g, x, y, w, h);
        int preview = !quantity() && hover >= 0 ? hover : selected;
        if (preview < 0) return;
        var item = menu.entries().get(preview);
        int tx = x + PAD, ty = y + 6;
        g.text(font, fit(item.name(), w - PAD * 2), tx, ty, GOLD, true);
        ty += 13;
        String body = item.about();
        // Equipment comparisons are totals after replacing the current slot, not the item's raw bonus.
        int newline = body.indexOf('\n');
        if (newline >= 0 && CHANGE.matcher(body.substring(0, newline)).find() && (inventory() || menu.window().startsWith("shop"))) {
            int at = tx;
            for (String part : body.substring(0, newline).split("  ")) {
                if (at + font.width(part) > x + w - PAD) { at = tx; ty += 10; }
                int color = 0xFFB8D5E5;
                var m = CHANGE.matcher(part);
                if (m.matches()) color = Integer.parseInt(m.group(1)) < Integer.parseInt(m.group(2)) ? 0xFF98D4A2 : 0xFFFF9284;
                g.text(font, part, at, ty, color, true);
                at += font.width(part) + 10;
            }
            ty += 12;
            body = body.substring(newline + 1);
        }
        for (var line : font.split(Component.literal(body), w - PAD * 2)) {
            if (ty + font.lineHeight > y + h - 2) break;
            g.text(font, line, tx, ty, 0xFFDBD0C2, true);
            ty += font.lineHeight + 1;
        }
    }
    private static final java.util.regex.Pattern CHANGE = java.util.regex.Pattern.compile("[A-Z]+ (-?[0-9]+) → (-?[0-9]+)");

    @Override
    void drawMenu(GuiGraphicsExtractor g, int mouseX, int mouseY, float a) {
        rows.clear();
        boolean combat = combatItems();
        int viewport = menuHeight() - (shortcuts() ? 24 : 0);
        int w = Math.min(menuWidth() - 18, combat ? Math.clamp(menuWidth() / 2 - 12, 132, 215) : 492);
        int h = Math.min(viewport - 12, combat ? 88 + Math.min(5, menu.entries().size()) * ROW : 309);
        int x = combat ? 9 : (menuWidth() - w) / 2;
        int y = (viewport - h) / 2;
        frame(g, x, y, w, 20);
        g.centeredText(font, fit(menu.title(), w - 12), x + w / 2, y + 6, GOLD);
        int footer = 0;
        if (!menu.footer().isEmpty()) {
            var lines = font.split(Component.literal(menu.footer()), w - 12);
            footer = 10 + lines.size() * 10;
            int bottom = y + h - footer + 2;
            frame(g, x, bottom, w, footer - 2);
            for (var line : lines) {
                g.text(font, line, x + 6, bottom + 5, 0xFFB8D8F0, true);
                bottom += 10;
            }
        }
        int detail = combat ? Math.min(h / 3 + 6, 48) : Math.clamp(h / 3, 60, 85);
        if (quantity()) detail = Math.min(detail, h - footer - 25 - 82); // Reserve space for cost and Back.
        if (inventory()) detail = Math.clamp(h - footer - 137, 54, detail);
        int body = h - footer - detail - 25;
        if (tiled()) {
            tiles(g, x, y + 22, w, body);
            if (selected < 0) g.centeredText(font, Component.translatable("screen.bs2mc.empty"), x + w / 2, y + 22 + body / 2, DIM);
        } else if (gearOnly && filteredSlot() < 0) equipment(g, x, y + 22, w, body);
        else if (quantity()) quantity(g, x, y + 22, w, body);
        else if (inventory() && (gearOnly || body >= 108)) {
            int gear = w / 2;
            equipment(g, x, y + 22, gear, body);
            if (filteredSlot() > 0) choices(g, x + gear + 3, y + 22, w - gear - 3, body);
            else list(g, GEAR_END, menu.entries().size(), x + gear + 3, y + 22, w - gear - 3, body);
        } else list(g, 0, menu.entries().size(), x, y + 22, w, body);
        if (mouseX != previousX || mouseY != previousY) {
            previousX = mouseX;
            previousY = mouseY;
            hover = rowAt(mouseX, mouseY);
            if (hover <= -10 && -hover - 9 == filteredSlot()) hover = unequipIndex();
        }
        details(g, x, y + 25 + body, w, detail);
        if (shortcuts()) Hotbar.render(g, menu, selected, menuWidth(), menuHeight());
        if (drag >= 0 && hover != drag) icon(g, menu.entries().get(drag).icon(), mouseX - 7, mouseY - 7, 15);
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
            selected = grid().vertical(selected, direction.step);
            return;
        }
        if (!inventory() || bagOnly) { move(direction.step); return; }
        if (selected > 0 && selected < GEAR_END) {
            selected = direction.gearSlot(selected, GEAR_END);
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
        if (shortcuts() && selected >= 0 && Hotbar.key(menu, selected, e)) return true;
        hover = -1;
        var direction = MenuDirection.from(e);
        if (direction != MenuDirection.NONE) { navigate(direction); return true; }
        if (e.isSelection() || TalkKey.KEY.matches(e)) { pick(selected); return true; }
        if (e.isEscape() && filteredSlot() > 0) { pick(menu.entries().size() - 1); return true; }
        if (e.isEscape() || (KEY.matches(e) && menu.window().equals("hero")) || (SKILLS.matches(e) && menu.window().equals("skills"))) { close(); return true; }
        return super.keyPressed(e);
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
        if (shortcuts() && Hotbar.click(e, menuWidth(), menuHeight())) return true;
        // A bound side button activates the highlighted row, wherever the pointer last rested.
        if (e.button() != 0 && TalkKey.KEY.matchesMouse(e)) { pick(selected); return true; }
        if (e.button() == 1) {
            int over = rowAt(e.x(), e.y());
            if (over >= 0 && menu.window().equals("skills") && QuickSkillHud.edit(menu, over, 0)) return true;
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
            if (inventory() && row.index <= -10) removal(-row.index - 9);
            else if (quantity() && row.index < 0) adjust(switch (row.index) {
                case -1 -> -10;
                case -2 -> -1;
                case -3 -> 1;
                default -> 10;
            });
            else if (quantity() && row.index == menu.entries().size() - 1) close();
            else if (inventory() && row.index > 0 && row.index < GEAR_END) pick(row.index);
            else if (shortcuts() || filteredSlot() > 0) {
                drag = row.index;
                activateOnRelease = selected == drag || doubleClick || filteredSlot() > 0 && drag == menu.entries().size() - 1;
                selected = drag;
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
    public boolean mouseReleased(MouseButtonEvent e) {
        e = local(e);
        if (shortcuts() && drag < 0 && Hotbar.drop(menu, -1, e, menuWidth(), menuHeight())) return true;
        if (e.button() != 0 || drag < 0) return super.mouseReleased(e);
        int start = drag, end = rowAt(e.x(), e.y());
        drag = -1;
        if (shortcuts() && Hotbar.drop(menu, start, e, menuWidth(), menuHeight())) return true;
        if (start == end && activateOnRelease) pick(start);
        else if (start > GEAR_END && start < menu.entries().size() - 1 && end > 0 && end == filteredSlot()) pick(start);
        return true;
    }

    @Override
    public boolean mouseScrolled(double x, double y, double scrollX, double scrollY) {
        if (scrollY == 0) return false;
        hover = -1;
        int over = rowAt(local(x), local(y));
        if (minecraft.hasShiftDown() && over >= 0 && menu.window().equals("skills")
                && QuickSkillHud.edit(menu, over, scrollY < 0 ? 1 : -1)) return true;
        move(scrollY < 0 ? 1 : -1);
        return true;
    }

    @Override
    public boolean shouldCloseOnEsc() {
        return false;
    }

    private void pick(int k) {
        if (k < 0 || !menu.entries().get(k).enabled()) return;
        ClientPacketDistributor.sendToServer(new MenuPickPayload(menu.kind(), k));
    }

    private void close() {
        ClientPacketDistributor.sendToServer(new MenuPickPayload(menu.kind(), -1));
        if (menu.window().equals("skills") && menu.footer().startsWith("↕")) {
            ClientPacketDistributor.sendToServer(new MenuPickPayload("skills", -2));
        } else if (parent != null) minecraft.setScreen(parent);
        else if (!menu.window().startsWith("shop")) onClose();
    }
}
