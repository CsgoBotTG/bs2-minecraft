package dev.bs2mc.story;

/** The 175/e6 crossing writes a resumable scene before its first interpreter tick.
 * Clear it between isolated movement samples and before saving the test template. */
public final class Walk2Scene5A {
    private Walk2Scene5A() {}

    public static void finish(StoryState state) {
        var scene = state.prologue();
        if (scene != null && scene.map() == 175 && scene.event() == 6)
            state.checkpointPrologue(null);
        StoryRunner.reset();
        EventMotion.unlockAll();
    }
}
