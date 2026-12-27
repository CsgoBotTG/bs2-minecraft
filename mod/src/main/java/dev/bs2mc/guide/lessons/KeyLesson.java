package dev.bs2mc.guide.lessons;

/** Transient per-attempt state. The physical key is scenery and never enters a bag. */
public final class KeyLesson {
    public enum Stage { BENCH, CARRIED, OPEN, RETURNED }
    private Stage stage = Stage.BENCH;
    private final DoorCrossing passage = new DoorCrossing();

    public Stage stage() { return stage; }

    public boolean pickUp() {
        if (stage != Stage.BENCH) return false;
        stage = Stage.CARRIED;
        return true;
    }

    public boolean unlock() {
        if (stage != Stage.CARRIED) return false;
        stage = Stage.OPEN;
        return true;
    }

    /** The side passages are always open. They are not shortcuts to a completion mark. */
    public boolean throughDoor(double dx, double dz) {
        if (stage != Stage.OPEN || !passage.crossed(dx,dz)) return false;
        stage = Stage.RETURNED;
        return true;
    }
}
