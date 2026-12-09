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
        double dx = px - x, dz = pz - z;
        double dist = Math.hypot(dx, dz);
        switch (shape) {
            case CIRCLE:
                return dist <= radius + bodyR;
            case SECTOR: {
                if (dist > radius + bodyR) return false;
                if (dist <= bodyR) return true;
                double off = Math.abs(angleDiff(Math.atan2(dz, dx), aim));
                // the body's own width widens the fan a little at that distance
                return off <= half + Math.asin(Math.min(1, bodyR / dist));
            }
            case LINE: {
                double along = dx * Math.cos(aim) + dz * Math.sin(aim);
                double across = -dx * Math.sin(aim) + dz * Math.cos(aim);
                return along >= -bodyR && along <= radius + bodyR && Math.abs(across) <= width / 2 + bodyR;
            }
            default:
                return false;
        }
    }

    /** a - b wrapped into -π..π */
    public static double angleDiff(double a, double b) {
        double d = (a - b) % (2 * Math.PI);
        if (d > Math.PI) d -= 2 * Math.PI;
        if (d < -Math.PI) d += 2 * Math.PI;
        return d;
    }
}
