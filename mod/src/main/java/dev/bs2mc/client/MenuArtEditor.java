package dev.bs2mc.client;

import static dev.bs2mc.client.MenuSkin.*;

import dev.bs2mc.net.MenuPayload;
import dev.bs2mc.net.MenuPickPayload;
import dev.bs2mc.net.SkillOrderPayload;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import org.lwjgl.glfw.GLFW;

/** The edit page of the skill menu. No gesture here casts a skill or touches the live ring. */
final class MenuArtEditor {
    private static final String[] BUTTONS = {"save", "auto", "clear", "undo", "cancel"};
    private record Hit(int row, int slot, HudLayout.Box bounds) {}
    private final MenuPayload menu;
    private final MenuArtOrder order;
    private final MenuDetails details = new MenuDetails();
    private final List<Hit> hits = new ArrayList<>();
    private MenuDrag drag;
    private int selected, first, keyButton = -1, lastFocus = -1;
    private int cx, cy, radius;
    private HudLayout.Box list;
    private boolean pointer, sent;

    MenuArtEditor(MenuPayload menu) {
        this.menu = menu;
        order = new MenuArtOrder(menu.entries());
        selected = order.available.isEmpty() ? -1 : order.available.getFirst();
    }

    private static String text(String key, Object... args) {
        return Component.translatable("screen.bs2mc.ring_" + key, args).getString();
    }

    private Hit hit(double x, double y) {
        for (var hit : hits) if (hit.bounds.contains(x, y)) return hit;
        return null;
    }

    private boolean inside(double x, double y) {
        return (x - cx)*(x - cx) + (y - cy)*(y - cy) <= radius*radius;
    }

    void reset() {
        drag = null;
        pointer = false;
        hits.clear();
    }

    void draw(GuiGraphicsExtractor g, Font font, int width, int height, int mx, int my) {
        int w = Math.min(484, width - 18), h = Math.min(264, height - 12);
        int x = (width - w)/2, y = (height - h)/2, top = y + 28, body = h - 65;
        int split = x + Math.min(176, w * 2/5);
        cx = (x + split + 5)/2;
        cy = top + body/2;
        radius = Math.min(58, Math.min(split - cx - 14, body/2 - 14));
        boolean moving = drag != null && drag.moving();
        if (moving) { mx = drag.x(); my = drag.y(); }
        var over = pointer || moving ? hit(mx, my) : null;
        int focus = over != null && over.row >= 0 ? over.row : selected;
        if (drag != null) focus = drag.row;
        else if (pointer && lastFocus >= 0 && details.contains(mx, my)) focus = lastFocus;
        lastFocus = focus;
        hits.clear();
        panel(g, x, y, w, h);
        g.text(font, text("title"), x + 12, y + 10, GOLD, true);
        String hint = text(moving ? "drag" : "hint");
        if (font.width(hint) + font.width(text("title")) > w - 40) hint = text(moving ? "short_drag" : "short");
        g.text(font, hint, x+w-12-font.width(hint), y + 10, BLUE, true);
        g.fill(x+9, top-4, x+w-9, top-3, RULE);
        g.fill(split, top, split+1, top+body, RULE);
        ring(g, font, focus, moving && inside(mx, my));
        int left = split + 6, room = x+w-left-8;
        int step = body >= 155 ? 26 : 21;
        int visible = Math.max(1, (body*3/5)/step);
        int size = order.available.size();
        int at = order.available.indexOf(selected);
        first = Math.clamp(first, Math.max(0, at-visible+1), Math.max(0, Math.min(at, size-visible)));
        list = new HudLayout.Box(left, top, room, visible * step);
        if (size == 0) g.centeredText(font, menu.entries().getLast().name(), left + room/2, top+15, DIM);
        for (int i = first; i < Math.min(size, first + visible); i++) {
            int row = order.available.get(i), py = top + (i-first)*step;
            var entry = menu.entries().get(row);
            hits.add(new Hit(row, -1, new HudLayout.Box(left, py, room-4, step-1)));
            row(g, left, py, room-4, step-1, focus == row && keyButton < 0);
            int slot = order.rows().indexOf(row);
            int pad = MenuScreen.icon(g, entry.icon(), left + 4, py+2, step-5);
            int ty = py + (step-10)/2;
            g.text(font, fit(font, entry.name(), room-34-pad), left + pad + 5, ty, slot < 0 ? DIM : PAPER, true);
            g.centeredText(font, slot < 0 ? "—" : "" + (slot+1), left + room-16, ty, slot < 0 ? DIM : GOLD);
        }
        if (moving && drag.slot >= 0 && list.contains(mx, my))
            g.fill(left, top, left+room, top+list.height(), 0x407AB5D0);
        scrollbar(g, left+room-2, top, list.height(), first, visible, size);
        int infoY = top + list.height() + 2;
        g.fill(left, infoY, left + room, infoY+1, RULE);
        if (focus >= 0) details.draw(g, font, menu.entries().get(focus), left, infoY + 1,
                room, body - list.height() - 3, body >= 155 && room >= 200, false, true);
        // In Russian the longer Save and Undo labels can borrow space from Auto on a 320-wide GUI.
        int even = (w-16)/BUTTONS.length, by = y+h-30, bx = x+8;
        int space = w-16;
        boolean compact = false;
        for (String button : BUTTONS) {
            int minimum = font.width(text(button)) + 5;
            compact |= minimum > even;
            space -= minimum;
        }
        for (int i = 0; i < BUTTONS.length; i++) {
            String label = text(BUTTONS[i]);
            int bw = compact && space >= 0 ? font.width(label) + 5 + space / BUTTONS.length : even;
            boolean highlight = pointer && over != null ? over.row == -1-i : keyButton == i;
            hits.add(new Hit(-1-i, -1, new HudLayout.Box(bx, by, bw-1, 21)));
            row(g, bx, by, bw-1, 21, highlight && enabled(i));
            if (i == 4 && font.width(label + "  Esc") < bw-6) label += "  Esc";
            if (i == 3 && font.width(label + "  Ctrl+Z") < bw-6) label += "  Ctrl+Z";
            g.centeredText(font, fit(font, label, bw-4), bx+bw/2, by+6, !enabled(i) ? DIM : i==0 ? GOLD : PAPER);
            bx += bw;
        }
        if (moving) {
            g.fill(mx-10, my-10, mx+10, my+10, 0xEA101519);
            MenuScreen.icon(g, drag.item.icon(), mx-9, my-9, 18);
        }
    }

    private void ring(GuiGraphicsExtractor g, Font font, int focus, boolean drop) {
        QuickSkillHud.dial(g, cx, cy, radius);
        int size = order.rows().size(), page = Math.max(0, order.rows().indexOf(focus))/QuickSkillHud.PER_PAGE;
        int start = page * QuickSkillHud.PER_PAGE, n = Math.min(QuickSkillHud.PER_PAGE, size-start);
        int r = radius < 42 ? 9 : 11;
        for (int i = 0; i < n; i++) {
            double a = 2*Math.PI*i/n;
            int x = cx + (int)Math.round(Math.sin(a)*radius);
            int y = cy - (int)Math.round(Math.cos(a)*radius);
            int slot = start+i, row = order.rows().get(slot);
            hits.add(new Hit(row, slot, new HudLayout.Box(x-r, y-r, 2*r, 2*r)));
            boolean target = drag != null && drag.moving() && hits.getLast().bounds.contains(drag.x(), drag.y());
            g.fill(x-r, y-r, x+r, y+r, target ? BLUE : row == focus ? GOLD : BRASS);
            g.fill(x-r+1, y-r+1, x+r-1, y+r-1, row == focus ? 0xFF354D5B : 0xFF131A20);
            MenuScreen.icon(g, menu.entries().get(row).icon(), x-r+2, y-r+2, 2*r-4);
            String number = Integer.toString(slot+1);
            g.fill(x-r+1, y+r-10, x-r+2+font.width(number), y+r-1, 0xD9141A20);
            g.text(font, number, x-r+2, y+r-9, PAPER, false);
        }
        String count = size + " / " + order.available.size();
        String label = drop && !order.rows().contains(focus) ? text("add") : order.automatic() ? text("auto") : "";
        g.centeredText(font, count, cx, cy-(label.isEmpty() ? 4 : 11), GOLD);
        if (!label.isEmpty()) g.centeredText(font, fit(font, label, 2*radius-29), cx, cy+2, BLUE);
    }

    private boolean enabled(int button) {
        return switch (button) {
            case 0 -> order.automatic() || !order.rows().isEmpty();
            case 2 -> !order.rows().isEmpty();
            case 3 -> order.canUndo();
            default -> true;
        };
    }

    private void press(int button) {
        if (sent || !enabled(button)) return;
        // Inspecting a loadout must not turn automatic selection into a fixed list or lose the active art.
        if (button == 0 && !order.changed()) button = 4;
        switch (button) {
            case 0 -> {
                sent = true;
                if (order.automatic()) ClientPacketDistributor.sendToServer(new MenuPickPayload(menu.kind(), 1));
                else ClientPacketDistributor.sendToServer(new SkillOrderPayload(menu.kind(), order.rows()));
            }
            case 1 -> order.all();
            case 2 -> order.clear();
            case 3 -> order.undo();
            case 4 -> {
                sent = true;
                ClientPacketDistributor.sendToServer(new MenuPickPayload("skills", -2));
            }
        }
    }

    void mouseMoved() { pointer = true; keyButton = -1; }

    private void focusLastRow() {
        if (pointer && lastFocus >= 0) selected = lastFocus;
        pointer = false;
    }

    private void confirm() {
        if (keyButton >= 0) press(keyButton);
        else order.toggle(selected);
    }

    boolean click(MouseButtonEvent e) {
        if (sent) return true;
        var hit = hit(e.x(), e.y());
        if (e.button() > 1 && drag == null) {
            if (MenuScreen.SKILLS.matchesMouse(e)) press(4);
            else if (TalkKey.KEY.matchesMouse(e)) {
                focusLastRow();
                confirm();
            }
        } else if (e.button() == 1) {
            if (drag != null) drag = null;
            else if (hit == null) press(4);
            else if (order.rows().contains(hit.row)) order.toggle(hit.row);
        } else if (e.button() == 0 && hit != null && drag == null) {
            mouseMoved();
            if (hit.row < 0) press(-1-hit.row);
            else {
                selected = hit.row;
                drag = new MenuDrag(e.x(), e.y(), hit.row, hit.slot, menu.entries().get(hit.row), false);
            }
        }
        return true;
    }

    boolean move(MouseButtonEvent e, boolean release) {
        if (drag == null || e.button() != 0) return false;
        drag.move(e.x(), e.y());
        if (!release) return true;
        var end = hit(e.x(), e.y());
        if (!drag.moving()) {
            if (end != null && end.row == drag.row && drag.slot < 0) order.toggle(drag.row);
        } else if (end != null && end.slot >= 0) order.place(drag.row, end.slot);
        else if (drag.slot >= 0 && list.contains(e.x(), e.y())) order.toggle(drag.row);
        else if (drag.slot < 0 && inside(e.x(), e.y())) order.place(drag.row, order.rows().size());
        drag = null;
        return true;
    }

    private void select(int step) {
        var arts = order.available;
        if (!arts.isEmpty()) selected = arts.get(Math.floorMod(arts.indexOf(selected)+step, arts.size()));
        keyButton = -1;
        pointer = false;
    }

    boolean scroll(double x, double y, double dy) {
        if (drag != null || dy == 0 || sent) return true;
        int step = dy > 0 ? -1 : 1;
        var hit = hit(x, y);
        if (hit != null && hit.row > 0 && Minecraft.getInstance().hasShiftDown()) order.move(hit.row, step);
        else if (!details.contains(x, y) || !details.scroll(step)) select(step);
        return true;
    }

    boolean key(KeyEvent e) {
        if (sent) return true;
        if (drag != null) { if (e.isEscape()) drag = null; return true; }
        focusLastRow();
        var direction = MenuDirection.from(e);
        if (e.isEscape() || MenuScreen.SKILLS.matches(e)) press(4);
        else if (e.hasControlDownWithQuirk() && e.key() == GLFW.GLFW_KEY_Z) press(3);
        else if (e.hasControlDownWithQuirk() && e.key() == GLFW.GLFW_KEY_S) press(0);
        else if (e.key() == GLFW.GLFW_KEY_TAB) {
            int from = keyButton < 0 && e.hasShiftDown() ? 0 : keyButton;
            keyButton = Math.floorMod(from + (e.hasShiftDown() ? -1 : 1), BUTTONS.length);
        }
        else if (direction == MenuDirection.UP || direction == MenuDirection.DOWN) select(direction.step);
        else if (direction != MenuDirection.NONE) {
            if (keyButton < 0) order.move(selected, direction.step);
            else keyButton = Math.floorMod(keyButton + direction.step, BUTTONS.length);
        } else if (e.isSelection() || TalkKey.KEY.matches(e)) confirm();
        return true;
    }
}
