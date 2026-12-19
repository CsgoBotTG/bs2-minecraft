package dev.bs2mc.entity;

import dev.bs2mc.map.MapLayout;
import net.minecraft.world.phys.Vec3;

/** On the tea-party map the tree painted behind e45 is a four-tile standee rooted at e46. */
public final class TeaCat {
    private TeaCat() {}

    public static final String SHEET = "$チェシャ";
    // The fork on tile 710 starts at row 24. Its 32px cell spans x=72..74, y=6..4.
    public static final Vec3 PERCH = new Vec3(72.25, 4.5, 71);
    public static final float BIAS = .06F;

    public static boolean perched(MapLayout map, Vec3 point) {
        return map != null && map.mapId() == 156
                && PERCH.distanceToSqr(point.subtract(map.ox(), map.oy(), map.oz())) < .001;
    }

    /** VX step animation, speed 1: the count exceeds 18 - 2*speed after 17 frames. */
    public static int pattern(long ticks) {
        int phase = (int) (ticks % 68 * 3 / 17) & 3;
        return phase == 3 ? 1 : phase;
    }

    /** Face the observer like the renderer. As on the Lutwidge facade, reach is along the ground. */
    public static double hit(Vec3 eye, Vec3 look, Vec3 base, float scale, double reach) {
        double dx = base.x - eye.x, dz = base.z - eye.z;
        double range = Math.hypot(dx, dz), forward = dx * look.x + dz * look.z;
        if (range <= BIAS || forward <= 0 || scale <= 0) return -1;
        double t = (range - BIAS) * range / forward;
        if (t * look.horizontalDistance() > reach) return -1;
        double unit = SpriteScale.PIXELS / scale;
        double x = t * (dx * look.z - dz * look.x) / range * unit;
        double y = (eye.y + t * look.y - base.y) * unit;
        // Common outline of the three 44x48 frames, measured from the lowest opaque row.
        boolean head = x >= -19 && x <= 5 && y >= 0 && y <= 27;
        boolean body = Math.abs(x) <= 22 && y >= 2 && y <= 12;
        return head || body ? t : -1;
    }
}
