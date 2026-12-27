package dev.bs2mc.combat.boss.patterns;

import dev.bs2mc.combat.AttackZone;

/** VR farOrb follows its target until lock. In Minecraft use blocks and leave
 * enough time to walk from the centre past the rim, even for S951. */
public final class OrbPursuit {
    private OrbPursuit() {}

    /** VR's 0.75 seconds or a normal walk with body and reaction margins. */
    public static int lockTicks(double radius) {
        return Math.max(15, 4 + (int) Math.ceil((radius + .4) / .20));
    }

    public record Shift(double x, double z) {
        public AttackZone apply(AttackZone circle) {
            return AttackZone.circle(circle.x() + x, circle.z() + z, circle.radius());
        }
    }

    /** Called every other tick. The warning travels slower than a walking player.
     * Do not snap it onto a player who has teleported or changed floors. */
    public static Shift advance(AttackZone centre, double tx, double tz, long left) {
        if (centre.shape() != AttackZone.Shape.CIRCLE || left <= lockTicks(centre.radius())) return null;
        double dx = tx - centre.x(), dz = tz - centre.z(), d = Math.hypot(dx,dz);
        if (!(d >= .2 && d <= centre.radius() + 1)) return null;
        double scale = Math.min(1, .36 / d);
        return new Shift(dx * scale, dz * scale);
    }
}
