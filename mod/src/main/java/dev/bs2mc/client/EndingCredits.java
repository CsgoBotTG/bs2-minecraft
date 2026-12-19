package dev.bs2mc.client;

import dev.bs2mc.net.StoryPayload;
import dev.bs2mc.story.StoryData;
import net.minecraft.client.gui.Font;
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
        g.fill(0, 0, width, height, 0xFF000000);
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
            if (row.isEmpty()) continue;
            float k = lineScale(font.width(row), font.lineHeight);
            g.pose().pushMatrix();
            g.pose().translate(LEFT, PAD + i * LINE - y + (LINE - font.lineHeight * k) / 2);
            g.pose().scale(k, k);
            g.text(font, row, 0, 0, 0xFFFFFFFF, false);
            g.pose().popMatrix();
        }
        g.pose().popMatrix();
        g.disableScissor();
    }
}
