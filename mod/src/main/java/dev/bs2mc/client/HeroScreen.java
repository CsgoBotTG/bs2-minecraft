package dev.bs2mc.client;

import static dev.bs2mc.client.MenuSkin.*;

import dev.bs2mc.net.HeroPayload;
import dev.bs2mc.net.HeroProfilePayload;
import dev.bs2mc.net.MenuPickPayload;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;

/** Local pause landing. Inventory mutations always go through a fresh server view. */
public final class HeroScreen extends ScaledMenu {
    private static final String[] LABELS = {"equipment", "inventory", "magic", "skills", "system", "quit"};
    static final int INVENTORY = 1, MAGIC = 2, SKILLS = 3;
    private int selected, previousX = -1, previousY = -1;
    private long requested;
    int section;
    final java.util.Map<String, MenuGrid.Bookmark> positions = new java.util.HashMap<>();
    private boolean denied;

    HeroScreen() { super(Component.translatable("screen.bs2mc.hero")); }

    // Escape repeats enter the new screen before the original key has been released.
    private static boolean escapeHeld;

    static boolean repeatEscape() {
        boolean repeat = escapeHeld;
        escapeHeld = com.mojang.blaze3d.platform.InputConstants.isKeyDown(
                Minecraft.getInstance().getWindow(), org.lwjgl.glfw.GLFW.GLFW_KEY_ESCAPE);
        return repeat && escapeHeld;
    }

    static void releaseEscape(net.neoforged.neoforge.client.event.InputEvent.Key event) {
        if (event.getKeyEvent().isEscape() && event.getAction() == org.lwjgl.glfw.GLFW.GLFW_RELEASE) escapeHeld = false;
    }

    static void opening(ScreenEvent.Opening event) {
        Minecraft mc = Minecraft.getInstance();
        if (event.getCurrentScreen() != null || !(event.getNewScreen() instanceof PauseScreen pause)
                || !pause.showsPauseMenu() || (!mc.isWindowActive() && !dev.bs2mc.dev.DevShot.ON) || mc.player == null || !mc.player.isAlive()
                || mc.player.isSpectator() || mc.level == null || mc.level.dimension() != dev.bs2mc.map.MapWorld.WONDERLAND) return;
        if (repeatEscape() || QuickSkillHud.cancelSelection()) event.setCanceled(true);
        else event.setNewScreen(new HeroScreen());
    }

    boolean accept(String window) {
        if (requested == 0 || !(section == SKILLS ? window.equals("skills")
                : window.equals("hero") || window.equals("combat_items"))) return false;
        requested = 0;
        return true;
    }

    @Override public boolean isPauseScreen() { return requested == 0; }

    @Override public void tick() {
        if (requested != 0 && net.minecraft.util.Util.getMillis() - requested > 2000) {
            denied = true;
            requested = 0;
        }
    }

    void inventory() {
        selected = INVENTORY;
        activate(INVENTORY);
    }

    private void activate(int index) {
        if (index < 0) return;
        selected = index;
        if (index == 4) {
            requested = 0;
            minecraft.setScreen(new PauseScreen(true) {
                @Override public void onClose() { minecraft.setScreen(HeroScreen.this); }
            });
        } else if (index == 5) {
            requested = 0;
            minecraft.setScreen(new ConfirmScreen(yes -> {
                if (yes) minecraft.getReportingContext().draftReportHandled(minecraft, this,
                        () -> minecraft.disconnectFromWorld(ClientLevel.DEFAULT_QUIT_MESSAGE), true);
                else minecraft.setScreen(this);
            }, label(5), Component.translatable("screen.bs2mc.quit_confirm")));
        } else if (requested == 0) {
            denied = false;
            section = index;
            requested = net.minecraft.util.Util.getMillis();
            ClientPacketDistributor.sendToServer(new MenuPickPayload(index == SKILLS ? "skills" : "hero", -2));
        }
    }

    private static Component label(int index) { return Component.translatable("screen.bs2mc." + LABELS[index]); }
    private int panelW() { return Math.min(menuWidth() - 18, 422); }
    private int panelH() { return Math.min(menuHeight() - 16, 226); }
    private int rowY(int i) {
        return (menuHeight() - panelH()) / 2 + 29 + i * rowH() + (i >= 4 ? 10 : 0);
    }
    private int rowH() { return (panelH() - 48) / LABELS.length; }
    private int hit(double mx, double my) {
        int left = (menuWidth() - panelW()) / 2;
        if (mx < left + 8 || mx >= left + panelW() * 9 / 25 - 5) return -1;
        for (int i = 0; i < LABELS.length; i++) if (my >= rowY(i) && my < rowY(i) + rowH()) return i;
        return -1;
    }

    @Override public boolean keyPressed(KeyEvent event) {
        if (event.isEscape() && repeatEscape()) return true;
        var direction = MenuDirection.from(event);
        if (direction != MenuDirection.NONE) selected = Math.floorMod(selected + direction.step, LABELS.length);
        else if (event.isSelection() || TalkKey.KEY.matches(event)) activate(selected);
        else if (MenuScreen.KEY.matches(event)) activate(INVENTORY);
        else if (MenuScreen.SKILLS.matches(event)) activate(SKILLS);
        else return super.keyPressed(event);
        return true;
    }

    @Override public boolean mouseClicked(MouseButtonEvent event, boolean twice) {
        event = local(event);
        if (event.button() == 0) activate(hit(event.x(), event.y()));
        else if (event.button() == 1) onClose();
        else if (TalkKey.KEY.matchesMouse(event)) activate(selected);
        else if (MenuScreen.KEY.matchesMouse(event)) activate(INVENTORY);
        else if (MenuScreen.SKILLS.matchesMouse(event)) activate(SKILLS);
        else return false;
        return true;
    }

    @Override public void extractBackground(GuiGraphicsExtractor g, int mx, int my, float tick) {
        g.fill(0, 0, width, height, 0x6020252A);
    }

    @Override void drawMenu(GuiGraphicsExtractor g, int mx, int my, float tick) {
        int w = panelW(), h = panelH(), x = (menuWidth() - w) / 2, y = (menuHeight() - h) / 2;
        int split = x + w * 9 / 25;
        if (mx != previousX || my != previousY) {
            previousX = mx;
            previousY = my;
            int hovered = hit(mx, my);
            if (hovered >= 0) selected = hovered;
        }
        panel(g, x, y, w, h);
        g.fill(split, y + 10, split + 1, y + h - 10, RULE);
        g.text(font, title, x + 14, y + 12, GOLD, true);
        g.fill(x + 13, rowY(4) - 6, split - 10, rowY(4) - 5, RULE);
        for (int i = 0; i < LABELS.length; i++) {
            int ry = rowY(i), ty = ry + (rowH() - font.lineHeight) / 2;
            if (i == selected) row(g, x + 8, ry, split - x - 13, rowH() - 1, true);
            String name = fit(font, label(i).getString(), split - x - 22);
            g.text(font, name, x + 15, ty, i == selected ? GOLD : i < 4 ? PAPER : BLUE, true);
            var key = i == INVENTORY ? MenuScreen.KEY : i == SKILLS ? MenuScreen.SKILLS : null;
            if (key != null && !key.isUnbound()) {
                String hint = Hotbar.keyLabel(key);
                int keyX = split - 12 - font.width(hint);
                if (keyX > x + 20 + font.width(name)) g.text(font, hint, keyX, ty, BLUE, false);
            }
        }
        status(g, split + 12, y, x + w - 12, h);
    }

    private void status(GuiGraphicsExtractor g, int x, int y, int end, int h) {
        var stats = HeroPayload.shown;
        var profile = HeroProfilePayload.shown;
        int range = end - x, size = Math.min(range / 3, h / 3);
        int faceY = y + 30;
        portrait(g, x, faceY, size);
        if (stats == null || minecraft.player == null) return;
        var level = Component.translatable("hud.bs2mc.hero_level", stats.level());
        String name = profile == null ? "" : profile.name();
        if (profile != null && !profile.role().isBlank())
            name = name.isBlank() ? profile.role() : name + "  ·  " + profile.role();
        g.text(font, fit(font, name, range - font.width(level) - 8), x, y + 12, PAPER, true);
        g.text(font, level, end - font.width(level), y + 12, GOLD, true);

        int hp = Math.round(minecraft.player.getHealth() / Math.max(1F, minecraft.player.getMaxHealth()) * stats.mhp());
        int bars = x + size + 8;
        int step = Math.max(18, (size - 12) / 2);
        gauge(g, bars, faceY, end, "HP", hp, stats.mhp(), 0xFFCF625C);
        gauge(g, bars, faceY + step, end, "MP", stats.mp(), stats.mmp(), 0xFF67A8DD);
        gauge(g, bars, faceY + step * 2, end, "EXP", stats.exp(), stats.next(), 0xFFCBAB6E);

        int line = faceY + size + 8;
        g.fill(x, line, end, line + 1, RULE);
        String[] names = {"ATK", "DEF", "MAT", "MDF", "AGI", "LUK"};
        int[] values = profile == null ? new int[]{stats.atk(), stats.def()} :
                new int[]{stats.atk(), stats.def(), profile.mat(), profile.mdf(), profile.agi(), profile.luk()};
        int stride = (y + h - 42 - line) / 3;
        for (int i = 0; i < values.length; i++) {
            int left = (i % 2 == 0) ? x : x + range / 2 + 11;
            int right = (i % 2 == 0) ? x + range / 2 - 11 : end;
            int ty = line + 8 + stride * (i / 2);
            String number = Integer.toString(values[i]);
            g.text(font, names[i], left, ty, BLUE, false);
            g.text(font, number, right - font.width(number), ty, PAPER, true);
        }
        int base = y + h - 39;
        g.fill(x, base - 5, end, base - 4, RULE);
        String oath = profile == null || profile.oath().isBlank() ? "—" : profile.oath();
        String pledge = Component.translatable("screen.bs2mc.covenant").getString() + "  " + oath;
        if (requested != 0 || denied) pledge = denied ? Component.translatable("screen.bs2mc.busy").getString() : "…";
        g.text(font, fit(font, pledge, range), x, base + 2, BLUE, false);
        if (profile != null) g.text(font, "SEN  " + profile.sen(), x, base + 19, PAPER, true);
        var souls = Component.translatable("hud.bs2mc.hero_souls", stats.souls());
        g.text(font, souls, end - font.width(souls), base + 19, GOLD, true);
    }

    private void gauge(GuiGraphicsExtractor g, int x, int y, int end, String label, int now, int max, int color) {
        String value = max >= 0 ? now + " / " + max : Integer.toString(now);
        if (font.width(label) + font.width(value) + 4 > end - x) value = value.replace(" ", "");
        if (font.width(label) + font.width(value) + 4 > end - x) value = Integer.toString(now);
        g.text(font, label, x, y, BLUE, false);
        g.text(font, value, end - font.width(value), y, PAPER, true);
        g.fill(x, y + 11, end, y + 14, 0xFF0D1319);
        int width = max > 0 ? Math.clamp(Math.round((end - x) * ((float) now / max)), 0, end - x)
                : max == 0 ? 0 : end - x;
        if (width > 0) g.fillGradient(x, y + 11, x + width, y + 14, color, 0xFF000000 | ((color & 0xFEFEFE) >> 1));
    }
}
