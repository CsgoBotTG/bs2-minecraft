package dev.bs2mc.entity;

import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Central part of each lying drawing, excluding scattered debris and blood. */
public enum BodyFootprint {
    SOLDIER(24, 22), REMAINS(16, 24), FALLEN(22, 24), HOUND(22, 20), BODY(22, 34, 48),
    BLADE(25, 24), HELM(22, 20), ARMOUR(26, 26);

    static final float HEIGHT = 0.375F;
    private final int width, length, frameHeight;

    BodyFootprint(int width, int length) {
        this(width, length, 32);
    }

    BodyFootprint(int width, int length, int frameHeight) {
        this.frameHeight = frameHeight;
        this.width = width;
        this.length = length;
    }

    /** Only scattered equipment. The same sheets also contain food, gates and ordinary furniture. */
    public static boolean debris(int map, int event, String sheet, int index) {
        if (sheet.equals("!Other3") && index == 3)
            return map == 2 && (event == 39 || event == 40 || event == 45) || map == 51 && (event == 47 || event == 48);
        if (!sheet.equals("!Map1_a") || index != 2 && index != 3) return false;
        return map == 5 && (event == 137 || event == 138 || event == 17 || event == 18)
                || map == 51 && (event >= 23 && event <= 27 || event == 29);
    }

    // Direction selects a drawing, not a rotation. Only the placed event's yaw rotates the quad.
    static BodyFootprint frame(String sheet, int index, int direction, int pattern) {
        if (sheet.equals("Damage2") && index == 3 && direction == 6) return SOLDIER;
        if (sheet.equals("Damage4") && index == 3 && direction == 8 && pattern == 2) return FALLEN;
        if (sheet.equals("Damage1") || sheet.equals("Damage2") || sheet.equals("Damage3")) return FALLEN;
        if (sheet.equals("犬死体") && index == 4 && (direction == 2 || direction == 4 && pattern < 2)) return HOUND;
        if (sheet.equals("死体・血・サイン") && index == 0) return BODY;
        if (sheet.equals("!Map1_a") && index == 2 && direction == 8 && pattern == 1) return REMAINS;
        if (sheet.equals("!Map1_a") && direction == 8 && (index == 2 || index == 3)) return ARMOUR;
        if (sheet.equals("!Other3") && direction == 4 && index == 3) return pattern == 0 ? BLADE : HELM;
        return null;
    }

    private double pixel(float scale) {
        // MapEventRenderer fits the whole lying frame inside its two-block cell.
        return Math.min(scale / 16.0, 1.94 / frameHeight);
    }

    float span(float scale) {
        return (float) (Math.max(width, length) * pixel(scale));
    }

    AABB bounds(Vec3 feet, float scale, float yaw) {
        double angle = Math.toRadians(yaw);
        double c = Math.abs(Math.cos(angle)), s = Math.abs(Math.sin(angle));
        double halfPixel = pixel(scale) / 2;
        double x = (width * c + length * s) * halfPixel;
        double z = (length * c + width * s) * halfPixel;
        return new AABB(feet.x - x, feet.y, feet.z - z, feet.x + x, feet.y + HEIGHT, feet.z + z);
    }
}
