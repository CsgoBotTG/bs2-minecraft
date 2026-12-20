package dev.bs2mc.entity;

import net.minecraft.world.phys.Vec3;

/** Visible pixels in a 96-square !_doors frame, shared by every pose. */
public enum DoorFrame {
    ARCH(23, 0, 54, 72), ISOLATION(26, 5, 45, 61), LUTWIDGE(27, 9, 44, 58),
    WARD(26, 5, 45, 63), COLLEGE(8, 0, 81, 67);

    private final int left, top, width, height;

    DoorFrame(int left, int top, int width, int height) {
        this.left = left;
        this.top = top;
        this.width = width;
        this.height = height;
    }

    public static DoorFrame of(String sheet, int index) {
        if (!"!_doors".equals(sheet)) return null;
        return switch (index) {
            case 0 -> ARCH;
            case 2 -> ISOLATION;
            case 3 -> LUTWIDGE;
            case 4 -> WARD;
            case 5 -> COLLEGE;
            default -> null;
        };
    }

    public float shift(float scale) { return (48 - left - width / 2F) * scale / SpriteScale.PIXELS; }
    public float drop(float scale) { return (96 - top - height) * scale / SpriteScale.PIXELS; }
    public float width(float scale) { return width * scale / SpriteScale.PIXELS; }
    public float height(float scale) { return height * scale / SpriteScale.PIXELS; }

    /** These exits face south. The original interaction requires the hero to face north. */
    public double hit(Vec3 eye, Vec3 look, Vec3 base, float scale, int direction, double reach) {
        if (look.z >= 0 || eye.z <= base.z || scale <= 0) return -1;
        double t = (base.z - eye.z) / look.z;
        if (t > reach) return -1;
        double pixel = scale / SpriteScale.PIXELS;
        int x = (int) Math.floor((eye.x + t * look.x - base.x) / pixel + width / 2.0);
        int y = (int) Math.floor((eye.y + t * look.y - base.y) / pixel);
        return visible(x, y, direction) ? t : -1;
    }

    // 5/e23 has a rounded arch and a wider, asymmetric threshold in all twelve poses.
    private static final int[] ARCH_INSET = {20, 17, 15, 13, 12, 10, 9, 8, 7, 7, 6, 6, 5, 5, 4, 4, 4};
    // 69/e14 and 9/e13. Read the arch from the top down. The right edge differs on a few rows.
    private static final int[] ISOLATION_INSET = {21, 19, 17, 16, 15, 14, 13, 12, 11, 10, 9, 8, 7, 7,
            6, 5, 5, 4, 4, 3, 3, 2, 2, 2, 2, 1, 1, 1};
    private static final int[] COLLEGE_INSET = {32, 25, 24, 23, 21, 19, 18, 16, 15, 13, 12, 11, 10, 9,
            8, 8, 7, 7, 6, 5, 5, 4, 4, 4, 3, 3, 3, 2, 2, 2, 1, 1, 1, 1, 1, 1, 1};

    // Coordinates start at the lower left.
    private boolean visible(int x, int y, int direction) {
        if (x < 0 || x >= width || y < 0 || y >= height) return false;
        int row = height - 1 - y;
        if (this == ISOLATION) {
            if (y == 0) return x < 8 || x >= 38;
            if (row >= ISOLATION_INSET.length) return true;
            int inset = ISOLATION_INSET[row];
            int right = row == 16 || row == 18 || row == 24 ? inset - 1 : inset;
            return x >= inset && x < width - right;
        }
        if (this == COLLEGE) {
            if (y == 0) return x < 7 || x >= 73;
            if (y == 1) return x < 8 || x >= 72 || direction == 2 && x >= 38 && x < 42;
            if (row >= COLLEGE_INSET.length) return true;
            int inset = COLLEGE_INSET[row];
            int right = switch (row) { case 1 -> 28; case 2 -> 26; case 9 -> 14; case 21 -> 5; default -> inset; };
            if (row == 21 && direction == 8) inset++;
            return x >= inset && x < width - right;
        }
        if (this == ARCH) {
            if (y < 8) return x < 50 + (y + 1) / 2;
            int inset = y >= 55 ? ARCH_INSET[71 - y] : 3;
            return x >= inset && x < 50 - inset;
        }
        if (this == WARD) {
            if (y == 0) return x < 9 || x >= 37 && x < 43;
            return y != 1 || x < 10 || x >= 37;
        }
        if (y == 0) return x < 7 || x >= 36 && x < 42;
        if (y == 1) return x < 9 || x >= 35;
        if (y != 2) return true;
        return switch (direction) {
            case 2 -> x < 10 || x >= 11 && x < 20 || x >= 26;
            case 4 -> x < 9 || x >= 36;
            default -> x < 7 || x >= 36;
        };
    }
}
