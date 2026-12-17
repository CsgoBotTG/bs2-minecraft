package dev.bs2mc.client;

import dev.bs2mc.net.TravelPayload;
import dev.bs2mc.net.TravelPickPayload;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;

import java.util.List;

/**
 * The bonfires to travel to (the game's Scene_ShortMove): their names on the left, the two lines about the one
 * chosen under them. Movement keys / arrows / mouse to choose, Enter / click to go there (the whole party goes), Esc to stay.
 */
public class TravelScreen extends ScaledMenu {
    private static final int ROW = 13, PAD = 8;
    private final List<TravelPayload.Entry> entries;
    private int selected, top, visible, listTop = -1;
    private boolean sent;
    private final TravelChart chart = new TravelChart();
    private int left, split, lastX = -1, lastY = -1;

    public TravelScreen(List<TravelPayload.Entry> entries) {
        super(Component.translatable("screen.bs2mc.travel"));
        this.entries = entries;
    }

    /** Hooked up from Bs2McClient. */
    public static void register() {
        TravelPayload.receiver = p -> Minecraft.getInstance().execute(() -> {
            Minecraft mc = Minecraft.getInstance();
            if (p.entries().isEmpty()) {
                if (mc.screen instanceof TravelScreen) mc.setScreen(null);
            } else mc.setScreen(new TravelScreen(p.entries()));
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
    void drawMenu(GuiGraphicsExtractor g, int mouseX, int mouseY, float a) {
        int w = Math.min(menuWidth() - 16, 580), h = Math.min(menuHeight() - 16, 335);
        int x = (menuWidth() - w) / 2, y = (menuHeight() - h) / 2;
        left = x + PAD;
        split = x + w * 38 / 100;
        listTop = y + 28;
        int lineStep = font.lineHeight + 2;
        int maxLines = Math.clamp((h - 110) / lineStep, 2, 4);
        int bottom = y + h - PAD - maxLines * lineStep - 22;
        visible = Math.max(1, (bottom - listTop) / ROW);
        top = Math.clamp(top, Math.max(0, selected - visible + 1), Math.min(selected, Math.max(0, entries.size() - visible)));
        if (mouseX != lastX || mouseY != lastY) {
            lastX = mouseX;
            lastY = mouseY;
            int hovered = row(mouseX, mouseY);
            if (hovered >= 0) selected = hovered;
        }
        g.fill(x, y, x + w, y + h, 0xF5100D0B);
        g.fill(x, y, x + w, y + 1, 0xFFAC8D5F);
        g.fill(x, y + h - 1, x + w, y + h, 0xFFAC8D5F);
        String title = Component.translatable("screen.bs2mc.travel").getString();
        int column = split - left - 6;
        g.text(font, font.plainSubstrByWidth(title, column), left, y + PAD, 0xFFEAC88B, true);
        String count = (selected + 1) + "/" + entries.size();
        if (font.width(title) + font.width(count) + 6 <= column)
            g.text(font, count, split - 6 - font.width(count), y + PAD, 0xFFC9AE86, false);
        g.fill(left, listTop - 7, split - 5, listTop - 6, 0xFF685038);
        for (int k = top; k < Math.min(entries.size(), top + visible); k++) {
            var e = entries.get(k);
            int ry = listTop + (k - top) * ROW;
            if (k == selected) {
                g.fill(left, ry - 2, split - 5, ry + ROW - 3, 0xFF57392B);
                g.fill(left, ry - 2, left + 2, ry + ROW - 3, 0xFFFFBD66);
            }
            int space = split - left - 12;
            String name = e.name();
            if (font.width(name) > space) name = font.plainSubstrByWidth(name, space - font.width("…")) + "…";
            g.text(font, name, left + 5, ry, e.pickable() ? 0xFFF0E8D8 : 0xFF88776B, true);
        }
        if (entries.size() > visible) {
            int rail = visible * ROW;
            int pos = listTop - 2 + rail * top / entries.size();
            g.fill(split - 4, pos, split - 2, pos + rail * visible / entries.size(), 0xFFAC8D5F);
        }
        var chosen = entries.get(selected);
        chart.draw(g, split, y + PAD, x + w - PAD, bottom - 4, entries, chosen);
        g.fill(left, bottom, x + w - PAD, bottom + 1, 0xFF685038);
        int detailWidth = w - 2 * PAD;
        g.text(font, font.plainSubstrByWidth(chosen.name(), detailWidth), left, bottom + 6, 0xFFFFD18B, true);
        int dy = bottom + 20;
        var lines = font.split(Component.literal(chosen.desc1() + " " + chosen.desc2()), detailWidth);
        for (int i = 0; i < Math.min(lines.size(), maxLines); i++) {
            g.text(font, lines.get(i), left, dy, 0xFFE2D6C1, true);
            dy += lineStep;
        }
    }

    private int row(double x, double y) {
        if (listTop < 0 || x < left || x >= split - 4 || y < listTop - 2) return -1;
        int k = top + (int) Math.floor((y - listTop + 2) / ROW);
        return k < entries.size() && k < top + visible ? k : -1;
    }

    @Override
    public boolean mouseScrolled(double x, double y, double dx, double dy) {
        if (dy == 0) return false;
        selected = Math.clamp(selected + (dy < 0 ? 1 : -1), 0, entries.size() - 1);
        return true;
    }

    @Override
    public boolean keyPressed(KeyEvent e) {
        var direction = MenuDirection.from(e);
        if (direction != MenuDirection.NONE) {
            selected = Math.floorMod(selected + direction.step, entries.size());
            return true;
        }
        if (e.isSelection() || TalkKey.KEY.matches(e)) { pick(selected); return true; }
        if (e.isEscape()) { send(-1); onClose(); return true; }
        return super.keyPressed(e);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent e, boolean doubleClick) {
        e = local(e);
        // A bound side button activates the highlighted row, wherever the pointer last rested.
        if (e.button() != 0 && TalkKey.KEY.matchesMouse(e)) { pick(selected); return true; }
        if (e.button() != 0 || listTop < 0) return false;
        int k = row(e.x(), e.y());
        if (k < 0) return false;
        if (k == selected) pick(k); else selected = k;
        return true;
    }

    @Override
    public boolean shouldCloseOnEsc() {
        return false;
    }

    private void pick(int k) {
        if (!entries.get(k).pickable()) return;
        send(entries.get(k).index());
        onClose();
    }

    private void send(int index) {
        if (sent) return;
        sent = true;
        ClientPacketDistributor.sendToServer(new TravelPickPayload(index));
    }
}
