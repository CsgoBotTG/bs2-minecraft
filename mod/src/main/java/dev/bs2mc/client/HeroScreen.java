package dev.bs2mc.client;

import dev.bs2mc.net.HeroPayload;
import dev.bs2mc.net.MenuPickPayload;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;

/** Local pause landing. Inventory mutations always go through a fresh server view. */
public final class HeroScreen extends ScaledMenu {
    private static final String[] LABELS = {"equipment", "inventory", "magic", "skills", "system", "quit"};
    private static final int TEXT = 0xFFE9E6DC, BLUE = 0xFFABC8DD, GOLD = 0xFFE3C38E;
    static final int INVENTORY = 1, MAGIC = 2, SKILLS = 3;
    private int selected, previousX = -1, previousY = -1;
    private long requested;
    int section;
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
    private int panelW() { return Math.min(menuWidth() - 18, 376); }
    private int panelH() { return Math.min(menuHeight() - 16, 202); }
    private int rowY(int i) {
        return (menuHeight() - panelH()) / 2 + 29 + i * rowH() + (i >= 4 ? 10 : 0);
    }
    private int rowH() { return (panelH() - 48) / LABELS.length; }
    private int hit(double mx, double my) {
        int left = (menuWidth() - panelW()) / 2;
        if (mx < left + 6 || mx >= left + panelW() * 2 / 5 - 4) return -1;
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
        else return false;
        return true;
    }

    @Override public void extractBackground(GuiGraphicsExtractor g, int mx, int my, float tick) {
        g.fill(0, 0, width, height, 0x6020252A);
    }

    @Override void drawMenu(GuiGraphicsExtractor g, int mx, int my, float tick) {
        int w = panelW(), h = panelH(), x = (menuWidth() - w) / 2, y = (menuHeight() - h) / 2;
        int split = x + w * 2 / 5;
        if (mx != previousX || my != previousY) {
            previousX = mx;
            previousY = my;
            int hovered = hit(mx, my);
            if (hovered >= 0) selected = hovered;
        }
        g.fill(x, y, x + w, y + h, 0xE212151A);
        g.fill(x, y, x + w, y + 1, GOLD);
        g.fill(x, y + h - 1, x + w, y + h, 0xFF766B55);
        g.fill(split, y + 10, split + 1, y + h - 10, 0x706B828C);
        g.text(font, title, x + 12, y + 10, GOLD, true);
        for (int i = 0; i < LABELS.length; i++) {
            int ry = rowY(i);
            if (i == selected) {
                g.fill(x + 6, ry, split - 5, ry + rowH() - 1, 0xCC364752);
                g.fill(x + 6, ry, x + 8, ry + rowH() - 1, GOLD);
            }
            g.text(font, font.plainSubstrByWidth(label(i).getString(), split - x - 19), x + 12,
                    ry + (rowH() - font.lineHeight) / 2, i == selected ? GOLD : i < 4 ? TEXT : BLUE, false);
        }
        int cx = (split + x + w) / 2;
        int size = Math.min(60, h - 126);
        if (size >= 24) {
            var tex = BattlerTextures.character("$主人公");
            int[] dim = BattlerTextures.size(tex);
            int fw = dim[0] / 3, fh = dim[1] / 4;
            if (fw > 0 && fh > 0) g.blit(RenderPipelines.GUI_TEXTURED, tex, cx - size / 2, y + 9,
                    fw, 0, size, size, fw, fh, dim[0], dim[1]);
        }
        var stats = HeroPayload.shown;
        if (stats == null || minecraft.player == null) return;
        int sy = y + h - 113;
        g.centeredText(font, Component.translatable("hud.bs2mc.hero_level", stats.level()), cx, sy, GOLD);
        int hp = Math.round(minecraft.player.getHealth() / Math.max(1F, minecraft.player.getMaxHealth()) * stats.mhp());
        String[] names = {"HP", "MP", "ATK", "DEF", "EXP"};
        String[] values = {hp + " / " + stats.mhp(), stats.mp() + " / " + stats.mmp(), "" + stats.atk(),
                "" + stats.def(), stats.exp() + (stats.next() > 0 ? " / " + stats.next() : "")};
        for (int i = 0; i < names.length; i++) {
            int ty = sy + 16 + 13 * i;
            g.text(font, names[i], split + 14, ty, BLUE, false);
            g.text(font, values[i], x + w - 14 - font.width(values[i]), ty, TEXT, false);
        }
        g.centeredText(font, Component.translatable("hud.bs2mc.hero_souls", stats.souls()), cx, sy + 84, GOLD);
        if (denied || requested != 0) g.centeredText(font, denied ? Component.translatable("screen.bs2mc.busy")
                : Component.literal("…"), cx, sy + 98, BLUE);
    }
}
