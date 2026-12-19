package dev.bs2mc.entity;

import java.util.regex.Pattern;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** The renderer and the examine ray must agree on which page graphics lie on the floor. */
public final class FloorDrawing {
    private FloorDrawing() {}

    public static final float LIFT = 0.04F;
    private static final Pattern FLAT = Pattern.compile("血|足跡|footprint|魔法陣|hexagram", Pattern.CASE_INSENSITIVE);
    private static final Pattern OBJECT = Pattern.compile("^[!$]*!");

    public static int mode(MapEventEntity e) {
        return mode(e.sheet(), e.mode(), e.priority(), e.through(), e.moving(), e.corpse());
    }

    static int mode(String sheet, int placed, int priority, boolean through, boolean moving, boolean corpse) {
        if (placed == MapEventEntity.PLANE) return placed;
        if (placed == MapEventEntity.LYING && corpse) return placed;
        boolean object = OBJECT.matcher(sheet).find();
        if (priority == 0 && !moving && (object || FLAT.matcher(sheet).find())) return MapEventEntity.LYING;
        if (object && (through || priority == 0 && placed == MapEventEntity.LYING)) return MapEventEntity.LYING;
        return MapEventEntity.BILLBOARD;
    }

    public static boolean lying(MapEventEntity e) {
        return e != null && !e.sheet().isEmpty() && mode(e) == MapEventEntity.LYING;
    }

    public static double hit(MapEventEntity e, Vec3 eye, Vec3 look, double reach) {
        if (e.opacity() == 0) return -1;
        // Only the raised part can catch a ray above the paving. The ordinary entity box is upright.
        AABB raised = e.footprint() == null ? null : e.getBoundingBox();
        boolean blood = e.sheet().equals("死体・血・サイン") && e.index() == 2 && e.pattern() == 0 && e.dir() == 2;
        return hit(eye, look, e.position(), e.getYRot(), e.scale(), blood, raised, reach);
    }

    static double hit(Vec3 eye, Vec3 look, Vec3 base, float yaw, float scale, boolean blood, AABB raised, double reach) {
        if (look.y >= 0 || scale <= 0) return -1;
        if (raised != null) {
            var entry = raised.clip(eye, eye.add(look.scale(reach)));
            if (entry.isPresent()) return eye.distanceTo(entry.get());
        }
        double t = (base.y + LIFT - eye.y) / look.y;
        if (t <= 0 || t > reach) return -1;
        double dx = eye.x + t * look.x - base.x, dz = eye.z + t * look.z - base.z;
        if (!blood) return Math.max(Math.abs(dx), Math.abs(dz)) <= Math.min(1, scale) ? t : -1;

        // 1/e11, e30 and other notes use a diagonal stroke in a 32 x 48 frame.
        // Measure from its centre in source pixels, excluding the two clear corners and the glow.
        double angle = Math.toRadians(yaw), cos = Math.cos(angle), sin = Math.sin(angle);
        double x = (dx * cos + dz * sin) * SpriteScale.PIXELS / scale;
        double z = (dz * cos - dx * sin) * SpriteScale.PIXELS / scale;
        return x >= -16 && x <= 13 && z >= -6 && z <= 22 && x - z >= -19 && x - z <= 1 ? t : -1;
    }
}
