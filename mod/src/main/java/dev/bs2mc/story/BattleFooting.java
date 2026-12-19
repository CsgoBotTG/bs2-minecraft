package dev.bs2mc.story;

import dev.bs2mc.Bs2Mc;
import dev.bs2mc.entity.Bs2Enemy;
import dev.bs2mc.entity.MapEventEntity;
import dev.bs2mc.map.MapLayout;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/** Resolve both the initial formation and later 335 arrivals on the original side of the fight. */
record BattleFooting(ServerLevel level, MapLayout map, int event, Vec3 origin) {
    static BattleFooting at(ServerLevel level, MapLayout map, int event, Vec3 anchor, Vec3 player) {
        // A player can round a corner during the alert. Keep the formation on the patrol's side,
        // except when the anchor itself is inside a wall or railing and cannot seed a clear ray.
        var middle = AABB.ofSize(anchor.add(0, 1, 0), 0.1, 1.8, 0.1);
        return new BattleFooting(level, map, event, level.noBlockCollision(null, middle) ? anchor : player);
    }

    Vec3 find(Bs2Enemy enemy, Vec3 wanted, List<Bs2Enemy> troop) {
        Vec3 at = nearby(enemy, wanted, 8);
        if (at == null && !wanted.equals(origin)) at = nearby(enemy, origin, 4);
        if (at != null) return at;
        // In a packed corridor prefer sharing a troop member's spot to dropping a member.
        // Recheck with the new body's dimensions: the first one may be smaller or in midair.
        for (var other : troop) {
            if (!other.isAlive()) continue;
            at = check(enemy, other.getX(), other.getZ(), troop);
            if (at != null) return at;
        }
        return null;
    }

    private Vec3 nearby(Bs2Enemy enemy, Vec3 center, int radius) {
        Vec3 at = check(enemy, center.x, center.z, List.of());
        if (at != null) return at;
        // A tile is two blocks wide. Centre wide bodies on the seam, small ones also within a single block.
        var origin = BlockPos.containing(center.add(0.5, 0, 0.5));
        for (var p : BlockPos.withinManhattan(origin, radius, 0, radius)) {
            at = check(enemy, p.getX(), p.getZ(), List.of());
            if (at == null && enemy.getBbWidth() <= 1)
                at = check(enemy, p.getX() + 0.5, p.getZ() + 0.5, List.of());
            if (at != null) return at;
        }
        return null;
    }

    private Vec3 check(Bs2Enemy enemy, double x, double z, List<Bs2Enemy> share) {
        BlockPos column = BlockPos.containing(x, origin.y, z);
        int top = map.top(map.cellX(column.getX()), map.cellY(column.getZ()));
        if (map.tops().length == 0) top = column.getY() - 1; // old saves
        if (top == MapLayout.NO_TOP || Math.abs(top + 1 - column.getY()) > MapLayout.BLOCKS) return null;
        Vec3 feet = new Vec3(x, top + 1, z);
        AABB box = enemy.getDimensions(enemy.getPose()).makeBoundingBox(feet);
        // An exported tile samples only its NW column. Check every block under the actual footprint.
        for (var p : BlockPos.betweenClosed(BlockPos.containing(box.minX, top, box.minZ),
                BlockPos.containing(box.maxX - 1e-6, top, box.maxZ - 1e-6))) {
            if (!map.covers(p.getX(), p.getZ()) || !level.isLoaded(p)) return null;
            var floor = level.getBlockState(p);
            if (floor.is(Bs2Mc.SHUT.get()) || floor.is(Bs2Mc.STANDEE.get()) || !floor.isCollisionShapeFullBlock(level, p))
                return null;
        }
        if (!level.noBlockCollision(enemy, box) || !level.noBorderCollision(enemy, box)) return null;
        // The event is replaced by the troop and may still be solid until the next MapEvents refresh.
        var source = MapEvents.live(map.mapId(), event);
        if (!level.getEntities(enemy, box, e -> e != source && !e.isSpectator() && e.isAlive()
                && (enemy.canCollideWith(e) || e instanceof LivingEntity && !share.contains(e))).isEmpty()) return null;
        var from = origin.add(0, 1, 0);
        var to = feet.add(0, 1, 0);
        var ray = new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, enemy);
        if (level.clip(ray).getType() != HitResult.Type.MISS) return null;
        // Closed event doors are entities and do not participate in the block ray.
        return level.getEntitiesOfClass(MapEventEntity.class, new AABB(from, to).inflate(0.01),
                e -> e != source && e.solid() && e.mode() == MapEventEntity.PLANE && e.getBoundingBox().clip(from, to).isPresent()
        ).isEmpty() ? feet : null;
    }
}
