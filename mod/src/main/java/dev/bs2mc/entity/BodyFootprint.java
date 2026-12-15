package dev.bs2mc.entity;

import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Central part of each 32 px soldier drawing, excluding scattered debris and blood. */
enum BodyFootprint {
    SOLDIER(24, 22), REMAINS(16, 24);

    static final float HEIGHT = 0.375F;
    private final int width, length;

    BodyFootprint(int width, int length) {
        this.width = width;
        this.length = length;
    }

    // Direction selects a drawing, not a rotation. Only the placed event's yaw rotates the quad.
    static BodyFootprint frame(String sheet, int index, int direction, int pattern) {
        if (sheet.equals("Damage2") && index == 3 && direction == 6 && pattern == 2) return SOLDIER;
        if (sheet.equals("!Map1_a") && index == 2 && direction == 8 && pattern == 1) return REMAINS;
        return null;
    }

    private static double pixel(float scale) {
        // MapEventRenderer fits the whole lying frame inside its two-block cell.
        return Math.min(scale / 16.0, 1.94 / 32);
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
