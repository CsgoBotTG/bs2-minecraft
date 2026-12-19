package dev.bs2mc.story;

/** A single inspected picture. Map 9 has a timed secret, 76 and 160 hold S407 until a fresh input. */
final class Telescope {
    private int sequence;
    private int view;
    private int portraitMap, slot;

    int open() {
        if (++sequence == 0) ++sequence;
        return view = sequence;
    }

    /** Only the action pages can start a portrait. The clock tower autorun can refresh the existing one. */
    int portrait(int map, int event, int number) {
        if (map == 160 && event == 9 || map == 76 && event == 84) {
            portraitMap = map;
            slot = number;
            return open();
        }
        if (map == 160 && event == 10 && portraitMap == map) {
            slot = number;
            return view;
        }
        return 0;
    }

    boolean showingPortrait() { return portraitMap != 0; }

    /** The clock on 160/e11 keeps running while the player studies the picture. */
    boolean needsRefresh(StoryState story) {
        return portraitMap == 160 && slot != (!story.sw(31) ? 1 : story.sw(32) ? 3 : 2);
    }

    boolean active() { return view != 0; }
    boolean accepts(int token) { return active() && view == token; }

    void reset() { view = portraitMap = slot = 0; }

    // Equivalent to e43p0 or the S407 cancel branch. Discard orphaned switches after a reload.
    void close(StoryState story) {
        reset();
        story.setSw(393, false);
        story.setSw(394, false);
        story.setSw(407, false);
    }

    boolean interrupted(StoryState story, int map) {
        if (showingPortrait()) return map != portraitMap || !story.sw(407) || map == 160 && story.sw(408);
        return active() ? map != 9 || !story.sw(393) : story.sw(393) || story.sw(394) || story.sw(407);
    }
}
