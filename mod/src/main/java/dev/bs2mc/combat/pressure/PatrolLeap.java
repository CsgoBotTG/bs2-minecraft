package dev.bs2mc.combat.pressure;

import dev.bs2mc.combat.AttackZone;
import dev.bs2mc.combat.Moves;
import dev.bs2mc.combat.boss.patterns.DashPath;
import dev.bs2mc.entity.Bs2Enemy;
import dev.bs2mc.entity.MapEventEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;

/** E125 / S231. A short ground charge along a fixed band, never a jump across a missing deck. */
public final class PatrolLeap {
    private PatrolLeap() {}
    public static final int SKILL = 231;
    public static final double METRES = 6;

    public static Moves.Plan plan(double body) {
        return new Moves.Plan(AttackZone.Shape.LINE, METRES, 0, Math.clamp(2 * body + .7, 1.1, 2),
                false, false, false, true, false, false, 1);
    }

    /** Never extend an existing warning. A closing gate shortens the attack and the travel together. */
    public static AttackZone clip(ServerLevel level, Bs2Enemy enemy, AttackZone band, double floor) {
        double body = enemy.getBbWidth() / 2.0;
        if (enemy.isInLiquid() || enemy.isPassenger()
                || enemy.distanceToSqr(band.x(), floor, band.z()) > .25) return null;
        double dx = Math.cos(band.aim()), dz = Math.sin(band.aim());
        var events = level.getEntitiesOfClass(MapEventEntity.class, enemy.getBoundingBox().inflate(band.radius() + 1),
                enemy::canCollideWith);
        double radius = enemy.arenaRadius();
        var centre = enemy.arenaCenter();
        double inset = enemy.isBoss() ? Math.max(1.5, body) : body;
        double path = DashPath.clearLength(band.radius() - body, d -> {
            double x = band.x() + dx * d, z = band.z() + dz * d;
            var box = enemy.getDimensions(enemy.getPose()).makeBoundingBox(x, floor, z);
            if (radius > 0 && Math.hypot(x - centre.x, z - centre.z) > radius - inset) return false;
            for (var pos : BlockPos.betweenClosed(BlockPos.containing(box.minX, floor - .05, box.minZ),
                    BlockPos.containing(box.maxX - 1e-6, floor - .05, box.maxZ - 1e-6))) {
                if (!level.isLoaded(pos) || !level.getBlockState(pos).isCollisionShapeFullBlock(level, pos)) return false;
            }
            for (var event : events) if (box.intersects(event.getBoundingBox())) return false;
            return level.noCollision(enemy, box);
        });
        return path <= 0 ? null : AttackZone.line(band.x(), band.z(), band.aim(), path + body, band.width());
    }
}
