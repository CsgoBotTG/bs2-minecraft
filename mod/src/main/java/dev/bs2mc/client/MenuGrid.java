package dev.bs2mc.client;

import dev.bs2mc.net.MenuPayload;
import java.util.ArrayList;
import java.util.List;

/** Keep server indices intact, including section headings and disabled offers. */
final class MenuGrid {
    record Line(int left, int right, boolean header) {}

    /** A tab excludes the heading, even when it contains no entries. */
    record Page(int first, int end) {}

    /** Focus the exact bag item, or Back if a co-op partner took it in the meantime. */
    static int replacement(List<MenuPayload.Entry> entries, int first, int binding) {
        int back = entries.size() - 1;
        if (binding > 0) for (int i = first; i < back; i++) {
            if (entries.get(i).binding() == binding) return i;
        }
        return back;
    }

    static List<Page> pages(List<MenuPayload.Entry> entries, int firstHeader) {
        List<Page> pages = new ArrayList<>();
        int first = firstHeader + 1;
        for (int i = first; i < entries.size(); i++) if (entries.get(i).header()) {
            pages.add(new Page(first, i));
            first = i + 1;
        }
        pages.add(new Page(first, entries.size()));
        return pages;
    }

    /** Restore the same visible offer after a server refresh, never its old action or price. */
    record Bookmark(MenuPayload.Entry item, int offset, int firstLine) {
        int find(List<MenuPayload.Entry> entries, int first, int end) {
            if (first >= end) return -1;
            int fallback = Math.clamp(first + offset, first, end - 1);
            if (same(entries.get(fallback))) return fallback;
            for (int i = first; i < end; i++) if (same(entries.get(i))) return i;
            return fallback;
        }

        private boolean same(MenuPayload.Entry other) {
            return item.binding() != 0 ? item.binding() == other.binding()
                    : item.icon() == other.icon() && item.name().equals(other.name());
        }
    }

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
