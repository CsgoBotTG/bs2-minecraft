package dev.bs2mc.story;

/** Map 9/e25. The view is temporary, only the original parallel page e44 measures time. */
final class Telescope {
    private int sequence;
    private int view;

    int open() {
        if (++sequence == 0) ++sequence;
        return view = sequence;
    }

    boolean active() { return view != 0; }

    boolean accepts(int token) { return active() && view == token; }

    void reset() { view = 0; }

    // Equivalent to e43p0's cancel branch. Also discard orphaned switches after a reload.
    void close(StoryState story) {
        reset();
        story.setSw(393, false);
        story.setSw(394, false);
    }

    boolean interrupted(StoryState story, int map) {
        return active() ? map != 9 || !story.sw(393) : story.sw(393) || story.sw(394);
    }
}
