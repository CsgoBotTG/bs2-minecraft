package dev.bs2mc.client;

import static dev.bs2mc.client.MenuSkin.*;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

/** The preview and in-world layers use the same anchors. Store offsets in thousandths of the viewport. */
public final class HudLayout extends Screen {
    enum Group { HEALTH, BAR, STATUS, RING, ART, WARNING }
    record Box(int x, int y, int width, int height) {
        int right() { return x + width; }
        int bottom() { return y + height; }

        boolean contains(double mx, double my) {
            return mx >= x && mx < right() && my >= y && my < bottom();
        }

        boolean overlaps(Box other) {
            return x < other.right() && other.x < right() && y < other.bottom() && other.y < bottom();
        }
    }

    record Setting(int dx, int dy, int percent) {
        static final Setting DEFAULT = new Setting(0, 0, 100);
    }

    private final Setting[] draft = new Setting[Group.values().length];
    private int menuScale = Bs2ClientConfig.MENU_SCALE.get();
    private int drag = -1, selected;
    private static final Group[] GROUPS = Group.values();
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

    static Box base(Group group, int w, int h) {
        // Keep three status rows above the ring on a short screen. Its right edge also clears
        // the compact skill preview when the editor displays both at the same time.
        int room = h - 43 - StatesHud.lift(w) - 3 - 56;
        int r = Math.clamp(Math.min(w / 8, Math.min(room / 2, h / 2 - 56) - 14), 41, 58);
        return switch (group) {
            case HEALTH -> new Box(4, h - 43 - StatesHud.lift(w), 124, 37);
            case BAR -> new Box(w / 2 - 92, h - 26, 206, 26);
            case STATUS -> StatesHud.statusBox(w, h);
            case RING -> new Box(Math.max(0, w / 2 - 2*r - 78), ringY(w, h, r) - r - 14, 2*r + 28, 2*r + 28);
            case WARNING -> new Box(w / 2 - 21, h / 2 + ThreatHud.TOP, 42, 19);
            case ART -> new Box(w / 2 - 48, h / 2 - 8, 32, 26);
        };
    }

    static Box actual(Box b, Setting s, int w, int h) {
        int bw = Math.round(b.width * s.percent / 100F), bh = Math.round(b.height * s.percent / 100F);
        return new Box(Math.clamp(b.x + Math.round(w * s.dx / 1000F), 0, Math.max(0, w-bw)),
                Math.clamp(b.y + Math.round(h * s.dy / 1000F), 0, Math.max(0, h-bh)), bw, bh);
    }

    /** Grow toward the closest edge, away from the crosshair and incoming strike warnings. */
    static Box skillLabel(Box at, int textWidth, int width, int height) {
        int w = textWidth + 6, h = 13;
        int left = at.x() + at.width()/2 < width/2 ? at.x() + at.width() - w : at.x();
        int top = at.y() < h+3 ? at.y() + at.height() + 2 : at.y() - h - 2;
        return new Box(Math.clamp(left, 1, width-w-1), Math.clamp(top, 1, height-h-1), w, h);
    }

    /** The selected shortcut follows the nine slots, excluding the offhand at the right. */
    static Box barLabel(Box bar, Box hero, int labelWidth, int labelHeight, int width, int height) {
        int center = bar.x + Math.round(92F * bar.width / 206);
        int top = bar.y - labelHeight - 2;
        if (top < 1) top = bar.bottom() + 2;
        int left = 2, right = width - 2;
        if (top < hero.bottom() && top + labelHeight > hero.y) {
            // A raised health panel occupies most of the usual label position at GUI width 320.
            if (hero.x > width - hero.right()) right = hero.x - 2;
            else left = hero.right() + 2;
            int other = top < bar.y ? bar.bottom() + 2 : bar.y - labelHeight - 2;
            if (right - left < labelWidth && other >= 1 && other + labelHeight < height
                    && (other >= hero.bottom() || other + labelHeight <= hero.y)) {
                top = other;
                left = 2;
                right = width - 2;
            }
        }
        int w = Math.min(labelWidth, right - left);
        return new Box(Math.clamp(center - w / 2, left, right - w), top, w, labelHeight);
    }

    static Box position(Group group, int width, int height) {
        return actual(base(group, width, height), current(group), width, height);
    }

    static void push(GuiGraphicsExtractor g, Group group) {
        push(g, group, current(group));
    }

    private static void push(GuiGraphicsExtractor g, Group group, Setting setting) {
        var b = base(group, g.guiWidth(), g.guiHeight());
        var at = actual(b, setting, g.guiWidth(), g.guiHeight());
        var pose = g.pose();
        pose.pushMatrix();
        pose.translate(at.x, at.y);
        pose.scale(setting.percent / 100F, setting.percent / 100F);
        pose.translate(-b.x, -b.y);
    }

    private Box box(int i) {
        return actual(base(GROUPS[i], width, height), draft[i], width, height);
    }

    private int find(double x, double y) {
        if (box(selected).contains(x, y)) return selected;
        for (int i = draft.length-1; i >= 0; i--) if (box(i).contains(x, y)) return i;
        return -1;
    }

    private void preview(GuiGraphicsExtractor g, int i, boolean over) {
        var group = GROUPS[i];
        var b = box(i);
        boolean active = selected == i;
        if (active || over) {
            int color = active ? GOLD : BLUE;
            g.fill(b.x, b.y, b.x + b.width, b.y + b.height, 0x403B6374);
            for (int x : new int[]{b.x - 1, b.x + b.width - 4}) {
                g.fill(x, b.y - 1, x + 5, b.y, color);
                g.fill(x, b.y + b.height, x + 5, b.y + b.height + 1, color);
            }
            for (int x : new int[]{b.x - 1, b.x + b.width}) {
                g.fill(x, b.y, x + 1, b.y + 4, color);
                g.fill(x, b.y + b.height - 4, x + 1, b.y + b.height, color);
            }
        }
        push(g, group, draft[i]);
        switch (group) {
            case HEALTH -> StatesHud.hero(g, minecraft);
            case BAR -> StatesHud.hotbar(g, minecraft);
            case STATUS -> StatesHud.status(g, minecraft, true);
            case RING, ART -> QuickSkillHud.layoutPreview(g, group == Group.RING);
            case WARNING -> ThreatHud.preview(g);
        }
        g.pose().popMatrix();
    }

    private Box controls() {
        var occupied = new Box[draft.length];
        for (int i = 0; i < occupied.length; i++) occupied[i] = box(i);
        return controls(width, height, occupied);
    }

    /** Prefer the usual top-right corner, but do not bury a relocated panel or its reset target. */
    static Box controls(int width, int height, Box[] occupied) {
        int w = width < 410 ? 126 : 174;
        Box best = null;
        int covered = Integer.MAX_VALUE;
        for (int y : new int[]{7, height - 155}) for (int x : new int[]{width - w - 7, 7}) {
            int area = 0;
            for (Box b : occupied) {
                int dx = Math.min(x + w, b.x + b.width) - Math.max(x, b.x);
                int dy = Math.min(y + 148, b.y + b.height) - Math.max(y, b.y);
                if (dx > 0 && dy > 0) area += dx * dy;
            }
            if (area < covered) {
                best = new Box(x, y, w, 148);
                if (area == 0) return best;
                covered = area;
            }
        }
        return best;
    }

    private int button(double x, double y) {
        Box b = controls();
        x -= b.x;
        y -= b.y;
        if (x < 7 || x >= b.width - 7) return -1;
        if (y >= 119 && y < 139) return x < b.width / 2 ? 6 : 7;
        if (y < 8 || y >= 71) return -1;
        int line = (int) (y - 8) / 21;
        if (x < 26) return line * 2;
        if (x >= b.width - 26) return line * 2 + 1;
        return -1;
    }

    private void drawControls(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        var b = controls();
        panel(g, b.x, b.y, b.width, b.height);
        int target = button(mouseX, mouseY), center = b.x + b.width / 2;
        for (int line = 0; line < 3; line++) {
            int y = b.y + 8 + line * 21;
            var text = switch (line) {
                case 0 -> Component.translatable("hud.bs2mc.layout." + selected);
                case 1 -> Component.translatable("hud.bs2mc.layout.scale", draft[selected].percent);
                default -> Component.translatable("hud.bs2mc.layout.menu", menuScale);
            };
            g.centeredText(font, fit(font, text.getString(), b.width - 54), center, y + 5, line == 0 ? GOLD : PAPER);
            for (int side = 0; side < 2; side++) {
                int x = side == 0 ? b.x + 7 : b.x + b.width - 26;
                row(g, x, y, 19, 19, line*2 + side == target);
                String sign = line == 0 ? (side == 0 ? "←" : "→") : (side == 0 ? "−" : "+");
                g.centeredText(font, sign, x + 9, y + 5, BLUE);
            }
        }
        g.fill(b.x + 10, b.y + 74, b.x + b.width - 10, b.y + 75, RULE);
        int ty = b.y + 80;
        for (var line : font.split(Component.translatable("hud.bs2mc.layout.help"), b.width - 14)) {
            g.centeredText(font, line, center, ty, BLUE);
            ty += 12;
        }
        for (int side = 0; side < 2; side++) {
            int x = side == 0 ? b.x + 7 : center + 1;
            int w = b.width / 2 - 8;
            row(g, x, b.y + 119, w, 20, target == side + 6);
            String label = Component.translatable(side == 0 ? "gui.done" : "gui.cancel").getString();
            String hint = side == 0 ? "  ↵" : "  Esc";
            if (font.width(label + hint) < w - 4) label += hint;
            g.centeredText(font, fit(font, label, w - 4), x + w / 2, b.y + 125, side == 0 ? GOLD : PAPER);
        }
    }

    @Override public void extractRenderState(GuiGraphicsExtractor g, int x, int y, float partial) {
        g.fill(0, 0, width, height, 0x7A111A22);
        int over = find(x, y);
        g.centeredText(font, "+", width/2, height/2-4, PAPER);
        // Keep the whole viewport available to the player, including the area behind the controls.
        if (drag < 0 && !(over >= 0 && controls().contains(x, y))) drawControls(g, x, y);
        for (int i = 0; i < draft.length; i++) if (i != selected) preview(g, i, i == over);
        preview(g, selected, true);
    }

    private void select(int step) {
        selected = Math.floorMod(selected + step, draft.length);
    }

    private void resize(int step) {
        var s = draft[selected];
        draft[selected] = new Setting(s.dx, s.dy, Math.clamp(s.percent + 5 * step, 70, 140));
    }

    @Override public boolean mouseClicked(MouseButtonEvent e, boolean twice) {
        int i = find(e.x(), e.y());
        if (i < 0) {
            int action = button(e.x(), e.y());
            if (action < 0 || e.button() != 0) return false;
            int step = action % 2 == 0 ? -1 : 1;
            switch (action / 2) {
                case 0 -> select(step);
                case 1 -> resize(step);
                case 2 -> menuScale = Math.clamp(menuScale + 5 * step, 70, 140);
                case 3 -> { if (action == 6) save(); else onClose(); }
            }
            return true;
        }
        selected = i;
        if (e.button() == 1) draft[i] = Setting.DEFAULT;
        if (e.button() == 0) {
            drag = i;
            grabX = e.x()-box(i).x;
            grabY = e.y()-box(i).y;
        }
        return true;
    }

    static Setting place(Box base, Setting setting, double x, double y, int w, int h) {
        Box scaled = actual(base, setting, w, h);
        double tx = Math.clamp(x, 0, Math.max(0, w - scaled.width));
        double ty = Math.clamp(y, 0, Math.max(0, h - scaled.height));
        return new Setting((int) Math.round((tx - base.x) * 1000 / w), (int) Math.round((ty - base.y) * 1000 / h), setting.percent);
    }

    @Override public boolean mouseDragged(MouseButtonEvent e, double dx, double dy) {
        if (drag < 0) return false;
        draft[drag] = place(base(GROUPS[drag], width, height), draft[drag], e.x()-grabX, e.y()-grabY, width, height);
        return true;
    }

    @Override public boolean mouseReleased(MouseButtonEvent e) { drag = -1; return true; }

    @Override public boolean mouseScrolled(double x, double y, double dx, double dy) {
        int i = find(x, y);
        if (i < 0 || dy == 0) return false;
        selected = i;
        resize((int)Math.signum(dy));
        return true;
    }

    @Override public boolean keyPressed(KeyEvent e) {
        if (e.key() == GLFW.GLFW_KEY_MINUS || e.key() == GLFW.GLFW_KEY_KP_SUBTRACT
                || e.key() == GLFW.GLFW_KEY_EQUAL || e.key() == GLFW.GLFW_KEY_KP_ADD) {
            boolean smaller = e.key() == GLFW.GLFW_KEY_MINUS || e.key() == GLFW.GLFW_KEY_KP_SUBTRACT;
            menuScale = Math.clamp(menuScale + (smaller ? -5 : 5), 70, 140);
        } else if (e.key() == GLFW.GLFW_KEY_TAB) select(minecraft.hasShiftDown() ? -1 : 1);
        else if (e.key() == GLFW.GLFW_KEY_HOME) draft[selected] = Setting.DEFAULT;
        else if (e.isUp() || e.isDown() || e.isLeft() || e.isRight()) {
            int step = minecraft.hasShiftDown() ? 5 : 1;
            var b = box(selected);
            int x = b.x + (e.isLeft() ? -step : e.isRight() ? step : 0);
            int y = b.y + (e.isUp() ? -step : e.isDown() ? step : 0);
            draft[selected] = place(base(GROUPS[selected], width, height), draft[selected], x, y, width, height);
        } else if (e.key() == GLFW.GLFW_KEY_ENTER || e.key() == GLFW.GLFW_KEY_KP_ENTER) save();
        else return super.keyPressed(e);
        return true;
    }

    private void save() {
        for (int i = 0; i < draft.length; i++) {
            var c = Bs2ClientConfig.HUD.get(i);
            c.x().set(draft[i].dx);
            c.y().set(draft[i].dy);
            c.scale().set(draft[i].percent);
        }
        Bs2ClientConfig.MENU_SCALE.set(menuScale);
        Bs2ClientConfig.SPEC.save();
        onClose();
    }
}
