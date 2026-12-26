package dev.bs2mc.client;

import dev.bs2mc.net.MenuPayload;
import java.util.List;

/** The preview and all four fingers stay together. The offers can move beside them. */
record MenuEquipmentLayout(int stats, int gridWidth, int description, int cellHeight,
                           int listX, int listY, int listWidth, int listHeight) {
    static final int COLUMNS = 4;
    private static final int GAP = 6;
    private static final int MIN_GRID = 272;
    private static final int SIDE_LIST = 202;

    static MenuEquipmentLayout fit(int width, int height, boolean choosing) {
        int stats = width >= 390 && height >= 185 ? Math.min(120, width - MIN_GRID - GAP) : 0;
        int inset = stats > 0 ? stats + GAP : 0;
        int space = width - inset;
        boolean beside = choosing && space >= MIN_GRID + GAP + SIDE_LIST;
        int grid = beside ? Math.max(MIN_GRID, space * 55 / 100) : space;
        int desc = Math.clamp(height / 3, 54, 82);
        if (choosing && !beside) {
            // Reserve a strip for three offers on a 320 × 240 GUI, plus the two fixed actions.
            desc = Math.clamp((height + 5) / 4, 43, 68);
            int cell = Math.clamp((height - desc - GAP - 78) / 2, 25, 48);
            int top = desc + GAP + 2 * cell;
            return new MenuEquipmentLayout(stats, grid, desc, cell, inset, top, grid, height - top);
        }
        int left = beside ? inset + grid + GAP : width;
        return new MenuEquipmentLayout(stats, grid, desc, (height - desc - GAP) / 2,
                left, 0, width - left, height);
    }

    boolean beside() { return listWidth > 0 && listY == 0; }

    /** The server can list the worn item as disabled when a second copy is in the bag. */
    static int initialChoice(List<MenuPayload.Entry> entries, int first) {
        int back = entries.size() - 1;
        for (int i = first; i < back; i++) {
            if (entries.get(i).enabled() && !entries.get(i).header()) return i;
        }
        return back;
    }
}
