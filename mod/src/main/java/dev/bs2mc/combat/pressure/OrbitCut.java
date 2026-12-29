package dev.bs2mc.combat.pressure;

/** Observe actual travel, not the player's facing or client input. Only before a warning is committed. */
public final class OrbitCut {
    private long tick = Long.MIN_VALUE;
    private double x, z;
    private int target, streak;

    public void reset() {
        tick = Long.MIN_VALUE;
        streak = 0;
    }

    /** Return a short chord ahead of a sustained orbit, relative to the target in blocks. */
    public GroupApproach.Slot observe(long now, int id, double tx, double tz, double dx, double dz) {
        return observe(now, id, tx, tz, dx, dz, 3, 7);
    }

    /** A grab or thrust commits once, after a longer uninterrupted orbit than a pursuit step. */
    public GroupApproach.Slot lead(long now, int id, double tx, double tz, double dx, double dz) {
        return observe(now, id, tx, tz, dx, dz, 6, 21);
    }

    private GroupApproach.Slot observe(long now, int id, double tx, double tz, double dx, double dz,
                                       int required, int ahead) {
        double mx = tx - x, mz = tz - z;
        double distance = Math.hypot(dx, dz);
        double lateral = distance > 0 ? (dx * mz - dz * mx) / distance : 0;
        if (now != tick + 1 || id != target || distance < 2.5 || distance > 9
                || mx * mx + mz * mz > .36 || Math.abs(lateral) < .12
                || Math.abs(mx * dx + mz * dz) > Math.abs(lateral) * distance) streak = 0;
        else {
            int sign = lateral > 0 ? 1 : -1;
            streak = sign * Math.min(required, Math.max(0, streak * sign) + 1);
        }
        x = tx;
        z = tz;
        tick = now;
        target = id;
        if (Math.abs(streak) < required) return null;
        double angle = Math.clamp(lateral * ahead / distance, -.65, .65);
        double along = Math.cos(angle) - 1, across = Math.sin(angle);
        return new GroupApproach.Slot(dx * along - dz * across, dz * along + dx * across);
    }
}
