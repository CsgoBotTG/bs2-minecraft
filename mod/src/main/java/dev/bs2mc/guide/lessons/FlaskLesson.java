package dev.bs2mc.guide.lessons;

/** The visible consumable follows selection. Two different slots showing the unique flask
 * require a transfer because Shortcuts.assign swaps bindings instead of copying them. */
public final class FlaskLesson {
    public enum Stage { SELECT, MOVE, USE, WAIT, RETRY, DONE }
    private final boolean hotbar;
    private final int charges;
    private int first = -1;
    private Stage stage;

    public FlaskLesson(boolean hotbar, int charges) {
        this.hotbar = hotbar;
        this.charges = charges;
        stage = hotbar ? Stage.SELECT : Stage.USE;
    }

    public Stage stage() { return stage; }

    public void observe(int selectedFlask, int left, boolean healed) {
        if (stage == Stage.RETRY || stage == Stage.DONE) return;
        if (left == charges) {
            if (!hotbar) return;
            if (first < 0) first = selectedFlask;
            if (first < 0) stage = Stage.SELECT;
            else stage = selectedFlask < 0 || first == selectedFlask ? Stage.MOVE : Stage.USE;
            return;
        }
        if (left < charges && stage != Stage.WAIT) {
            stage = stage == Stage.USE ? Stage.WAIT : Stage.RETRY;
        }
        if (stage == Stage.WAIT && healed) stage = Stage.DONE;
    }
}
