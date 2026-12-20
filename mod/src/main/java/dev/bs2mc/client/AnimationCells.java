package dev.bs2mc.client;

import dev.bs2mc.data.RObject;

/** VX Ace Animation::Frame. The two sheets can be present independently. */
final class AnimationCells {
    static final int CELL = 192;

    private AnimationCells() {}

    static boolean fits(int pattern, int[] size) {
        if (pattern < 0 || pattern >= 200) return false;
        int cell = pattern % 100;
        return size[0] >= (cell % 5 + 1) * CELL && size[1] >= (cell / 5 + 1) * CELL;
    }

    /** Substitute only frames lost entirely to missing art. Keep authored gaps and partially visible frames. */
    static boolean needsParticles(RObject animation, int frame, int[] first, int[] second) {
        var frames = animation.list("frames");
        if (frame >= frames.size() || !(frames.get(frame) instanceof RObject fr)) return false;
        var cells = fr.table("cell_data");
        if (cells == null) return false;
        int n = Math.min(fr.i("cell_max"), cells.xsize());
        boolean missing = false;
        for (int i = 0; i < n; i++) {
            int pattern = cells.get(i);
            if (pattern < 0 || cells.get(i, 6, 0) <= 0) continue;
            if (fits(pattern, pattern < 100 ? first : second)) return false;
            missing = true;
        }
        return missing;
    }

    /** VR screen.js uses half brightness for additive light and dims effects on the viewer again. */
    static int color(int opacity, int blend, boolean attached, boolean self) {
        int alpha = Math.clamp(opacity, 0, 255);
        if (blend == 2) return (alpha * 160 / 255) << 24; // approximate subtraction with a dark overlay
        float light = attached ? (blend == 1 ? 0.5F : 0.775F) : 1F;
        int value = Math.round(255 * light * (self ? 0.6F : 1F));
        return alpha << 24 | value * 0x010101;
    }
}
