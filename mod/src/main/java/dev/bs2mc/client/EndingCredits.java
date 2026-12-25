package dev.bs2mc.client;

import dev.bs2mc.net.StoryPayload;
import dev.bs2mc.story.StoryData;
import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.Component;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/** CE212, called by both 121/e1 and 391/e2. All rows are plain text, including the final indented signature. */
final class EndingCredits {
    private static final int WIDTH = 640, HEIGHT = 480, PAD = 12, LEFT = PAD + 4, LINE = 24;
    private final String[] lines;
    private final int speed;
    private final boolean noFast;
    private float previous = -HEIGHT, offset = -HEIGHT;

    private EndingCredits(String text, int speed, boolean noFast) {
        this.lines = text.split("\\n", -1);
        this.speed = speed;
        this.noFast = noFast;
    }

    static EndingCredits from(StoryPayload msg) {
        if (!StoryCard.plain(msg) || msg.adult() || msg.position() != 1 || !msg.face().isEmpty()
                || !msg.text().contains("\n")) return null;
        var credits = StoryData.common(212);
        if (credits == null || !StoryCard.matches(msg.text(), credits.list(), 0, 105)) return null;
        var command = credits.list().getFirst();
        return new EndingCredits(msg.text(), command.i(0), command.b(1));
    }

    /** Window_ScrollText starts one full viewport below the top. Each game tick advances three VX frames. */
    boolean tick(boolean fast, boolean ctrl) {
        previous = offset;
        offset += 3 * (!noFast && ctrl ? 25 : speed * (!noFast && fast ? 1F : 0.5F));
        return offset >= lines.length * LINE + 1;
    }

    static float scale(int width, int height) {
        return Math.min(width / (float) WIDTH, height / (float) HEIGHT);
    }

    // The local Scripts.rvdata2 Fonts override is 23px. Fit a wide line uniformly without changing its duration.
    static float lineScale(int width, int lineHeight) {
        return Math.min(23F / lineHeight, (WIDTH - 2F * LEFT) / Math.max(1, width));
    }

    void draw(GuiGraphicsExtractor g, Font font, int width, int height, float partialTick) {
        backdrop(g, width, height);
        float zoom = scale(width, height);
        float left = (width - WIDTH * zoom) / 2, top = (height - HEIGHT * zoom) / 2;
        float y = previous + (offset - previous) * Math.clamp(partialTick, 0F, 1F);
        g.enableScissor(Math.round(left), Math.round(top + PAD * zoom),
                Math.round(width - left), Math.round(height - top - PAD * zoom));
        g.pose().pushMatrix();
        g.pose().translate(left, top);
        g.pose().scale(zoom, zoom);
        int start = Math.max(0, (int) Math.floor(y / LINE));
        for (int i = start; i < lines.length && i * LINE - y < HEIGHT - 2 * PAD; i++) {
            String row = lines[i];
            if (row.isBlank()) continue;
            boolean heading = row.startsWith("○");
            float k = lineScale(font.width(row), font.lineHeight);
            if (!heading) k = Math.min(k, 19F / font.lineHeight);
            float baseline = PAD + i * LINE - y + LINE / 2F;
            float edge = Math.min(baseline, HEIGHT - baseline) - PAD;
            int alpha = Math.clamp((int) (edge * 255 / LINE), 0, 255);
            if (alpha < 8) continue;
            g.pose().pushMatrix();
            g.pose().translate(LEFT, PAD + i * LINE - y + (LINE - font.lineHeight * k) / 2);
            g.pose().scale(k, k);
            g.text(font, row, 0, 0, alpha << 24 | (heading ? 0xF5CD87 : 0xECE8F2), false);
            g.pose().popMatrix();
        }
        g.pose().popMatrix();
        g.disableScissor();
    }

    private static void backdrop(GuiGraphicsExtractor g, int w, int h) {
        g.fillGradient(0, 0, w, h / 2, 0xFF03030A, 0xFF191427);
        g.fillGradient(0, h / 2, w, h, 0xFF191427, 0xFF04040B);
        // Keep the text column clear even at narrow aspect ratios.
        int margin = Math.round((w - (WIDTH - LEFT) * scale(w, h)) / 2);
        for (int i = 1; i <= 42 && margin > 6; i++) {
            int x = 2 + i * 139 % (margin - 4);
            int y = i * 71 % Math.max(1, h);
            if ((i & 1) == 0) x = w - x;
            if (i % 7 == 0) star(g, x, y, 0x92745F);
            else g.fill(x, y, x + 1, y + 1, 0xFF55495F);
        }
    }

    private static void star(GuiGraphicsExtractor g, int x, int y, int rgb) {
        g.fill(x - 2, y, x + 3, y + 1, 0x80000000 | rgb);
        g.fill(x, y - 3, x + 1, y + 4, 0xFF000000 | rgb);
        g.fill(x - 1, y - 1, x + 2, y + 2, 0x80000000 | rgb);
    }

    static void drawTitle(GuiGraphicsExtractor g, Font font, int w, int h, StoryPayload msg, float age) {
        backdrop(g, w, h);
        int x = w / 2, y = h / 2;
        float k = Math.min(3.2F * scale(w, h), w * .8F / Math.max(1, font.width(msg.text())));
        int gap = Math.round(1.5F * k * font.lineHeight);
        for (int line : new int[]{y - gap, y + gap}) {
            int span = Math.round(w * .17F);
            g.fill(x - span, line, x - 5, line + 1, 0xFF775942);
            g.fill(x + 6, line, x + span, line + 1, 0xFF775942);
            star(g, x, line, 0xFFD48A);
        }
        g.pose().pushMatrix();
        g.pose().translate(x - font.width(msg.text()) * k / 2, y - font.lineHeight * k / 2);
        g.pose().scale(k, k);
        g.text(font, msg.text(), 0, 0, 0xFFFFE7BB, true);
        g.pose().popMatrix();
        String hint = msg.canAnswer() ? "▼" : Component.translatable("hud.bs2mc.story_other").getString();
        g.text(font, hint, x - font.width(hint) / 2, y + gap + 10, 0xFFD1B992, false);
        if (age < 12) g.fill(0, 0, w, h, (int) (255 * (1 - age / 12)) << 24);
    }
}
