package dev.bs2mc.client;

import dev.bs2mc.net.MenuPayload;
import java.util.ArrayList;
import java.util.List;

/** Keep server indices intact, including section headings and disabled offers. */
final class MenuGrid {
    record Line(int left, int right, boolean header) {}

    final List<Line> lines = new ArrayList<>();

    MenuGrid(List<MenuPayload.Entry> entries, int first, int end) {
        for (int i = first; i < end; i++) {
            boolean header = entries.get(i).header();
            boolean pair = !header && i + 1 < end && !entries.get(i + 1).header();
            lines.add(new Line(i, pair ? i + 1 : -1, header));
            if (pair) i++;
        }
    }

    int lineOf(int index) {
        for (int i = 0; i < lines.size(); i++) {
            Line line = lines.get(i);
            if (line.left == index || index >= 0 && line.right == index) return i;
        }
        return -1;
    }

    int vertical(int index, int step) {
        int row = lineOf(index);
        if (row < 0) return index;
        boolean right = lines.get(row).right == index;
        for (int i = 0; i < lines.size(); i++) {
            row = Math.floorMod(row + step, lines.size());
            Line line = lines.get(row);
            if (!line.header) return right && line.right >= 0 ? line.right : line.left;
        }
        return index;
    }
}
