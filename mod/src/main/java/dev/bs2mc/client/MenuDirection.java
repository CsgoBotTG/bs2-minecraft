package dev.bs2mc.client;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.input.KeyEvent;

/** Resolve each press against the current bindings, even after an in-game rebind. */
enum MenuDirection {
    UP(-1, 10), DOWN(1, -10), LEFT(-1, -1), RIGHT(1, 1), NONE(0, 0);

    final int step;
    final int quantityStep;

    MenuDirection(int step, int quantityStep) {
        this.step = step;
        this.quantityStep = quantityStep;
    }

    static MenuDirection from(KeyEvent e) {
        var options = Minecraft.getInstance().options;
        return resolve(e, options.keyUp, options.keyDown, options.keyLeft, options.keyRight, TalkKey.KEY);
    }

    static MenuDirection resolve(KeyEvent e, KeyMapping up, KeyMapping down, KeyMapping left, KeyMapping right, KeyMapping action) {
        if (e.isUp()) return UP;
        if (e.isDown()) return DOWN;
        if (e.isLeft()) return LEFT;
        if (e.isRight()) return RIGHT;
        if (e.isSelection() || e.isEscape() || action.matches(e)) return NONE;
        if (up.matches(e)) return UP;
        if (down.matches(e)) return DOWN;
        if (left.matches(e)) return LEFT;
        if (right.matches(e)) return RIGHT;
        return NONE;
    }

    /** Slots are one-based in two columns. Moving past the right column opens the bag. */
    int gearSlot(int slot, int bagHeader) {
        return switch (this) {
            case UP, DOWN -> 1 + Math.floorMod(slot - 1 + step * 2, bagHeader - 1);
            case LEFT -> slot % 2 == 0 ? slot - 1 : slot;
            case RIGHT -> slot % 2 == 1 ? slot + 1 : bagHeader;
            case NONE -> slot;
        };
    }

    long number(long value, boolean shift, long min, long max) {
        return switch (this) {
            case UP -> value + 1;
            case DOWN -> value - 1;
            case LEFT -> shift ? min : value - 100;
            case RIGHT -> shift ? max : value + 100;
            case NONE -> value;
        };
    }
}
