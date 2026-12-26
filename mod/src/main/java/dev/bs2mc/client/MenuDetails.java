package dev.bs2mc.client;

import static dev.bs2mc.client.MenuSkin.*;

import dev.bs2mc.net.HeroPayload;
import dev.bs2mc.net.HeroProfilePayload;
import dev.bs2mc.net.MenuPayload;
import java.util.function.ToIntFunction;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

/** Details follow a single highlighted row. Long descriptions can scroll independently of the list. */
final class MenuDetails {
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

    // Keep a stat and its two numbers together. The server may prefix the summary with a finger name.
    static Component comparison(String about, boolean deltas, int width, ToIntFunction<String> measure) {
        int newline = about.indexOf('\n');
        if (newline < 0) return Component.literal(about);
        var changes = MenuGear.changes(about);
        if (changes.isEmpty()) return Component.literal(about);
        var text = Component.empty();
        int first = about.indexOf(changes.getFirst().stat() + " ");
        String prefix = about.substring(0, first).stripTrailing();
        text.append(prefix);
        int used = measure.applyAsInt(prefix), gap = measure.applyAsInt("  ");
        for (var change : changes) {
            String value = deltas ? change.delta() : change.totals();
            int space = measure.applyAsInt(value);
            if (used > 0) {
                if (used + gap + space > width) {
                    text.append("\n");
                    used = 0;
                } else {
                    text.append("  ");
                    used += gap;
                }
            }
            text.append(Component.literal(value).withColor(change.color() & 0xFFFFFF));
            used += space;
        }
        return text.append(about.substring(newline));
    }

    private void area(MenuPayload.Entry item, int x, int y, int w, int h) {
        if (item != current) reset();
        current = item;
        this.x = x;
        this.y = y;
        this.w = w;
        this.h = h;
    }

    /** A filtered gear page already identifies its finger. Bag and shop previews still need it. */
    static String gearAbout(MenuPayload.Entry item, MenuPayload.Entry worn) {
        if (worn == null || !item.about().contains("\n")) return item.about();
        String prefix = MenuGear.Slot.parse(worn.name()).label() + "  ";
        return item.about().startsWith(prefix) ? item.about().substring(prefix.length()) : item.about();
    }

    void gear(GuiGraphicsExtractor g, Font font, MenuPayload.Entry item, MenuPayload.Entry worn,
              int x, int y, int w, int h, boolean statsVisible) {
        area(item, x, y, w, h);
        if (item == null) return;
        // Only a replacement or Unequip has the server preview line. Back has no item of its own.
        boolean preview = worn != null && item.about().contains("\n");
        boolean remove = preview && item.right().isEmpty();
        if (worn != null && item.about().isEmpty() && !item.name().contains(": ")) item = worn;
        int width = w - 14, size = h >= 70 ? 24 : h >= 60 ? 20 : 13;
        int pad = MenuScreen.icon(g, remove ? worn : item, x + 7, y + 3, size);
        var title = Component.empty().withColor((item.enabled() ? GOLD : DIM) & 0xFFFFFF);
        if (preview) {
            var old = MenuGear.Slot.parse(worn.name());
            if (remove) {
                title.append(Component.literal(item.name() + "  ").withColor(LOSS & 0xFFFFFF));
                title.append(old.name());
            } else {
                int room = width - pad - font.width(item.name() + " → ");
                // Two lines still leave two rows of totals in a 49-pixel preview.
                boolean stacked = h >= 49 && font.width(old.name()) > room;
                if (stacked) room = width - pad - font.width(" →");
                if (room >= font.width("…") && !old.empty() && !old.name().equals(item.name())) {
                    String previous = MenuGear.fitName(font, old.name(), room) + (stacked ? " →\n" : " → ");
                    title.append(Component.literal(previous).withColor(BLUE & 0xFFFFFF));
                }
                title.append(item.name());
            }
        } else title.append(item.name());
        boolean deltas = statsVisible && HeroPayload.shown != null && HeroProfilePayload.shown != null;
        var text = Component.empty();
        if (!preview && MenuGear.Slot.parse(item.name()).empty())
            text.append(Component.translatable("screen.bs2mc.empty").withColor(DIM & 0xFFFFFF));
        else if (!item.enabled())
            text.append(Component.translatable("message.bs2mc.unavailable").withColor(LOSS & 0xFFFFFF)).append("\n");
        text.append(comparison(gearAbout(item, worn), deltas, width, font::width));
        card(g, font, title, text, pad, size, false);
    }

    void draw(GuiGraphicsExtractor g, Font font, MenuPayload.Entry item, int x, int y, int w, int h,
              boolean side, boolean compare, boolean showValue) {
        area(item, x, y, w, h);
        if (item == null) return;
        int width = w - 14;
        int size = h >= 110 ? 29 : h >= 60 ? 21 : 0;
        int pad = size > 0 ? MenuScreen.icon(g, item, x + 7, y + 4, size) : 0;
        String secondary = showValue ? subtitle(item) : "";
        var title = Component.literal(item.name()).withColor(GOLD & 0xFFFFFF);
        if (!secondary.isEmpty())
            title.append("\n").append(Component.literal(secondary).withColor((ready(item) ? BLUE : LOSS) & 0xFFFFFF));
        var text = Component.empty();
        if (magic(item) && !ready(item)) text.append(Component.translatable(lacksMp(item)
                ? "message.bs2mc.skill_no_mp" : "message.bs2mc.unavailable").withColor(LOSS & 0xFFFFFF)).append("\n");
        text.append(compare ? comparison(item.about(), false, width, font::width) : Component.literal(item.about()));
        card(g, font, title, text, pad, size, side);
    }

    private void card(GuiGraphicsExtractor g, Font font, Component title, Component text, int pad, int size, boolean side) {
        int left = x + 7, width = w - 14, top = y + 4, stride = side ? 12 : 10;
        var header = font.split(title, width - pad);
        int start = top + Math.max(header.size() * 11, pad > 0 ? size : 0) + (side ? 9 : 2);
        if (start + stride <= y + h) {
            for (var line : header) {
                g.text(font, line, left + pad, top, GOLD, true);
                top += 11;
            }
            top = start;
            if (side) g.fill(left, top - 5, left + width, top - 4, RULE);
        } else {
            // A wrapped title must not take away the last scrollable line.
            left += pad;
            width -= pad;
            text = Component.empty().append(title).append("\n").append(text);
            stride = 10;
        }
        var lines = font.split(text, width);
        int visible = Math.max(0, (y + h - top) / stride);
        limit = Math.max(0, lines.size() - visible);
        offset = Math.min(offset, limit);
        for (int i = offset; i < Math.min(offset + visible, lines.size()); i++)
            g.text(font, lines.get(i), left, top + (i - offset) * stride, PAPER, true);
        if (limit > 0 && visible > 0) scrollbar(g, x + w - 4, top, visible * stride, offset, visible, lines.size());
    }
}
