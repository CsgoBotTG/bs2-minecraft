package dev.bs2mc.client;

import static dev.bs2mc.client.MenuSkin.*;

import dev.bs2mc.net.HeroPayload;
import dev.bs2mc.net.HeroProfilePayload;
import dev.bs2mc.net.MenuPayload;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

/** Display only the server's comparison for the exact slot that is being replaced. */
final class MenuGear {
    private static final String[] STATS = {"HP", "MP", "ATK", "DEF", "MAT", "MDF", "AGI", "LUK"};

    private MenuGear() {}

    record Change(String stat, int from, int to) {
        int color() { return from < to ? GAIN : LOSS; }
        String delta() { return stat + (from < to ? " +" : " ") + (to - from); }
    }

    static List<Change> changes(String text) {
        int end = text.indexOf('\n');
        if (end < 0) return List.of();
        var result = new ArrayList<Change>();
        var matches = MenuDetails.CHANGE.matcher(text.substring(0, end));
        while (matches.find()) result.add(new Change(matches.group(1),
                Integer.parseInt(matches.group(2)), Integer.parseInt(matches.group(3))));
        return result;
    }

    static void status(GuiGraphicsExtractor g, Font font, int x, int y, int w, int h, MenuPayload.Entry preview) {
        var stats = HeroPayload.shown;
        var profile = HeroProfilePayload.shown;
        if (stats == null) return;
        int[] values = profile == null ? new int[]{stats.mhp(), stats.mmp(), stats.atk(), stats.def()} :
                new int[]{stats.mhp(), stats.mmp(), stats.atk(), stats.def(), profile.mat(), profile.mdf(), profile.agi(), profile.luk()};
        var changes = preview == null ? List.<Change>of() : changes(preview.about());
        int size = Math.min(68, h - 143);
        portrait(g, x + (w - size) / 2, y + 3, size);
        var level = Component.translatable("hud.bs2mc.hero_level", stats.level()).getString();
        String name = profile == null ? "" : profile.name().isBlank() ? profile.role() : profile.name();
        g.centeredText(font, fit(font, name, w - font.width(level) - 16) + "  " + level, x + w / 2, y + size + 8, GOLD);
        int start = y + size + 30;
        g.fill(x + 6, start - 7, x + w - 6, start - 6, RULE);
        int stride = (h - size - 31) / 8;
        for (int i = 0; i < values.length; i++) {
            int ty = start + stride * i;
            String value = Integer.toString(values[i]);
            int color = PAPER;
            for (Change c : changes) if (STATS[i].equals(c.stat)) {
                value = c.from + " → " + c.to;
                if (font.width(value) > w - 45) value = "→ " + c.to;
                color = c.color();
                break;
            }
            g.text(font, STATS[i], x + 7, ty, BLUE, false);
            g.text(font, value, x + w - 8 - font.width(value), ty, color, true);
        }
    }
}
