package dev.bs2mc.client;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;

import dev.bs2mc.net.HeroProfilePayload;

/** Shared menu surfaces. Only the outside edge carries ornament. */
final class MenuSkin {
    static final int PAPER = 0xFFF0E8D9, BLUE = 0xFFA8C9DC, GOLD = 0xFFEAC890;
    static final int DIM = 0xFFABA7A1, RULE = 0x605F8295, BRASS = 0xFFAE9062;
    static final int GAIN = 0xFF99DAA4, LOSS = 0xFFFF998C;

    private MenuSkin() {}

    static void panel(GuiGraphicsExtractor g, int x, int y, int w, int h) {
        g.fill(x - 2, y + 2, x + w + 2, y + h + 3, 0x38000000);
        g.fillGradient(x, y, x + w, y + h, 0xE2202930, 0xEA101519);
        g.fill(x, y, x + w, y + 1, 0xAAAC9E80);
        g.fill(x, y + h - 1, x + w, y + h, 0x90817663);
        corner(g, x, y, 1, 1);
        corner(g, x + w - 1, y, -1, 1);
        corner(g, x, y + h - 1, 1, -1);
        corner(g, x + w - 1, y + h - 1, -1, -1);
    }

    private static final int[][] SPRIG = {
            {0, 0, 24, 1, BRASS}, {0, 1, 1, 14, BRASS}, {2, 2, 4, 4, GOLD}, {4, 4, 9, 5, BRASS},
            {4, 5, 5, 8, BRASS}, {9, 3, 12, 4, GOLD}, {12, 2, 16, 3, BRASS}, {3, 8, 4, 10, GOLD}
    };

    private static void corner(GuiGraphicsExtractor g, int x, int y, int dx, int dy) {
        // Mirroring the pose itself would reverse the winding of the GUI quads.
        for (int[] r : SPRIG) {
            int left = x + (dx > 0 ? r[0] : 1 - r[2]);
            int top = y + (dy > 0 ? r[1] : 1 - r[3]);
            g.fill(left, top, left + r[2] - r[0], top + r[3] - r[1], r[4]);
        }
    }

    static void scrollbar(GuiGraphicsExtractor g, int x, int y, int height, int first, int visible, int total) {
        if (total <= visible) return;
        int thumb = Math.max(5, height * visible / total);
        int start = y + (height - thumb) * first / (total - visible);
        g.fill(x, y, x + 2, y + height, RULE);
        g.fill(x, start, x + 2, start + thumb, GOLD);
    }

    static void row(GuiGraphicsExtractor g, int x, int y, int w, int h, boolean focus) {
        if (focus) {
            g.fillGradient(x, y, x + w, y + h, 0xE7445F70, 0xE52B3E4C);
            g.fill(x, y + 1, x + 2, y + h - 1, GOLD);
        } else g.fill(x, y, x + w, y + h, 0x3B38444F);
    }

    static String fit(Font font, String text, int width) {
        if (font.width(text) <= width) return text;
        int available = width - font.width("…");
        return available < 0 ? "" : font.plainSubstrByWidth(text, available) + "…";
    }

    static boolean face(GuiGraphicsExtractor g, String sheet, int index, int x, int y, int size) {
        if (sheet.isEmpty() || index < 0 || index >= 8) return false;
        var tex = BattlerTextures.face(sheet);
        int[] dim = BattlerTextures.size(tex);
        int fw = dim[0] / 4, fh = dim[1] / 2;
        if (fw <= 0 || fh <= 0) return false;
        g.blit(RenderPipelines.GUI_TEXTURED, tex, x, y, index % 4 * fw, index / 4 * fh, size, size, fw, fh, dim[0], dim[1]);
        return true;
    }

    static void portrait(GuiGraphicsExtractor g, int x, int y, int size) {
        var profile = HeroProfilePayload.shown;
        if (profile != null && face(g, profile.face(), profile.faceIndex(), x, y, size)) return;
        var tex = BattlerTextures.character("$主人公");
        int[] dim = BattlerTextures.size(tex);
        int fw = dim[0] / 3, fh = dim[1] / 4;
        if (fw > 0 && fh > 0) g.blit(RenderPipelines.GUI_TEXTURED, tex, x, y, fw, 0, size, size, fw, fh, dim[0], dim[1]);
    }
}
