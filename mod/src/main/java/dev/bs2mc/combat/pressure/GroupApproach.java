package dev.bs2mc.combat.pressure;

import java.util.List;

/** Horizontal positions in blocks relative to the player. No world state or shared reservations. */
public final class GroupApproach {
    private GroupApproach() {}

    public record Member(int id, double x, double z) {}
    public record Slot(double x, double z) {}

    /**
     * The first attacker holds the direct lane. Spread followers to either side of that lane,
     * in stable entity order. Don't send an enemy that already surrounds the target back across it.
     * The caller still checks occupancy, floor, visibility and an exact ground path.
     */
    public static Slot flank(Member self, List<Member> group, double reach) {
        return flank(self, group, reach, false);
    }

    public static Slot flank(Member self, List<Member> group, double reach, boolean opposite) {
        Member lead = self;
        int rank = 0;
        for (var peer : group) {
            if (peer.id() >= self.id()) continue;
            if (peer.id() < lead.id()) lead = peer;
            rank++;
        }
        if (rank == 0 || rank > 4 || opposite && rank != 1) return null;
        double length = Math.hypot(lead.x(), lead.z());
        if (length < 0.5 || self.x() * lead.x() + self.z() * lead.z() <= 0) return null;
        double angle = Math.atan2(lead.z(), lead.x()) + Math.toRadians(switch (rank) {
            case 1 -> opposite ? -48 : 48;
            case 2 -> -48;
            case 3 -> 87;
            default -> -87;
        });
        double radius = Math.min(2.8, reach - 0.55);
        double x = radius * Math.cos(angle), z = radius * Math.sin(angle);
        if (self.x() * x + self.z() * z < 0) return null;
        return new Slot(x, z);
    }

    /** Shift one lane while moving slightly closer, never back away from a blocked shot. */
    public static Slot firingPosition(Member self, boolean opposite) {
        double distance = Math.hypot(self.x(), self.z());
        if (distance < 3.5) return null;
        double side = Math.min(2.25, distance * 0.55);
        double forward = Math.sqrt(Math.pow(distance - 0.5, 2) - side * side);
        if (((self.id() & 1) == 0) == opposite) side = -side;
        return new Slot((self.x() * forward - self.z() * side) / distance,
                (self.z() * forward + self.x() * side) / distance);
    }

    /** A short diagonal step away from a player who has closed on a covered shooter. */
    public static Slot withdraw(Member self, boolean opposite) {
        double distance = Math.hypot(self.x(), self.z());
        if (distance < .6 || distance > 3.5) return null;
        double side = ((self.id() & 1) == 0) == opposite ? -1.4 : 1.4;
        double forward = distance + 1.8;
        return new Slot((self.x() * forward - self.z() * side) / distance,
                (self.z() * forward + self.x() * side) / distance);
    }

    /** Track a visible player's movement away from this pursuer, independent of the pursuer's own speed. */
    public static final class Pursuit {
        private long lastTick = Long.MIN_VALUE;
        private int target, retreat;
        private double previousX, previousZ;

        public void reset() {
            lastTick = Long.MIN_VALUE;
            retreat = 0;
        }

        /** Purely a navigation speed modifier. A fresh target, a teleport or losing sight ends the run. */
        public double speed(long now, int id, double x, double z, double dx, double dz,
                            double baseSpeed, double normal, double pace) {
            double distance = Math.hypot(dx, dz);
            double mx = x - previousX, mz = z - previousZ;
            if (target != id || lastTick != now - 1 || mx * mx + mz * mz > 1 || distance < 0.01) {
                retreat = 0;
            } else if (mx * dx + mz * dz > 0.08 * distance) {
                retreat = Math.min(32, retreat + 1);
            } else {
                retreat = Math.max(0, retreat - 4);
            }
            target = id;
            lastTick = now;
            previousX = x;
            previousZ = z;
            if (retreat <= 8 || !(baseSpeed > 0)) return normal;
            // MoveControl scales ground input twice. Cap at a brisk walk, below a player's sprint.
            // Bound the extra multiplier even for very slow enemies. Never slow a naturally fast one.
            double top = Math.min(normal * 1.55, Math.sqrt(0.098 * pace * 1.12) / baseSpeed);
            return normal + Math.max(0, top - normal) * (retreat - 8) / 24.0;
        }
    }
}
