package dev.bs2mc.client;

import dev.bs2mc.net.TravelPayload;
import dev.bs2mc.story.Bonfires;
import net.minecraft.client.gui.GuiGraphicsExtractor;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** An ink diagram on the original ShortMove coordinate grid. No Pictures asset required. */
final class TravelChart {
    // Links from the atlas transfers, collapsing intermediate maps without bonfire destinations.
    // These are visual trails, never a statement about which paths are open to the party.
    private static final int[][] TRAILS = {
            {1, 3, 4, 2, 20}, {5, 6, 7, 8, 9}, {5, 7}, {11, 10, 12, 13}, {10, 14, 15, 16},
            {14, 25, 26, 27}, {23, 28}, {21, 19, 22, 23}, {19, 24, 21}, {33, 34, 35}
    };
    private static final int INK = 0xFF463424, FAINT = 0xFF98744A, FOREST = 0xFF655E39;
    private final Map<Integer, Bonfires.Pin> pins = new HashMap<>();

    TravelChart() {
        for (var fire : Bonfires.all()) if (fire.pin() != null) pins.put(fire.index(), fire.pin());
    }

    private static int x(int left, int width, Bonfires.Pin pin) {
        return left + 9 + Math.clamp(pin.x(), 0, 476) * (width - 18) / 476;
    }

    private static int y(int top, int height, Bonfires.Pin pin) {
        return top + 8 + Math.clamp(pin.y(), 0, 360) * (height - 16) / 360;
    }

    void draw(GuiGraphicsExtractor g, int left, int top, int right, int bottom, List<TravelPayload.Entry> entries,
              TravelPayload.Entry current) {
        int w = right - left, h = bottom - top;
        if (w < 70 || h < 50) return;
        g.fill(left, top, right, bottom, 0xFF7E5F3C);
        g.fill(left + 1, top + 1, right - 1, bottom - 1, 0xFFCFB07D);
        g.fill(left + 3, top + 3, right - 3, bottom - 3, 0xFF927040);
        g.fill(left + 4, top + 4, right - 4, bottom - 4, 0xFFE0C18C);
        for (int i = 1; i < 6; i++) {
            int u = left + w * i / 6, v = top + h * i / 6;
            g.fill(u, top + 4, u + 1, bottom - 4, 0x16734A20);
            g.fill(left + 4, v, right - 4, v + 1, 0x16734A20);
        }
        for (int[] path : TRAILS) for (int i = 1; i < path.length; i++) {
            var a = pins.get(path[i - 1]);
            var b = pins.get(path[i]);
            if (a == null || b == null) continue;
            int x = x(left, w, a), y = y(top, h, a);
            int dx = x(left, w, b) - x, dy = y(top, h, b) - y;
            int steps = Math.max(1, (Math.abs(dx) + Math.abs(dy)) / 3);
            for (int k = 1; k < steps; k++) {
                int u = x + dx * k / steps, v = y + dy * k / steps;
                g.fill(u, v, u + 2, v + 1, FAINT);
            }
        }
        // Pictograms for the forests, harbour, spires and settlements.
        for (var e : pins.entrySet()) {
            int u = x(left, w, e.getValue()), v = y(top, h, e.getValue());
            switch (e.getKey()) {
                case 5, 12, 15, 16, 20, 25 -> {
                    for (int k = -1; k <= 1; k++) {
                        int a = u + k * 5, b = v + 3 * Math.abs(k);
                        g.fill(a, b - 6, a + 1, b + 1, FOREST);
                        g.fill(a - 1, b - 4, a + 2, b - 2, FOREST);
                        g.fill(a - 2, b - 2, a + 3, b, FOREST);
                    }
                }
                case 22, 23, 24, 28 -> {
                    for (int j = 0; j < 3; j++) for (int k = -1; k <= 1; k++) {
                        int a = u + k * 6 + j * 2, b = v + j * 3;
                        g.fill(a - 2, b, a + 1, b + 1, 0xFF627465);
                        g.fill(a + 1, b - 1, a + 4, b, 0xFF627465);
                    }
                }
                case 0, 3, 7, 9, 11, 13, 19, 27, 34 -> {
                    g.fill(u - 5, v - 4, u + 6, v + 2, INK);
                    g.fill(u - 1, v - 8, u + 2, v, INK);
                    g.fill(u, v - 10, u + 1, v, INK);
                    for (int k = -4; k <= 4; k += 4) g.fill(u + k, v - 2, u + k + 1, v + 1, 0xFFE0C18C);
                }
                default -> g.fill(u - 1, v - 1, u + 2, v + 2, FAINT);
            }
        }
        int cx = left + w * 7 / 10, cy = top + h / 6;
        for (int k = -10; k <= 10; k++) {
            int half = (10 - Math.abs(k)) / 4;
            g.fill(cx - half, cy + k, cx + half + 1, cy + k + 1, k <= 0 ? INK : FAINT);
            if (Math.abs(k) < 8) g.fill(cx + k, cy - half, cx + k + 1, cy + half + 1, k < 0 ? FAINT : INK);
        }
        for (var entry : entries) {
            var pin = pins.get(entry.index());
            if (pin == null) continue;
            int u = x(left, w, pin), v = y(top, h, pin);
            g.fill(u - 2, v - 2, u + 3, v + 3, INK);
            g.fill(u - 1, v - 1, u + 2, v + 2, entry.pickable() ? 0xFFFFDB7A : FAINT);
        }
        var mark = pins.get(current.index());
        if (mark == null) return;
        int u = x(left, w, mark), v = y(top, h, mark);
        for (int k = -7; k <= 7; k++) {
            int r = 7 - Math.abs(k);
            g.fill(u - r, v + k, u + r + 1, v + k + 1, INK);
            if (r >= 2) g.fill(u - r + 2, v + k, u + r - 1, v + k + 1, current.pickable() ? 0xFFAB251D : FAINT);
        }
        g.fill(u - 1, v - 2, u + 2, v + 3, 0xFFFFE598);
    }
}
