package dev.bs2mc.client;

import dev.bs2mc.net.MenuPayload;

/** One gesture belongs to one screen. Returning to the pressed row after moving cannot use an item. */
final class MenuDrag {
    private final double startX, startY;
    final int row, slot;
    final MenuPayload.Entry item;
    private final boolean activate;
    private boolean moved;
    private int x, y;

    MenuDrag(double x, double y, int row, int slot, MenuPayload.Entry item, boolean activate) {
        this.startX = x;
        this.startY = y;
        this.row = row;
        this.slot = slot;
        this.item = item;
        this.activate = activate;
    }

    void move(double x, double y) {
        this.x = (int) x;
        this.y = (int) y;
        double dx = x - startX, dy = y - startY;
        if (dx * dx + dy * dy >= 9) moved = true;
    }

    boolean moving() { return moved; }
    int x() { return x; }
    int y() { return y; }

    /** A press on × stays a removal action. During a drag its corner belongs to the whole slot. */
    int target(int hit) {
        return moved && hit <= -10 && hit >= -17 ? -hit - 9 : hit;
    }

    boolean canSwap(int target) {
        return moved && row >= 5 && row <= 8 && target >= 5 && target <= 8 && row != target;
    }

    /** Nonnegative row is a menu pick. Nonnegative slot is a shortcut edit (zero clears). */
    record Drop(int row, int slot, int binding) {}
    static final Drop CANCEL = new Drop(-1, -1, 0);

    Drop release(int targetRow, int targetSlot, boolean overList, int sourceBinding, int equipmentTarget) {
        if (slot >= 0 && item.binding() != sourceBinding) return CANCEL;
        if (!moved) return activate && row >= 0 && row == targetRow ? new Drop(row, -1, 0) : CANCEL;
        if (targetSlot >= 0 && targetSlot != slot && item.binding() > 0) return new Drop(-1, targetSlot, item.binding());
        if (slot >= 0 && overList) return new Drop(-1, slot, 0);
        if (row >= 0 && equipmentTarget > 0 && targetRow == equipmentTarget) return new Drop(row, -1, 0);
        return CANCEL;
    }
}
