package dev.bs2mc.client;

import com.mojang.blaze3d.platform.InputConstants;
import dev.bs2mc.net.StoryInputPayload;
import dev.bs2mc.net.StoryPayload;
import net.minecraft.client.Minecraft;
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
    private static final int PAD = 4;
    private StoryPayload msg;
    private StoryCard card;
    private EndingCredits credits;
    private int elapsed, timeout;
    private int selected;
    private boolean sent;
    private StoryLayout layout;
    private int dialogTop, choiceLeft, choiceRight, scroll;
    private boolean revealChoice;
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
        var player = Minecraft.getInstance().player;
        var map = player == null || msg.position() != 2 ? null : ClientMaps.at(player.getBlockX(), player.getBlockZ());
        this.card = credits == null ? StoryCard.of(msg, map == null ? 0 : map.mapId()) : StoryCard.NONE;
        this.elapsed = 0;
        this.timeout = card.timeout(msg);
        this.selected = 0;
        this.layout = null;
        this.scroll = 0;
        this.revealChoice = false;
        this.sent = false;
        this.number = numberInput() ? range()[0] : 0;
        if (font != null) nameBox();
    }

    boolean showThreats() {
        return card == StoryCard.NONE && credits == null && !nameInput();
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
        Identifier portrait = !msg.face().isEmpty() && !veiled ? BattlerTextures.face(msg.face()) : null;
        int[] size = portrait == null ? null : BattlerTextures.size(portrait);
        boolean face = size != null && size[0] >= 4 && size[1] >= 2 && msg.faceIndex() >= 0 && msg.faceIndex() < 8;
        int faceSize = face ? (height <= 240 ? 28 : 32) : 0;
        int textX0 = PAD + (face ? faceSize + PAD : 0);
        int textWidth = w - textX0 - PAD - 3;
        int caret = msg.canAnswer() && timeout == 0 && msg.choices().isEmpty() ? 8 : 0;
        List<FormattedCharSequence> lines = new ArrayList<>();
        for (String line : (veiled ? "……" : msg.text()).split("\n", -1)) {
            line = line.replaceAll("^[\\s\u3000]+|[\\s\u3000]+$", "");   // (the game centres lines with wide spaces)
            if (!line.isEmpty() || !lines.isEmpty()) lines.addAll(font.split(styled(line), textWidth - caret));
        }
        while (!lines.isEmpty() && lines.get(lines.size() - 1).equals(FormattedCharSequence.EMPTY)) lines.remove(lines.size() - 1);
        if (msg.text().isEmpty()) lines.clear();
        int textH = Math.max(lines.size(), msg.text().isEmpty() ? 0 : 1) * (font.lineHeight + 1);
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
                ? font.split(Component.translatable("hud.bs2mc.number_keys"), textWidth - 6) : List.of();
        var answers = new ArrayList<List<FormattedCharSequence>>();
        if (!num) for (String choice : msg.choices()) answers.add(font.split(styled(choice), textWidth - 6));
        int[] counts = new int[answers.size()];
        for (int i = 0; i < counts.length; i++) counts[i] = answers.get(i).size();
        int numberHeight = num ? font.lineHeight + 4 + hints.size() * (font.lineHeight + 1) : 0;
        int reader = msg.canAnswer() ? 0 : font.lineHeight + 4;
        layout = new StoryLayout(textH, faceSize, PAD, font.lineHeight, counts, numberHeight,
                height - 31 - 2 * PAD - reader);
        scroll = revealChoice ? layout.reveal(selected, scroll) : layout.clamp(scroll);
        revealChoice = false;
        int h = PAD * 2 + layout.visible + reader;
        int x = (width - w) / 2;
        int y = Math.max(3, height - h - 7);
        dialogTop = y + PAD;
        choiceLeft = x + textX0 - (face ? 2 : 4);
        choiceRight = x + w - PAD;
        g.fillGradient(x, y, x + w, y + h, 0xD91F282F, 0xE213181D);
        g.fill(x, y, x + w, y + 1, 0xFF9E907A);
        g.fill(x, y + h - 1, x + w, y + h, 0xFF9E907A);
        if (face) {
            int fw = size[0] / 4, fh = size[1] / 2, i = msg.faceIndex();
            g.blit(RenderPipelines.GUI_TEXTURED, portrait, x + PAD, dialogTop, (i % 4) * fw, (i / 4) * fh,
                    faceSize, faceSize, fw, fh, size[0], size[1]);
        }
        int content = dialogTop - scroll;
        int bottom = dialogTop + layout.visible;
        g.enableScissor(choiceLeft, dialogTop - 2, choiceRight, bottom);
        int ty = content;
        for (FormattedCharSequence line : lines) {
            if (ty >= bottom) break;
            if (ty + font.lineHeight > dialogTop - 2) g.text(font, line, x + textX0, ty, 0xFFF0E8D8, true);
            ty += font.lineHeight + 1;
        }
        if (num) {
            int cy = content + layout.rows[0];
            String shown = "◀ " + number + " ▶   / " + range()[1];
            g.fill(choiceLeft, cy - 2, choiceRight, cy + font.lineHeight + 2, 0x60C8B070);
            g.text(font, shown, x + textX0 + 6, cy, msg.canAnswer() ? 0xFFFFF4C0 : 0xFF909090, true);
            cy += font.lineHeight + 4;
            for (var line : hints) {
                g.text(font, line, x + textX0 + 6, cy, 0xFFB9B09E, true);
                cy += font.lineHeight + 1;
            }
        } else {
            for (int k = 0; k < answers.size(); k++) {
                int cy = content + layout.rows[k];
                if (cy - 2 >= bottom) break;
                if (content + layout.rows[k + 1] <= dialogTop) continue;
                boolean on = k == selected && msg.canAnswer();
                if (on) g.fill(choiceLeft, cy - 2, choiceRight, content + layout.rows[k + 1] - 2, 0x60C8B070);
                for (var line : answers.get(k)) {
                    g.text(font, line, x + textX0 + 6, cy, msg.canAnswer() ? (on ? 0xFFFFF4C0 : 0xFFD8D0C0) : 0xFF909090, true);
                    cy += font.lineHeight + 1;
                }
            }
        }
        g.disableScissor();
        MenuSkin.scrollbar(g, choiceRight + 1, dialogTop, layout.visible, scroll, layout.visible, layout.height);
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
        if (card == StoryCard.ENDING) {
            EndingCredits.drawTitle(g, font, width, height, msg, elapsed + partialTick);
            return;
        }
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
        if (layout != null && layout.height > layout.visible
                && (e.key() == GLFW.GLFW_KEY_PAGE_UP || e.key() == GLFW.GLFW_KEY_PAGE_DOWN)) {
            int step = Math.max(10, layout.visible - 12);
            scroll = layout.clamp(scroll + (e.key() == GLFW.GLFW_KEY_PAGE_UP ? -step : step));
            return true;
        }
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
            revealChoice = true;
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
    public boolean mouseScrolled(double x, double y, double dx, double dy) {
        if (layout == null || layout.height == layout.visible || dy == 0) return false;
        scroll = layout.clamp(scroll + (dy > 0 ? -1 : 1) * (font.lineHeight + 1));
        return true;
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
        if (layout != null && e.x() >= choiceLeft && e.x() < choiceRight) {
            int k = layout.choiceAt(e.y() - dialogTop, scroll);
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
