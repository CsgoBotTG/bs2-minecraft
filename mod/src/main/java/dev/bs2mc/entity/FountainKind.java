package dev.bs2mc.entity;

/** Match the actual frame on both sides. Map and event IDs are server-only. */
public enum FountainKind {
    NONE, LUTWIDGE, PARK;

    public static final float PARK_DIAMETER = 4.8F;
    public static final float PARK_HEIGHT = 4.2F;

    public static FountainKind of(String sheet, int index, int direction) {
        if ("!$_fountain".equals(sheet)) return LUTWIDGE;
        // 165/e3 uses the same index with a different drawing on row 6.
        return "fountain2".equals(sheet) && index == 3 && direction == 8 ? PARK : NONE;
    }
}
