package dev.bs2mc.combat.boss.decision;

/** Use the same inner face for entry, return and contact. Jumping changes neither side. */
public final class ArenaBoundary {
    private ArenaBoundary() {}

    public static final double INSET = .6;

    public static boolean inside(double radius, double dx, double dz) {
        return Math.hypot(dx, dz) < radius - INSET;
    }

    /** Recheck position at impact. Membership alone can be one server tick out of date. */
    public static boolean contact(double radius, boolean enrolled, double dx, double dz) {
        return radius <= 0 || enrolled && inside(radius, dx, dz);
    }
}
