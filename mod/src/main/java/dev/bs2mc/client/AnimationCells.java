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

    record Column(int x, int height) {}

    /** A57 and A65 are anchored at the feet. Follow the highest visible centre, including
     * the second Thunder1 cell on f3–5. Return the column height in VX pixels. */
    static Column column(RObject animation, int frame) {
        var frames = animation.list("frames");
        if (frame >= frames.size() || !(frames.get(frame) instanceof RObject fr)) return null;
        var cells = fr.table("cell_data");
        if (cells == null) return null;
        int n = Math.min(fr.i("cell_max"), cells.xsize());
        int top = 0, x = 0;
        for (int i = 0; i < n; i++) {
            if (cells.get(i) < 0 || cells.get(i, 6, 0) <= 0 || cells.get(i, 2, 0) >= top) continue;
            x = cells.get(i, 1, 0);
            top = cells.get(i, 2, 0);
        }
        return top < 0 ? new Column(x, -2 * top) : null;
    }

    record Flash(int rgb, float alpha, float age) {}

    /** A local hit light, as in VR flashAt. Skip screen flashes and hide requests. Durations in
     * VX frames follow the animation clock, bounded by the quarter-second lifetime of the VR glow. */
    static Flash flash(RObject animation, float frame, int rate) {
        int newest = -1;
        Flash active = null;
        for (Object value : animation.list("timings")) {
            if (!(value instanceof RObject timing) || timing.i("flash_scope") != 1) continue;
            int start = timing.i("frame");
            if (start < newest || frame < start) continue;
            float duration = Math.min(timing.i("flash_duration"), 15F / rate);
            var color = timing.o("flash_color");
            if (color == null || color.i("alpha") <= 0 || frame >= start + duration) continue;
            float age = (frame - start) / duration;
            int rgb = channel(color, "red") << 16 | channel(color, "green") << 8 | channel(color, "blue");
            active = new Flash(rgb, channel(color, "alpha") / 255F * (1 - age), age);
            newest = start;
        }
        return active;
    }

    private static int channel(RObject color, String key) {
        return Math.clamp(color.i(key), 0, 255);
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
