package dev.bs2mc.client;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

/** The preview and in-world layers use the same anchors. Store offsets in thousandths of the viewport. */
public final class HudLayout extends Screen {
    enum Group { HEALTH, BAR, STATUS, RING, ART, WARNING }
    private record Box(int x, int y, int width, int height) {}
    private record Setting(int dx, int dy, int percent) {
        static final Setting DEFAULT = new Setting(0, 0, 100);
    }

    private final Setting[] draft = new Setting[Group.values().length];
    private int menuScale = Bs2ClientConfig.MENU_SCALE.get();
    private int drag = -1;
    private double grabX, grabY;

    HudLayout() {
        super(Component.translatable("key.bs2mc.layout"));
        for (Group group : Group.values()) draft[group.ordinal()] = current(group);
    }

    private static Setting current(Group group) {
        var config = Bs2ClientConfig.HUD.get(group.ordinal());
        return new Setting(config.x().get(), config.y().get(), config.scale().get());
    }

    static int ringY(int w, int h, int r) {
        return Math.max(r+14, Math.min(h/2, h-43-StatesHud.lift(w)-r-17));
    }

    private static Box base(Group group, int w, int h) {
        int r = Math.clamp(w / 8, 41, 58);
        return switch (group) {
            case HEALTH -> new Box(4, h - 43 - StatesHud.lift(w), 124, 37);
            case BAR -> new Box(w / 2 - 92, h - 26, 206, 26);
            case STATUS -> new Box(4, 4, 102, 24);
            case RING -> new Box(Math.max(0, w / 2 - 2*r - 58), ringY(w, h, r) - r - 14, 2*r + 28, 2*r + 28);
            case WARNING -> new Box(w / 2 - 21, h / 2 + ThreatHud.TOP, 42, 19);
            case ART -> new Box(w / 2 - 48, h / 2 - 8, 32, 26);
        };
    }

    private static Box actual(Box b, Setting s, int w, int h) {
        int bw = Math.round(b.width * s.percent / 100F), bh = Math.round(b.height * s.percent / 100F);
        return new Box(Math.clamp(b.x + Math.round(w * s.dx / 1000F), 0, Math.max(0, w-bw)),
                Math.clamp(b.y + Math.round(h * s.dy / 1000F), 0, Math.max(0, h-bh)), bw, bh);
    }

    static void push(GuiGraphicsExtractor g, Group group) {
        var setting = current(group);
        var b = base(group, g.guiWidth(), g.guiHeight());
        var at = actual(b, setting, g.guiWidth(), g.guiHeight());
        var pose = g.pose();
        pose.pushMatrix();
        pose.translate(at.x, at.y);
        pose.scale(setting.percent / 100F, setting.percent / 100F);
        pose.translate(-b.x, -b.y);
    }

    private Box box(int i) {
        return actual(base(Group.values()[i], width, height), draft[i], width, height);
    }

    private int find(double x, double y) {
        for (int i = draft.length-1; i >= 0; i--) {
            var b = box(i);
            if (x >= b.x && x < b.x+b.width && y >= b.y && y < b.y+b.height) return i;
        }
        return -1;
    }

    @Override public void extractRenderState(GuiGraphicsExtractor g, int x, int y, float partial) {
        g.fill(0, 0, width, height, 0x9109050b);
        int over = find(x, y);
        for (int i = 0; i < draft.length; i++) {
            var b = box(i);
            int color = i == over || drag == i ? 0xffefc982 : 0xffac9980;
            g.fill(b.x, b.y, b.x+b.width, b.y+b.height, color);
            g.fill(b.x+1, b.y+1, b.x+b.width-1, b.y+b.height-1, 0xff1c151b);
            String name = Component.translatable("hud.bs2mc.layout." + i).getString();
            if (b.width > font.width(name) + 35) name += " " + draft[i].percent + "%";
            g.centeredText(font, font.plainSubstrByWidth(name, b.width-3), b.x+b.width/2, b.y+b.height/2-4, color);
        }
        g.centeredText(font, "+", width/2, height/2-4, 0xffeee6da);
        g.centeredText(font, Component.translatable("hud.bs2mc.layout.menu", menuScale), width/2, 8, 0xffefc982);
        int top = 36;
        int left = width / 2 + 22;
        for (var line : font.split(Component.translatable("hud.bs2mc.layout.help"), width - left - 12)) {
            g.text(font, line, left, top, 0xfff5e1bf, true);
            top += 11;
        }
    }

    @Override public boolean mouseClicked(MouseButtonEvent e, boolean twice) {
        int i = find(e.x(), e.y());
        if (i < 0) return false;
        if (e.button() == 1) draft[i] = Setting.DEFAULT;
        if (e.button() == 0) {
            drag = i;
            grabX = e.x()-box(i).x;
            grabY = e.y()-box(i).y;
        }
        return true;
    }

    @Override public boolean mouseDragged(MouseButtonEvent e, double dx, double dy) {
        if (drag < 0) return false;
        var b = base(Group.values()[drag], width, height);
        draft[drag] = new Setting(Math.clamp(Math.round((e.x()-grabX-b.x)*1000/width), -1000, 1000),
                Math.clamp(Math.round((e.y()-grabY-b.y)*1000/height), -1000, 1000), draft[drag].percent);
        return true;
    }

    @Override public boolean mouseReleased(MouseButtonEvent e) { drag = -1; return true; }

    @Override public boolean mouseScrolled(double x, double y, double dx, double dy) {
        int i = find(x, y);
        if (i < 0) return false;
        var s = draft[i];
        draft[i] = new Setting(s.dx, s.dy, Math.clamp(s.percent + 5*(int)Math.signum(dy), 70, 140));
        return true;
    }

    @Override public boolean keyPressed(KeyEvent e) {
        if (e.key() == GLFW.GLFW_KEY_MINUS || e.key() == GLFW.GLFW_KEY_KP_SUBTRACT
                || e.key() == GLFW.GLFW_KEY_EQUAL || e.key() == GLFW.GLFW_KEY_KP_ADD) {
            boolean smaller = e.key() == GLFW.GLFW_KEY_MINUS || e.key() == GLFW.GLFW_KEY_KP_SUBTRACT;
            menuScale = Math.clamp(menuScale + (smaller ? -5 : 5), 70, 140);
            return true;
        }
        if (e.key() != GLFW.GLFW_KEY_ENTER && e.key() != GLFW.GLFW_KEY_KP_ENTER) return super.keyPressed(e);
        for (int i = 0; i < draft.length; i++) {
            var c = Bs2ClientConfig.HUD.get(i);
            c.x().set(draft[i].dx);
            c.y().set(draft[i].dy);
            c.scale().set(draft[i].percent);
        }
        Bs2ClientConfig.MENU_SCALE.set(menuScale);
        Bs2ClientConfig.SPEC.save();
        onClose();
        return true;
    }
}
