package dev.bs2mc.guide.lessons;

/** Local offsets from the middle of the yard. Walking behind a wall is not a crossing. */
public final class DoorCrossing {
    private static final double EXIT_DISTANCE = 5.2;
    private boolean approached;
    private boolean threshold;
    private double approachZ = Double.NaN;

    public boolean crossed(double dx, double dz) {
        if (dz > -3.5) {
            approached = true;
            approachZ = Math.abs(dx) <= .7 ? dz : Double.NaN;
            threshold = false;
        } else if (Math.abs(dx) > .7) {
            approached = threshold = false;
        } else if (dz >= -4.5) {
            // Knockback can briefly push the pupil back onto a threshold already crossed.
            threshold |= approached;
        } else {
            // A dash can deliver several movement packets in one server tick. If both ends
            // stay in the doorway lane, the segment crossed the whole threshold. Do not
            // count a single jump from the spawn straight past the finish line.
            if (approached && approachZ - dz <= EXIT_DISTANCE) threshold = true;
            approached = false;
            if (dz < -EXIT_DISTANCE) {
                boolean passed = threshold;
                threshold = false;
                return passed;
            }
        }
        return false;
    }
}
