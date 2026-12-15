package dev.bs2mc.client;

import dev.bs2mc.net.TravelPayload;
import dev.bs2mc.net.TravelPickPayload;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;

import java.util.List;

/**
 * The bonfires to travel to (the game's Scene_ShortMove): their names on the left, the two lines about the one
 * chosen under them. Movement keys / arrows / mouse to choose, Enter / click to go there (the whole party goes), Esc to stay.
 */
public class TravelScreen extends Screen {
    private static final int ROW = 13, PAD = 8;
    private final List<TravelPayload.Entry> entries;
    private int selected, top, visible, listTop = -1;
    private boolean sent;

    public TravelScreen(List<TravelPayload.Entry> entries) {
        super(Component.literal("BS2 travel"));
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
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float a) {
        int w = Math.min(width - 20, 360);
        int x = (width - w) / 2, y = 24;
        var chosen = entries.get(selected);
        var lines = font.split(Component.literal(chosen.desc1() + "\n" + chosen.desc2()), w - 2 * PAD);
        int lineStep = font.lineHeight + 2;
        int detailHeight = PAD * 2 + lines.size() * lineStep;
        int fixed = y + PAD * 2 + 14 + 6 + detailHeight + PAD;
        visible = Math.max(1, (height - fixed) / ROW);
        top = Math.min(top, Math.max(0, entries.size() - visible));
        int h = PAD * 2 + 14 + Math.min(visible, entries.size()) * ROW;
        g.fill(x, y, x + w, y + h, 0xE0101018);
        g.fill(x, y, x + w, y + 1, 0xFF8C7A5A);
        g.fill(x, y + h - 1, x + w, y + h, 0xFF8C7A5A);
        g.centeredText(font, Component.translatable("screen.bs2mc.travel"), x + w / 2, y + PAD, 0xFFE0C890);
        if (selected < top) top = selected;
        if (selected >= top + visible) top = selected - visible + 1;
        listTop = y + PAD + 14;
        for (int k = top; k < Math.min(entries.size(), top + visible); k++) {
            TravelPayload.Entry e = entries.get(k);
            int ry = listTop + (k - top) * ROW;
            if (k == selected) g.fill(x + PAD - 2, ry - 2, x + w - PAD + 2, ry + ROW - 3, 0x60C8B070);
            g.text(font, Component.literal(e.name()), x + PAD + 4, ry, e.pickable() ? 0xFFF0E8D8 : 0xFF707070, true);
        }
        int dy = y + h + 6;
        g.fill(x, dy, x + w, dy + detailHeight, 0xE0101018);
        for (var line : lines) {
            g.text(font, line, x + PAD, dy + PAD, 0xFFD8D0C0, true);
            dy += lineStep;
        }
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
        // A bound side button activates the highlighted row, wherever the pointer last rested.
        if (e.button() != 0 && TalkKey.KEY.matchesMouse(e)) { pick(selected); return true; }
        if (e.button() != 0 || listTop < 0) return false;
        int k = top + (int) Math.floor((e.y() - listTop + 2) / ROW);
        if (k < 0 || k >= entries.size() || k >= top + visible) return false;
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
