package dev.bs2mc.client;

import com.mojang.blaze3d.platform.InputConstants;
import dev.bs2mc.net.MenuPayload;
import dev.bs2mc.net.MenuPickPayload;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import net.neoforged.neoforge.common.NeoForge;
import org.lwjgl.glfw.GLFW;

/**
 * A list menu from the server (dev.bs2mc.rpg.Menus): the game's shop, the hero's menu (B). Arrows / mouse to choose,
 * Enter / click to pick (the list stays: the server sends it again as it changes), Esc to close. Under the list: the
 * line about the one chosen.
 */
public class MenuScreen extends Screen {
    public static final KeyMapping KEY = new KeyMapping("key.bs2mc.hero", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_B, EvadeKey.CATEGORY);
    /** The hero's skills (dev.bs2mc.rpg.Skills): V. */
    public static final KeyMapping SKILLS = new KeyMapping("key.bs2mc.skills", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_V, EvadeKey.CATEGORY);
    private static final int ROW = 12, PAD = 8;
    private MenuPayload menu;
    private int selected = -1, top, listTop = -1, visible;

    public MenuScreen(MenuPayload menu) {
        super(Component.literal("BS2 menu"));
        show(menu);
    }

    public MenuPayload displayed() { return menu; }

    private void show(MenuPayload m) {
        this.menu = m;
        if (selected < 0 || selected >= m.entries().size() || m.entries().get(selected).header()) {
            selected = -1;
            for (int k = 0; k < m.entries().size() && selected < 0; k++) if (!m.entries().get(k).header()) selected = k;
        }
    }

    /** Hooked up from Bs2McClient. */
    public static void register(IEventBus modEventBus) {
        MenuPayload.receiver = p -> Minecraft.getInstance().execute(() -> {
            Minecraft mc = Minecraft.getInstance();
            if (p.entries().isEmpty()) {
                if (mc.screen instanceof MenuScreen s && (p.kind().equals("close") || s.menu.window().equals(p.window())))
                    mc.setScreen(null);
            } else if (mc.screen instanceof MenuScreen s && s.menu.window().equals(p.window())) s.show(p);
            else mc.setScreen(new MenuScreen(p));
        });
        modEventBus.addListener((RegisterKeyMappingsEvent event) -> { event.register(KEY); event.register(SKILLS); });
        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post e) -> {
            Minecraft mc = Minecraft.getInstance();
            while (KEY.consumeClick())
                if (mc.player != null && mc.screen == null) ClientPacketDistributor.sendToServer(new MenuPickPayload("hero", -2));
            while (SKILLS.consumeClick())
                if (mc.player != null && mc.screen == null) ClientPacketDistributor.sendToServer(new MenuPickPayload("skills", -2));
        });
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float a) {
        g.fill(0, 0, width, height, 0x80000000);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float a) {
        var entries = menu.entries();
        int w = Math.min(width - 20, 380);
        visible = Math.max(3, (height - 110) / ROW);
        int x = (width - w) / 2, y = 14;
        int h = PAD * 2 + 14 + Math.min(visible, entries.size()) * ROW + (menu.footer().isEmpty() ? 0 : ROW + 2);
        g.fill(x, y, x + w, y + h, 0xE0101018);
        g.fill(x, y, x + w, y + 1, 0xFF8C7A5A);
        g.fill(x, y + h - 1, x + w, y + h, 0xFF8C7A5A);
        g.centeredText(font, Component.literal(menu.title()), x + w / 2, y + PAD, 0xFFE0C890);
        if (selected >= 0 && selected < top) top = selected;
        if (selected >= top + visible) top = selected - visible + 1;
        listTop = y + PAD + 14;
        for (int k = top; k < Math.min(entries.size(), top + visible); k++) {
            MenuPayload.Entry e = entries.get(k);
            int ry = listTop + (k - top) * ROW;
            if (e.header()) {
                g.text(font, Component.literal(e.name()), x + PAD, ry, 0xFFC8A860, true);
                continue;
            }
            if (k == selected) g.fill(x + PAD - 2, ry - 2, x + w - PAD + 2, ry + ROW - 2, 0x60C8B070);
            int color = e.enabled() ? 0xFFF0E8D8 : 0xFF808080;
            g.text(font, Component.literal(font.plainSubstrByWidth(e.name(), w - PAD * 3 - 70)), x + PAD + 8, ry, color, true);
            if (!e.right().isEmpty()) g.text(font, Component.literal(e.right()), x + w - PAD - font.width(e.right()), ry, color, true);
        }
        if (!menu.footer().isEmpty())
            g.text(font, Component.literal(menu.footer()), x + PAD, y + h - PAD - font.lineHeight + 1, 0xFFB8D8F0, true);
        // the one chosen: what it is
        if (selected >= 0 && !entries.get(selected).about().isEmpty()) {
            var lines = font.split(Component.literal(entries.get(selected).about()), w - PAD * 2);
            int dy = y + h + 4, dh = PAD * 2 + Math.min(4, lines.size()) * (font.lineHeight + 1);
            g.fill(x, dy, x + w, dy + dh, 0xE0101018);
            for (int k = 0; k < Math.min(4, lines.size()); k++)
                g.text(font, lines.get(k), x + PAD, dy + PAD + k * (font.lineHeight + 1), 0xFFD8D0C0, true);
        }
    }

    private void move(int d) {
        var entries = menu.entries();
        int n = entries.size(), k = selected;
        for (int i = 0; i < n; i++) {
            k = (k + d + n) % n;
            if (!entries.get(k).header()) { selected = k; return; }
        }
    }

    @Override
    public boolean keyPressed(KeyEvent e) {
        if (e.isUp()) { move(-1); return true; }
        if (e.isDown()) { move(1); return true; }
        if (e.isSelection() || TalkKey.KEY.matches(e)) { pick(selected); return true; }
        if (e.isEscape() || (KEY.matches(e) && menu.window().equals("hero")) || (SKILLS.matches(e) && menu.kind().equals("skills"))) { close(); return true; }
        return super.keyPressed(e);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent e, boolean doubleClick) {
        // A bound side button activates the highlighted row, wherever the pointer last rested.
        if (e.button() != 0 && TalkKey.KEY.matchesMouse(e)) { pick(selected); return true; }
        if (e.button() != 0 || listTop < 0) return false;
        int k = top + (int) Math.floor((e.y() - listTop + 2) / ROW);
        if (k < 0 || k >= menu.entries().size() || k >= top + visible || menu.entries().get(k).header()) return false;
        if (k == selected) pick(k); else selected = k;
        return true;
    }

    @Override
    public boolean shouldCloseOnEsc() {
        return false;
    }

    private void pick(int k) {
        if (k < 0 || !menu.entries().get(k).enabled()) return;
        ClientPacketDistributor.sendToServer(new MenuPickPayload(menu.kind(), k));
    }

    private void close() {
        ClientPacketDistributor.sendToServer(new MenuPickPayload(menu.kind(), -1));
        onClose();
    }
}
