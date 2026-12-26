package dev.bs2mc.combat;

/**
 * Where an enemy's blow lands, laid on the floor as it winds up and staying there (step out of it to dodge) -
 * the VR mod's attack plans (combat/areas.js planAttack). Coordinates are blocks on the horizontal plane (x, z);
 * {@code aim} is the direction in radians, atan2(dz, dx).
 */
public record AttackZone(Shape shape, double x, double z, double aim, double radius, double half, double width) {
    public enum Shape { SECTOR, CIRCLE, LINE }

    /** A fan from (x, z) towards {@code aim}, {@code radius} long, {@code half} radians to each side. */
    public static AttackZone sector(double x, double z, double aim, double radius, double half) {
        return new AttackZone(Shape.SECTOR, x, z, aim, radius, half, 0);
    }

    /** A disc of {@code radius} around (x, z). */
    public static AttackZone circle(double x, double z, double radius) {
        return new AttackZone(Shape.CIRCLE, x, z, 0, radius, 0, 0);
    }

    /** A straight band from (x, z) towards {@code aim}, {@code length} long and {@code width} wide (a shot). */
    public static AttackZone line(double x, double z, double aim, double length, double width) {
        return new AttackZone(Shape.LINE, x, z, aim, length, 0, width);
    }

    /** Is a body of radius {@code bodyR} standing at (px, pz) inside? */
    public boolean contains(double px, double pz, double bodyR) {
        return contains(shape, px - x, pz - z, aim, radius, half, width, bodyR);
    }

    /** Test local coordinates directly so the HUD can check every pending area without allocating copies. */
    static boolean contains(Shape shape, double dx, double dz, double aim, double radius, double half, double width, double bodyR) {
        return switch (shape) {
            case CIRCLE -> Math.hypot(dx, dz) <= radius + bodyR;
            case SECTOR -> {
                double dist = Math.hypot(dx, dz);
                if (dist > radius + bodyR) yield false;
                double outside = Math.abs(angleDiff(Math.atan2(dz, dx), aim)) - half;
                if (outside <= 0 || dist <= bodyR) yield true;
                // Outside the arc, the nearest point lies on a finite side, possibly its tip.
                yield touchesSegment(dist * Math.cos(outside), dist * Math.sin(outside), radius, bodyR);
            }
            case LINE -> {
                double c = Math.cos(aim), s = Math.sin(aim);
                double along = dx * c + dz * s;
                double gap = Math.max(0, Math.abs(dz * c - dx * s) - width / 2);
                yield touchesSegment(along, gap, radius, bodyR);
            }
        };
    }

    // Clamping before measuring keeps a round body round at corners of the painted area.
    private static boolean touchesSegment(double along, double gap, double radius, double bodyR) {
        return Math.hypot(along - Math.clamp(along, 0, radius), gap) <= bodyR;
    }

    /** a - b wrapped into -π..π */
    public static double angleDiff(double a, double b) {
        double d = (a - b) % (2 * Math.PI);
        if (d > Math.PI) d -= 2 * Math.PI;
        if (d < -Math.PI) d += 2 * Math.PI;
        return d;
    }
}
