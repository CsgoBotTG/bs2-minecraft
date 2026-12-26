package dev.bs2mc.client;

import static dev.bs2mc.client.MenuSkin.*;

import dev.bs2mc.net.HeroPayload;
import dev.bs2mc.net.HeroProfilePayload;
import dev.bs2mc.net.MenuPayload;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

/** Display only the server's comparison for the exact slot that is being replaced. */
final class MenuGear {
    private static final String[] STATS = {"HP", "MP", "ATK", "DEF", "MAT", "MDF", "AGI", "LUK"};
    private static final Pattern CHANGE = Pattern.compile("(?<![A-Z])(" + String.join("|", STATS) + ") (-?[0-9]+) → (-?[0-9]+)");
    private static final Pattern UPGRADE = Pattern.compile(" \\+[0-9]+$");

    private MenuGear() {}

    record Change(String stat, int from, int to) {
        int color() { return from < to ? GAIN : LOSS; }
        String delta() { return stat + (from < to ? " +" : " ") + ((long) to - from); }
        String totals() { return stat + " " + from + "→" + to; }
    }

    static List<Change> changes(String text) {
        int end = text.indexOf('\n');
        if (end < 0) return List.of();
        var result = new ArrayList<Change>();
        var matches = CHANGE.matcher(text).region(0, end);
        int at = -1;
        while (matches.find()) {
            if (at >= 0 && !text.substring(at, matches.start()).isBlank()) return List.of();
            at = matches.end();
            try {
                result.add(new Change(matches.group(1),
                        Integer.parseInt(matches.group(2)), Integer.parseInt(matches.group(3))));
            } catch (NumberFormatException ignored) {
                return List.of(); // Leave an unrecognised server summary as plain text.
            }
        }
        return at == end ? result : List.of();
    }

    record Slot(String label, String name) {
        static Slot parse(String text) {
            int split = text.indexOf(": ");
            return split < 0 ? new Slot("", text) : new Slot(text.substring(0, split), text.substring(split + 2));
        }

        boolean empty() { return name.equals("—"); }

        // The finger number belongs to the slot, never to the ring being moved.
        String caption(int k) {
            if (k < 4 || !label.endsWith(" " + (k - 3))) return name;
            String prefix = label.substring(0, label.length() - 1);
            return name.startsWith(prefix) && name.length() > prefix.length() ? name.substring(prefix.length()) : name;
        }
    }

    static void cell(GuiGraphicsExtractor g, Font font, MenuPayload.Entry entry, int k,
                     int x, int y, int w, int h, int color, boolean hoverRemove) {
        Slot slot = Slot.parse(entry.name());
        boolean chosen = !entry.right().isEmpty();
        int room = w - (slot.empty() ? 9 : 19);
        String label = slot.label();
        if (k >= 4 && font.width(label) > room) {
            String number = " " + (k - 3);
            label = fit(font, label, room - font.width(number)) + number;
        }
        if (chosen) g.fill(x, y + h - 2, x + w, y + h - 1, GOLD);
        g.text(font, fit(font, label, room), x + 5, y + 3, chosen ? GOLD : BLUE, false);
        if (!slot.empty())
            g.text(font, "×", x + w - 10, y + 3, hoverRemove ? LOSS : DIM, false);

        String name = slot.caption(k);
        if (slot.empty()) {
            emptySlot(g, k, x + w / 2, y + 12 + (h - 14) / 2, h - 15);
        } else if (h >= 46) {
            int lines = Math.clamp((h - 38) / 10, 1, 3);
            int size = Math.min(32, h - 18 - lines * 10);
            int iconY = y + 13 + (h - 16 - lines * 10 - size) / 2;
            MenuScreen.icon(g, entry.icon(), x + (w - size) / 2, iconY, size);
            int textY = y + h - lines * 10 - 2;
            while (lines-- > 1 && font.width(name) > w - 8) {
                int split = captionBreak(name, font.plainSubstrByWidth(name, w - 8).length());
                if (split == name.length()) break;
                g.centeredText(font, fit(font, name.substring(0, split), w - 8), x + w / 2, textY, color);
                name = name.substring(split).stripLeading();
                textY += 10;
            }
            g.centeredText(font, fitName(font, name, w - 8), x + w / 2, textY, color);
        } else {
            int size = Math.min(18, h - 15);
            int mid = y + 12 + (h - 14) / 2;
            int pad = MenuScreen.icon(g, entry.icon(), x + 4, mid - size / 2, size);
            g.text(font, fitName(font, name, w - 8 - pad), x + 4 + pad, mid - 4, color, true);
        }
    }

    // Keep a short preposition with the next word. Elide an oversized word once, not across rows.
    static int captionBreak(String name, int fits) {
        if (fits >= name.length()) return name.length();
        int split = name.lastIndexOf(' ', fits);
        if (split <= 2) split = name.indexOf(' ', fits + 1);
        if (split < 0 || name.startsWith(" +", split)) return name.length();
        return split;
    }

    static String fitName(Font font, String name, int w) {
        if (font.width(name) <= w) return name;
        var upgrade = UPGRADE.matcher(name);
        if (!upgrade.find()) return fit(font, name, w);
        String suffix = upgrade.group();
        int room = w - font.width(suffix);
        if (room < font.width("…")) return fit(font, name, w);
        return fit(font, name.substring(0, upgrade.start()), room) + suffix;
    }

    // Low-contrast outlines distinguish a vacant slot from an occupied one missing its IconSet sprite.
    private static final int[][] OUTLINES = {
            {0x003, 0x005, 0x009, 0x012, 0x024, 0x148, 0x090, 0x060, 0x0B0, 0x108},
            {0x030, 0x0CC, 0x303, 0x201, 0x201, 0x102, 0x102, 0x084, 0x048, 0x030},
            {0x078, 0x084, 0x102, 0x102, 0x1FE, 0x132, 0x132, 0x102, 0x18C, 0x0C8},
            {0x0CC, 0x132, 0x201, 0x201, 0x387, 0x084, 0x084, 0x084, 0x084, 0x0FC},
            {0x030, 0x048, 0x030, 0x0CC, 0x102, 0x102, 0x102, 0x102, 0x084, 0x078}
    };

    private static void emptySlot(GuiGraphicsExtractor g, int k, int cx, int cy, int room) {
        int scale = Math.clamp(room / 10, 1, 2);
        int[] shape = OUTLINES[Math.min(k, 4)];
        for (int i = 0; i < shape.length; i++) {
            int y = cy + (i - 5) * scale;
            for (int j = 0; j < 10; j++) if ((shape[i] & (0x200 >> j)) != 0) {
                int x = cx + (j - 5) * scale;
                g.fill(x, y, x + scale, y + scale, 0x7087A7B8);
            }
        }
    }

    static void status(GuiGraphicsExtractor g, Font font, int x, int y, int w, int h, MenuPayload.Entry preview) {
        var stats = HeroPayload.shown;
        var profile = HeroProfilePayload.shown;
        if (stats == null) return;
        int[] values = profile == null ? new int[]{stats.mhp(), stats.mmp(), stats.atk(), stats.def()} :
                new int[]{stats.mhp(), stats.mmp(), stats.atk(), stats.def(), profile.mat(), profile.mdf(), profile.agi(), profile.luk()};
        var changes = preview == null ? List.<Change>of() : changes(preview.about());
        int size = Math.clamp(h - 143, 0, 68);
        portrait(g, x + (w - size) / 2, y + 3, size);
        var level = Component.translatable("hud.bs2mc.hero_level", stats.level()).getString();
        String name = profile == null ? "" : profile.name().isBlank() ? profile.role() : profile.name();
        g.centeredText(font, fit(font, name, w - font.width(level) - 16) + "  " + level, x + w / 2, y + size + 8, GOLD);
        int start = y + size + 30;
        g.fill(x + 6, start - 7, x + w - 6, start - 6, RULE);
        int stride = (h - size - 31) / 8, right = x + w - 8;
        int after = 0;
        for (Change c : changes) after = Math.max(after, font.width(Integer.toString(c.to)));
        int arrow = right - after - font.width(" → ");
        for (int i = 0; i < STATS.length; i++) {
            int ty = start + stride * i;
            Change change = null;
            for (Change c : changes) if (STATS[i].equals(c.stat)) change = c;
            if (change == null) {
                if (i >= values.length) continue;
                String value = Integer.toString(values[i]);
                g.text(font, value, right - font.width(value), ty, PAPER, true);
            } else {
                int tint = change.color() & 0xFFFFFF;
                g.fill(x + 4, ty - 2, right + 4, ty + 10, 0x18000000 | tint);
                String from = Integer.toString(change.from), to = Integer.toString(change.to);
                if (arrow - font.width(from) >= x + 10 + font.width(STATS[i]))
                    g.text(font, from, arrow - font.width(from), ty, PAPER, true);
                g.text(font, " → ", arrow, ty, change.color(), false);
                g.text(font, to, right - font.width(to), ty, change.color(), true);
            }
            g.text(font, STATS[i], x + 7, ty, BLUE, false);
        }
    }
}
