package dev.bs2mc.client;

import com.mojang.blaze3d.platform.InputConstants;
import dev.bs2mc.net.StoryInputPayload;
import dev.bs2mc.net.StoryPayload;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.InputWithModifiers;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.FormattedCharSequence;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;

import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;

/**
 * The game's message window: the face on the left, the text, the choices under it. The player who started the event
 * reads on with Enter / Space / R / a click and picks a choice with the arrows or the mouse; the rest of the party
 * reads along (Esc closes it for them). The world goes on behind it (no pause, no blur).
 */
public class StoryScreen extends Screen {
    private static final int FACE = 32, PAD = 4, LINES = 1;
    private StoryPayload msg;
    private StoryCard card;
    private EndingCredits credits;
    private int elapsed, timeout;
    private int selected;
    private boolean sent;
    private int choiceTop = -1, choiceLeft, choiceRight;
    private long number;                  // a number input (103): the number being entered
    private net.minecraft.client.gui.components.EditBox nameBox;   // a name input (303): where the name is typed

    public StoryScreen(StoryPayload msg) {
        super(Component.literal("BS2"));
        show(msg);
    }

    /** A new message from the server into the open window. */
    public void show(StoryPayload msg) {
        this.msg = msg;
        this.credits = EndingCredits.from(msg);
        this.card = credits == null ? StoryCard.of(msg) : StoryCard.NONE;
        this.elapsed = 0;
        this.timeout = card.timeout(msg);
        this.selected = 0;
        this.choiceTop = -1;
        this.sent = false;
        this.number = numberInput() ? range()[0] : 0;
        if (font != null) nameBox();
    }

    /** The message is a name input (the game's 303): its "choices" are the most characters and the name offered. */
    private boolean nameInput() {
        return msg.cancelType() == dev.bs2mc.story.Interpreter.NAME_INPUT && msg.choices().size() >= 2;
    }

    @Override
    protected void init() {
        nameBox();
    }

    /** The box to type the name in, while a name input is on screen (for the one who answers it). */
    private void nameBox() {
        if (nameBox != null) { removeWidget(nameBox); nameBox = null; }
        if (!nameInput() || !msg.canAnswer()) return;
        int w = 160;
        nameBox = new net.minecraft.client.gui.components.EditBox(font, (width - w) / 2, height - 90, w, 20, Component.translatable("hud.bs2mc.name_input"));
        int max = 8;
        try { max = Integer.parseInt(msg.choices().get(0)); } catch (NumberFormatException ignored) {}
        nameBox.setMaxLength(Math.max(1, max));
        nameBox.setValue(msg.choices().get(1).length() > max ? msg.choices().get(1).substring(0, max) : msg.choices().get(1));
        addRenderableWidget(nameBox);
        setInitialFocus(nameBox);
    }

    /** The message is a number input (the game's 103): its "choices" are min, max and digits. */
    private boolean numberInput() {
        return msg.cancelType() == dev.bs2mc.story.Interpreter.NUMBER_INPUT && msg.choices().size() >= 2;
    }

    private long[] range() {
        try {
            return new long[] {Long.parseLong(msg.choices().get(0)), Long.parseLong(msg.choices().get(1))};
        } catch (NumberFormatException e) {
            return new long[] {0, 0};
        }
    }

    private void setNumber(long n) {
        long[] r = range();
        number = Math.max(r[0], Math.min(r[1], n));
    }

    @Override
    public void tick() {
        super.tick();
        if (sent) return;
        elapsed++;
        if (!StoryCard.plain(msg)) return;
        boolean input = msg.canAnswer() && minecraft.isWindowActive();
        boolean ctrl = input && (down(GLFW.GLFW_KEY_LEFT_CONTROL) || down(GLFW.GLFW_KEY_RIGHT_CONTROL));
        if (credits != null) {
            boolean fast = input && (down(GLFW.GLFW_KEY_LEFT_SHIFT) || down(GLFW.GLFW_KEY_RIGHT_SHIFT)
                    || down(GLFW.GLFW_KEY_SPACE) || down(GLFW.GLFW_KEY_ENTER) || down(GLFW.GLFW_KEY_KP_ENTER)
                    || minecraft.mouseHandler.isLeftPressed());
            if (credits.tick(fast, ctrl) && msg.canAnswer()) send(0);
        } else if (StoryCard.advance(msg, elapsed, timeout, ctrl)) send(0);
    }

    private boolean down(int key) {
        return InputConstants.isKeyDown(minecraft.getWindow(), key);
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
        if (credits != null) {
            credits.draw(g, font, width, height, a);
            return;
        }
        if (card != StoryCard.NONE) {
            drawCard(g, a);
            return;
        }
        var font = this.font;
        int w = Math.min(width - 18, Math.max(274, width * 7 / 10));   // a strip at the bottom, not over the whole screen
        // (an adult scene's line, for a player who chose not to see those: "…", no face)
        boolean veiled = msg.adult() && Bs2ClientConfig.HIDE_ADULT.get() && !msg.text().isEmpty();
        boolean face = !msg.face().isEmpty() && !veiled;
        int textX0 = PAD + (face ? FACE + PAD : 0);
        List<FormattedCharSequence> lines = new ArrayList<>();
        for (String line : (veiled ? "……" : msg.text()).split("\n", -1)) {
            line = line.replaceAll("^[\\s\u3000]+|[\\s\u3000]+$", "");   // (the game centres lines with wide spaces)
            if (!line.isEmpty() || !lines.isEmpty()) lines.addAll(font.split(styled(line), w - textX0 - PAD));
        }
        while (!lines.isEmpty() && lines.get(lines.size() - 1).equals(FormattedCharSequence.EMPTY)) lines.remove(lines.size() - 1);
        if (msg.text().isEmpty()) lines.clear();
        int textH = Math.max(lines.size(), msg.text().isEmpty() ? 0 : LINES) * (font.lineHeight + 1);
        if (nameInput()) {                           // a name input: its box (a widget) and how to confirm it
            int bx = (width - 200) / 2, by = height - 116;
            g.fill(bx, by, bx + 200, by + 56, 0xDA14191F);
            g.fill(bx, by, bx + 200, by + 1, 0xFF9E907A);
            g.centeredText(font, Component.translatable("hud.bs2mc.name_input"), width / 2, by + 6, 0xFFF0E8D8);
            if (!msg.canAnswer()) g.centeredText(font, Component.translatable("hud.bs2mc.story_other"), width / 2, by + 30, 0xFF909090);
            super.extractRenderState(g, mouseX, mouseY, a);
            return;
        }
        boolean num = numberInput();
        List<FormattedCharSequence> hints = num && msg.canAnswer()
                ? font.split(Component.translatable("hud.bs2mc.number_keys"), w - textX0 - PAD - 6)
                : List.of();
        int choicesH = num ? (font.lineHeight + 4) + hints.size() * (font.lineHeight + 1)
                : msg.choices().size() * (font.lineHeight + 4);
        // The other party members see a status line below the choices, never on top of the last answer.
        if (!msg.canAnswer()) choicesH += font.lineHeight + 4;
        int h = PAD * 2 + Math.max(face ? FACE : 0, textH) + (choicesH > 0 ? choicesH + (textH > 0 ? PAD : 0) : 0);
        int x = (width - w) / 2;
        int y = Math.max(3, height - h - 7);
        g.fill(x, y, x + w, y + h, 0xDA14191F);
        g.fill(x, y, x + w, y + 1, 0xFF9E907A);
        g.fill(x, y + h - 1, x + w, y + h, 0xFF9E907A);
        if (face) {
            Identifier tex = BattlerTextures.face(msg.face());
            int[] size = BattlerTextures.size(tex);
            int fw = size[0] / 4, fh = size[1] / 2, i = msg.faceIndex();
            g.blit(RenderPipelines.GUI_TEXTURED, tex, x + PAD, y + PAD, (i % 4) * fw, (i / 4 % 2) * fh, FACE, FACE, fw, fh, size[0], size[1]);
        }
        int ty = y + PAD;
        for (FormattedCharSequence line : lines) {
            g.text(font, line, x + textX0, ty, 0xFFF0E8D8, true);
            ty += font.lineHeight + 1;
        }
        choiceTop = -1;
        if (num) {                                   // a number input: the number, and how to change it
            int cy = y + PAD + Math.max(face && textH > 0 ? FACE : 0, textH) + (textH > 0 ? PAD : 0);
            String shown = "◀ " + number + " ▶   / " + range()[1];
            g.fill(x + textX0 - 4, cy - 2, x + w - PAD, cy + font.lineHeight + 2, 0x60C8B070);
            g.text(font, shown, x + textX0 + 6, cy, msg.canAnswer() ? 0xFFFFF4C0 : 0xFF909090, true);
            cy += font.lineHeight + 4;
            for (var line : hints) {
                g.text(font, line, x + textX0 + 6, cy, 0xFFB9B09E, true);
                cy += font.lineHeight + 1;
            }
        } else if (!msg.choices().isEmpty()) {
            int cy = y + PAD + Math.max(face && textH > 0 ? FACE : 0, textH) + (textH > 0 ? PAD : 0);
            choiceTop = cy;
            choiceLeft = x + textX0 - 4;
            choiceRight = x + w - PAD;
            for (int k = 0; k < msg.choices().size(); k++) {
                boolean on = k == selected && msg.canAnswer();
                if (on) g.fill(x + textX0 - 4, cy - 2, x + w - PAD, cy + font.lineHeight + 2, 0x60C8B070);
                g.text(font, styled(msg.choices().get(k)), x + textX0 + 6, cy,
                        msg.canAnswer() ? (on ? 0xFFFFF4C0 : 0xFFD8D0C0) : 0xFF909090, true);
                cy += font.lineHeight + 4;
            }
        }
        if (timeout == 0 && msg.canAnswer() && StoryCard.plain(msg) && y > font.lineHeight + 6) {
            var hint = Component.translatable("hud.bs2mc.story_skip");
            g.text(font, hint, x + w - font.width(hint), y - font.lineHeight - 3, 0xFFE0D6C4, true);
        }
        // the sign that it waits for this player (or that another player answers)
        String sign = !msg.canAnswer() ? Component.translatable("hud.bs2mc.story_other").getString()
                : timeout == 0 && msg.choices().isEmpty() && (System.currentTimeMillis() / 400) % 2 == 0 ? "▼" : "";
        if (!sign.isEmpty()) g.text(font, sign, x + w - PAD - font.width(sign), y + h - PAD - font.lineHeight + 2, 0xFFB0A080, true);
    }

    private void drawCard(GuiGraphicsExtractor g, float partialTick) {
        boolean battle = card == StoryCard.VICTORY;
        boolean poem = card == StoryCard.VERSE || card == StoryCard.COUPLET;
        float age = elapsed + partialTick;
        float opacity = Math.clamp(Math.min(age / 8, (card.ticks - age) / 10), 0F, 1F);
        if (battle) {
            int shade = (int) (192 * opacity) << 24;
            g.fillGradient(0, 0, width, height / 2, 0, shade);
            g.fillGradient(0, height / 2, width, height, shade, 0);
        } else {
            g.fill(0, 0, width, height, 0xFF000000);
        }
        if (opacity <= 0) return;
        var lines = msg.text().strip().lines().map(StoryScreen::styled).toList();
        int widest = lines.stream().mapToInt(font::width).max().orElse(1);
        int step = font.lineHeight + 5;
        float scale = Math.min(width * (poem ? 0.76F : 0.84F) / Math.max(1, widest), height / (poem ? 144F : 60F));
        int color = ((int) (opacity * 255) << 24) | 0xF0E8D8;
        g.pose().pushMatrix();
        g.pose().translate(width * 0.5F, height * 0.5F);
        g.pose().scale(scale, scale);
        int y = -((lines.size() - 1) * step + font.lineHeight) / 2;
        for (var line : lines) {
            g.text(font, line, -font.width(line) / 2, y, color, false);
            y += step;
        }
        g.pose().popMatrix();
    }

    @Override
    public boolean keyPressed(KeyEvent e) {
        if (!msg.canAnswer()) return super.keyPressed(e);
        if (credits != null) return true;
        if (nameInput()) {
            if (e.isConfirmation()) { sendName(); return true; }
            if (e.isEscape()) { send(0); return true; }                    // (the name offered)
            return super.keyPressed(e);
        }
        var direction = MenuDirection.from(e);
        if (numberInput()) {
            long[] r = range();
            if (e.getDigit() != InputWithModifiers.NOT_DIGIT) setNumber(Math.min(number * 10 + e.getDigit(), Integer.MAX_VALUE));
            else if (e.input() == 259) setNumber(number / 10);             // backspace
            else if (direction != MenuDirection.NONE) setNumber(direction.number(number, e.hasShiftDown(), r[0], r[1]));
            else if (e.isSelection() || TalkKey.KEY.matches(e)) send((int) number);
            else if (e.isEscape()) send((int) r[0]);                        // (the least: "nothing" in the game's own uses)
            else return super.keyPressed(e);
            return true;
        }
        int n = msg.choices().size();
        if (n > 0 && direction != MenuDirection.NONE) {
            selected = Math.floorMod(selected + direction.step, n);
            return true;
        }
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
        if (credits != null) return true;
        int n = msg.choices().size();
        if (e.button() != 0) {
            if (!TalkKey.KEY.matchesMouse(e)) return false;
            if (nameInput()) sendName();
            else send(numberInput() ? (int) number : n > 0 ? selected : 0);
            return true;
        }
        if (nameInput()) return super.mouseClicked(e, doubleClick);
        if (numberInput()) { send((int) number); return true; }
        if (n == 0) { send(0); return true; }
        if (choiceTop >= 0 && e.x() >= choiceLeft && e.x() < choiceRight) {
            int k = (int) Math.floor((e.y() - choiceTop + 2) / (font.lineHeight + 4));
            if (k >= 0 && k < n) { send(k); return true; }
        }
        return false;
    }

    @Override
    public boolean shouldCloseOnEsc() {
        return !msg.canAnswer();
    }

    private void sendName() {
        if (sent || nameBox == null) return;
        sent = true;
        String name = nameBox.getValue().strip();
        ClientPacketDistributor.sendToServer(new StoryInputPayload(false, 0, name, msg.prompt()));
    }

    private void send(int choice) {
        if (sent) return;
        sent = true;
        ClientPacketDistributor.sendToServer(new StoryInputPayload(false, choice, "", msg.prompt()));
    }

    private static final java.util.regex.Pattern COLOR = java.util.regex.Pattern.compile("\\\\[Cc]\\[(\\d+)]");
    private static int[] palette;

    /**
     * A line with the game's text colours (\C[n]: colour n of the windowskin's palette, Graphics/System/Window.png -
     * 8 x 4 squares at its lower right, as Window_Base#text_color reads them; 0 the normal one) and the other codes
     * taken out.
     */
    static Component styled(String line) {
        net.minecraft.network.chat.MutableComponent out = Component.empty();
        java.util.regex.Matcher m = COLOR.matcher(line);
        int at = 0, color = 0;
        while (m.find()) {
            add(out, line.substring(at, m.start()), color);
            color = Integer.parseInt(m.group(1));
            at = m.end();
        }
        add(out, line.substring(at), color);
        return out;
    }

    private static void add(net.minecraft.network.chat.MutableComponent out, String part, int color) {
        String t = clean(part);
        if (t.isEmpty()) return;
        int rgb = color == 0 ? -1 : textColor(color);
        out.append(rgb < 0 ? Component.literal(t) : Component.literal(t).withColor(rgb));
    }

    /** Colour n (0-31) of the windowskin, or -1 without it. */
    private static int textColor(int n) {
        if (palette == null) {
            palette = new int[32];
            java.util.Arrays.fill(palette, -1);
            try {
                var files = dev.bs2mc.data.Bs2Game.files();
                String path = files == null ? null : files.find("Graphics/System", "Window", ".png");
                if (path != null) try (var img = com.mojang.blaze3d.platform.NativeImage.read(files.read(path))) {
                    for (int k = 0; k < 32; k++) {
                        int argb = img.getPixel(64 + (k % 8) * 8, 96 + (k / 8) * 8);
                        palette[k] = argb & 0xFFFFFF;
                    }
                }
            } catch (java.io.IOException | RuntimeException ignored) {
                // no windowskin: the text stays in its one colour
            }
        }
        return n >= 0 && n < 32 ? palette[n] : -1;
    }

    /** The game's control codes the window does not draw yet (colours, icons, pauses, sizes) taken out. */
    static String clean(String t) {
        return t.replaceAll("\\\\[A-Za-z]+\\[[^\\]]*]", "")
                .replaceAll("\\\\[.|!><^${}]", "")
                .replace("\\\\", "\\");
    }
}
