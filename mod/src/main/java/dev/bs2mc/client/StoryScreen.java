package dev.bs2mc.client;

import dev.bs2mc.net.StoryInputPayload;
import dev.bs2mc.net.StoryPayload;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.FormattedCharSequence;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;

import java.util.ArrayList;
import java.util.List;

/**
 * The game's message window: the face on the left, the text, the choices under it. The player who started the event
 * reads on with Enter / Space / R / a click and picks a choice with the arrows or the mouse; the rest of the party
 * reads along (Esc closes it for them). The world goes on behind it (no pause, no blur).
 */
public class StoryScreen extends Screen {
    private static final int FACE = 64, PAD = 8, LINES = 4;
    private StoryPayload msg;
    private int selected;
    private boolean sent;
    private int choiceTop = -1;

    public StoryScreen(StoryPayload msg) {
        super(Component.literal("BS2"));
        show(msg);
    }

    /** A new message from the server into the open window. */
    public void show(StoryPayload msg) {
        this.msg = msg;
        this.selected = 0;
        this.sent = false;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float a) {
        // nothing: the world stays as it is behind the window
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float a) {
        var font = this.font;
        int w = Math.min(width - 20, 460);
        // (an adult scene's line, for a player who chose not to see those: "…", no face)
        boolean veiled = msg.adult() && Bs2ClientConfig.HIDE_ADULT.get() && !msg.text().isEmpty();
        boolean face = !msg.face().isEmpty() && !veiled;
        int textX0 = PAD + (face ? FACE + PAD : 0);
        List<FormattedCharSequence> lines = new ArrayList<>();
        for (String line : (veiled ? "……" : clean(msg.text())).split("\n", -1))
            lines.addAll(font.split(Component.literal(line), w - textX0 - PAD));
        if (msg.text().isEmpty()) lines.clear();
        int textH = Math.max(lines.size(), msg.text().isEmpty() ? 0 : LINES) * (font.lineHeight + 2);
        int choicesH = msg.choices().size() * (font.lineHeight + 4);
        int h = PAD * 2 + Math.max(face ? FACE : 0, textH) + (choicesH > 0 ? choicesH + (textH > 0 ? PAD : 0) : 0);
        int x = (width - w) / 2;
        int y = switch (msg.position()) {
            case 0 -> 10;
            case 1 -> (height - h) / 2;
            default -> height - h - 34;              // above the hotbar
        };
        g.fill(x, y, x + w, y + h, 0xD0101018);
        g.fill(x, y, x + w, y + 1, 0xFF8C7A5A);
        g.fill(x, y + h - 1, x + w, y + h, 0xFF8C7A5A);
        if (face) {
            Identifier tex = BattlerTextures.face(msg.face());
            int[] size = BattlerTextures.size(tex);
            int fw = size[0] / 4, fh = size[1] / 2, i = msg.faceIndex();
            g.blit(RenderPipelines.GUI_TEXTURED, tex, x + PAD, y + PAD, (i % 4) * fw, (i / 4 % 2) * fh, FACE, FACE, fw, fh, size[0], size[1]);
        }
        int ty = y + PAD;
        for (FormattedCharSequence line : lines) {
            g.text(font, line, x + textX0, ty, 0xFFF0E8D8, true);
            ty += font.lineHeight + 2;
        }
        choiceTop = -1;
        if (!msg.choices().isEmpty()) {
            int cy = y + PAD + Math.max(face && textH > 0 ? FACE : 0, textH) + (textH > 0 ? PAD : 0);
            choiceTop = cy;
            for (int k = 0; k < msg.choices().size(); k++) {
                boolean on = k == selected && msg.canAnswer();
                if (on) g.fill(x + textX0 - 4, cy - 2, x + w - PAD, cy + font.lineHeight + 2, 0x60C8B070);
                g.text(font, Component.literal(clean(msg.choices().get(k))), x + textX0 + 6, cy,
                        msg.canAnswer() ? (on ? 0xFFFFF4C0 : 0xFFD8D0C0) : 0xFF909090, true);
                cy += font.lineHeight + 4;
            }
        }
        // the sign that it waits for this player (or that another player answers)
        String sign = !msg.canAnswer() ? Component.translatable("hud.bs2mc.story_other").getString()
                : msg.choices().isEmpty() && (System.currentTimeMillis() / 400) % 2 == 0 ? "▼" : "";
        if (!sign.isEmpty()) g.text(font, sign, x + w - PAD - font.width(sign), y + h - PAD - font.lineHeight + 2, 0xFFB0A080, true);
    }

    @Override
    public boolean keyPressed(KeyEvent e) {
        if (!msg.canAnswer()) return super.keyPressed(e);
        int n = msg.choices().size();
        if (n > 0 && e.isUp()) { selected = (selected + n - 1) % n; return true; }
        if (n > 0 && e.isDown()) { selected = (selected + 1) % n; return true; }
        if (e.isSelection() || TalkKey.KEY.matches(e)) { send(n > 0 ? selected : 0); return true; }
        if (e.isEscape()) {
            if (n == 0) send(0);
            else if (msg.cancelType() > 0) send(-1);
            return true;                                   // (a choice that cannot be cancelled stays)
        }
        return super.keyPressed(e);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent e, boolean doubleClick) {
        if (!msg.canAnswer()) return false;
        int n = msg.choices().size();
        if (n == 0) { send(0); return true; }
        if (choiceTop >= 0) {
            int k = (int) Math.floor((e.y() - choiceTop + 2) / (font.lineHeight + 4));
            if (k >= 0 && k < n) { send(k); return true; }
        }
        return false;
    }

    @Override
    public boolean shouldCloseOnEsc() {
        return !msg.canAnswer();
    }

    private void send(int choice) {
        if (sent) return;
        sent = true;
        ClientPacketDistributor.sendToServer(new StoryInputPayload(false, choice));
    }

    /** The game's control codes the window does not draw yet (colours, icons, pauses, sizes) taken out. */
    static String clean(String t) {
        return t.replaceAll("\\\\[A-Za-z]+\\[[^\\]]*]", "")
                .replaceAll("\\\\[.|!><^${}]", "")
                .replace("\\\\", "\\");
    }
}
