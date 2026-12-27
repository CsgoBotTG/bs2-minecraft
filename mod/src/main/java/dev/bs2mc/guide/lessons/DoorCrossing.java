package dev.bs2mc.guide.lessons;

/** Local offsets from the middle of the yard. Walking behind a wall is not a crossing. */
public final class DoorCrossing {
    private boolean approached;
    private boolean threshold;

    public boolean crossed(double dx, double dz) {
        if (dz > -3.5) {
            approached = true;
            threshold = false;
        } else if (Math.abs(dx) > .7) {
            approached = threshold = false;
        } else if (dz >= -4.5) {
            threshold = approached;
        } else if (dz < -5.2) {
            boolean passed = threshold;
            approached = threshold = false;
            return passed;
        }
        return false;
    }
}
