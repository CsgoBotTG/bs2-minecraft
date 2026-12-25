package dev.bs2mc.client;

import static dev.bs2mc.client.MenuSkin.*;

import dev.bs2mc.net.HeroPayload;
import dev.bs2mc.net.MenuPayload;
import java.util.regex.Pattern;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

/** Details follow a single highlighted row. Long descriptions can scroll independently of the list. */
final class MenuDetails {
    static final Pattern CHANGE = Pattern.compile("([A-Z]+) (-?[0-9]+) → (-?[0-9]+)");
    private int x, y, w, h, offset, limit;
    private MenuPayload.Entry current;

    boolean contains(double mx, double my) {
        return current != null && mx >= x && mx < x + w && my >= y && my < y + h;
    }

    boolean scroll(int amount) {
        if (limit == 0) return false;
        offset = Math.clamp(offset + amount, 0, limit);
        return true;
    }

    void reset() {
        current = null;
        offset = limit = 0;
    }

    static boolean magic(MenuPayload.Entry item) { return item.binding() % 4 == 3; }

    private static boolean lacksMp(MenuPayload.Entry item) {
        if (!magic(item) || HeroPayload.shown == null || !item.right().endsWith(" MP")) return false;
        try {
            return Integer.parseInt(item.right(), 0, item.right().length() - 3, 10) > HeroPayload.shown.mp();
        } catch (NumberFormatException ignored) {
            return false; // Other views also use the right column for cooldown text.
        }
    }

    static boolean ready(MenuPayload.Entry item) {
        if (!item.enabled() || lacksMp(item)) return false;
        int slot = Hotbar.assigned(item.binding());
        return slot < 0 || MenuPayload.hotbar.get(slot).enabled();
    }

    private static String subtitle(MenuPayload.Entry item) {
        var line = new java.util.StringJoiner("  ·  ");
        if (!item.right().isBlank()) line.add(item.right());
        int slot = Hotbar.assigned(item.binding());
        if (magic(item) && slot < 0) line.add(Component.translatable("screen.bs2mc.learned").getString());
        if (slot >= 0) line.add(Component.translatable("screen.bs2mc.assigned", Hotbar.keyLabel(slot)).getString());
        return line.toString();
    }

    static Component body(String about, boolean compare) {
        int newline = about.indexOf('\n');
        if (newline < 0 || !compare) return Component.literal(about);
        var changes = CHANGE.matcher(about.substring(0, newline));
        var text = Component.empty();
        int at = 0;
        while (changes.find()) {
            int color = Integer.parseInt(changes.group(2)) < Integer.parseInt(changes.group(3)) ? GAIN : LOSS;
            text.append(about.substring(at, changes.start()))
                    .append(Component.literal(changes.group()).withColor(color & 0xFFFFFF));
            at = changes.end();
        }
        return text.append(about.substring(at));
    }

    void draw(GuiGraphicsExtractor g, Font font, MenuPayload.Entry item, int x, int y, int w, int h,
              boolean side, boolean compare, boolean showValue) {
        if (item != current) reset();
        current = item;
        this.x = x;
        this.y = y;
        this.w = w;
        this.h = h;
        if (item == null) return;
        int left = x + 7, width = w - 14, top = y + 5;
        int size = h >= 110 ? 29 : h >= 60 ? 21 : 0;
        int pad = size > 0 ? MenuScreen.icon(g, item, left, top, size) : 0;
        int tx = left + pad;
        String secondary = showValue ? subtitle(item) : "";
        var title = font.split(Component.literal(item.name()), width - pad);
        if (side && title.size() > 1) {
            for (var line : title) {
                g.text(font, line, tx, top, GOLD, true);
                top += 11;
            }
        } else {
            g.text(font, fit(font, item.name(), width - pad), tx, top, GOLD, true);
            top += 12;
        }
        if (!secondary.isEmpty()) {
            for (var line : font.split(Component.literal(secondary), width - pad)) {
                g.text(font, line, tx, top, ready(item) ? BLUE : LOSS, false);
                top += 11;
            }
        }
        top = Math.max(top, y + 5 + (pad > 0 ? size : 0)) + (side ? 9 : 2);
        if (side) g.fill(left, top - 5, left + width, top - 4, RULE);
        var text = Component.empty();
        if (magic(item) && !ready(item)) text.append(Component.translatable(lacksMp(item)
                ? "message.bs2mc.skill_no_mp" : "message.bs2mc.unavailable").withColor(LOSS & 0xFFFFFF)).append("\n");
        text.append(body(item.about(), compare));
        var lines = font.split(text, width);
        int stride = side ? 12 : 10;
        int visible = Math.max(0, (y + h - top) / stride);
        limit = Math.max(0, lines.size() - visible);
        offset = Math.min(offset, limit);
        for (int i = offset; i < Math.min(offset + visible, lines.size()); i++)
            g.text(font, lines.get(i), left, top + (i - offset) * stride, PAPER, true);
        if (limit > 0 && visible > 0) scrollbar(g, x + w - 4, top, visible * stride, offset, visible, lines.size());
    }
}
