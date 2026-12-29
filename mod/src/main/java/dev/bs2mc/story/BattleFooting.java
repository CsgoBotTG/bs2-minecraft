package dev.bs2mc.story;

import dev.bs2mc.Bs2Mc;
import dev.bs2mc.diagnostics.PerformanceLog;
import dev.bs2mc.entity.Bs2Enemy;
import dev.bs2mc.entity.MapEventEntity;
import dev.bs2mc.map.MapLayout;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.function.Predicate;

/** Resolve both the initial formation and later 335 arrivals on the original side of the fight. */
record BattleFooting(ServerLevel level, MapLayout map, int event, Vec3 origin) {
    static BattleFooting at(ServerLevel level, MapLayout map, int event, Vec3 anchor, Vec3 player) {
        // A player can round a corner during the alert. Keep the formation on the patrol's side,
        // except when the anchor itself is inside a wall or railing and cannot seed a clear ray.
        var middle = AABB.ofSize(anchor.add(0, 1, 0), 0.1, 1.8, 0.1);
        var footing = new BattleFooting(level, map, event, anchor);
        var below = BlockPos.containing(anchor.add(0, -0.5, 0));
        var source = MapEvents.live(map.mapId(), event);
        boolean clear = footing.supports(below) && level.noBlockCollision(null, middle)
                && level.getEntitiesOfClass(MapEventEntity.class, middle,
                e -> e != source && e.blocksDoorRay()).isEmpty();
        return clear ? footing : new BattleFooting(level, map, event, player);
    }

    Vec3 find(Bs2Enemy enemy, Vec3 wanted, List<Bs2Enemy> troop) {
        return find(enemy, wanted, troop, at -> true);
    }

    Vec3 find(Bs2Enemy enemy, Vec3 wanted, List<Bs2Enemy> troop, Predicate<Vec3> preferred) {
        // Preserve every valid formation. Only search between its original grid points
        // before the last resort of stacking a reinforcement on another living member.
        for (int pass = 0; pass < 2; pass++) {
            Vec3 at = nearby(enemy, wanted, 8, preferred, pass != 0);
            if (at == null && !wanted.equals(origin)) at = nearby(enemy, origin, 4, preferred, pass != 0);
            if (at != null) return at;
        }
        // In a packed corridor prefer sharing a troop member's spot to dropping a member.
        // Recheck with the new body's dimensions: the first one may be smaller or in midair.
        for (var other : troop) {
            if (!other.isAlive()) continue;
            Vec3 at = check(enemy, other.getX(), other.getZ(), troop);
            if (at != null) return at;
        }
        return null;
    }

    /** A full-sized Dinah needs floor and headroom for the entire rotating painting.
     * Check the actual deck instead of assuming a particular revision of map 175. */
    void fitDinah(Bs2Enemy enemy, Vec3 at) {
        if (map.mapId() != 175) return;
        var room = AABB.ofSize(at.add(0, enemy.pictureHeight() / 2, 0),
                enemy.pictureWidth(), enemy.pictureHeight(), enemy.pictureWidth());
        enemy.fitDinahInPassage(supported(room, (int) Math.floor(at.y - .05))
                && level.noBlockCollision(enemy, room));
    }

    private Vec3 nearby(Bs2Enemy enemy, Vec3 center, int radius, Predicate<Vec3> preferred, boolean gaps) {
        Vec3 fallback = gaps ? null : check(enemy, center.x, center.z, List.of());
        if (fallback != null && preferred.test(fallback)) return fallback;
        // Wide bodies use block seams. Small ones also fit in a single block.
        var start = BlockPos.containing(center.add(0.5, 0, 0.5));
        int standard = enemy.getBbWidth() <= 1 ? 2 : 1;
        for (var p : BlockPos.withinManhattan(start, radius, 0, radius)) {
            for (int i = gaps ? standard : 0; i < (gaps ? 4 : standard); i++) {
                // A one-block aisle may only have room on a seam along its length.
                double dx = i == 1 || i == 2 ? 0.5 : 0;
                double dz = i == 1 || i == 3 ? 0.5 : 0;
                Vec3 at = check(enemy, p.getX() + dx, p.getZ() + dz, List.of());
                if (at == null) continue;
                if (preferred.test(at)) return at;
                if (fallback == null) fallback = at;
            }
        }
        return fallback;
    }

    /** Keep a full-body landing for each pursuer. A lower mapped floor is a descent, not a fall. */
    Vec3 track(Bs2Enemy enemy, Vec3 safe, List<Bs2Enemy> troop) {
        Vec3 now = enemy.position();
        if (safe.equals(now)) return safe;
        int x = map.cellX(enemy.getBlockX()), y = map.cellY(enemy.getBlockZ());
        int top = map.top(x, y);
        boolean onMap = map.tops().length == 0 ? Math.abs(now.y - safe.y) <= MapLayout.BLOCKS
                : top != MapLayout.NO_TOP && Math.abs(now.y - top - 1) < 0.01;
        if (enemy.onGround() && onMap
                && supported(enemy.getBoundingBox(), enemy.getBlockY() - 1)) return now;
        // A ledge exactly one tile below the deck can catch a falling mob indefinitely.
        if (now.y > safe.y - MapLayout.BLOCKS || top != MapLayout.NO_TOP && now.y > top + 1 - MapLayout.BLOCKS)
            return safe;

        // Knockback can put a live member under the bridge. Do not heal, restart its page or
        // finish a windup at the old coordinates. The last spot may have been occupied meanwhile.
        var landing = new BattleFooting(level, map, event, safe).find(enemy, safe, troop);
        if (landing == null) return null;
        enemy.cancelWindup();
        enemy.resetFallDistance();
        enemy.setDeltaMovement(Vec3.ZERO);
        enemy.teleportTo(landing.x, landing.y, landing.z);
        PerformanceLog.record("story_enemy_rescue", "map=%d event=%d enemy=%d tick=%d from=%d,%d cell=%d,%d drop=%.2f",
                map.mapId(), event, enemy.enemyId(), level.getGameTime(), x, y,
                map.cellX(enemy.getBlockX()), map.cellY(enemy.getBlockZ()), safe.y - now.y);
        return landing;
    }

    private boolean supported(AABB box, int top) {
        // An exported tile samples only its NW column. Check every block under the actual footprint.
        for (var p : BlockPos.betweenClosed(BlockPos.containing(box.minX, top, box.minZ),
                BlockPos.containing(box.maxX - 1e-6, top, box.maxZ - 1e-6))) {
            if (!supports(p)) return false;
        }
        return true;
    }

    private boolean supports(BlockPos p) {
        if (!map.covers(p.getX(), p.getZ()) || !level.isLoaded(p)) return false;
        var floor = level.getBlockState(p);
        return !floor.is(Bs2Mc.SHUT.get()) && !floor.is(Bs2Mc.STANDEE.get()) && floor.isCollisionShapeFullBlock(level, p);
    }

    private int top(int x, int y) {
        int base = (int) Math.floor(origin.y) - 1;
        if (map.tops().length == 0) return base; // old saves
        int top = map.top(x, y);
        return top != MapLayout.NO_TOP && Math.abs(top - base) <= MapLayout.BLOCKS ? top : MapLayout.NO_TOP;
    }

    // VR collision.js checks both sides of each edge. Also check the real deck: a chest-high
    // block ray alone can see straight over a missing plank, low parapet or stale exported height.
    private final class Deck {
        private final StoryData.Passage passage = StoryData.passage(map.mapId());
        private int x = map.cellX((int) Math.floor(origin.x)), y = map.cellY((int) Math.floor(origin.z));

        private boolean open(int x, int y, int dir) {
            return passage == null || passage.passable(x, y, dir) || StoryData.region(map.mapId(), x, y) == 50;
        }

        private Boolean blocked(BlockPos p) {
            int nx = map.cellX(p.getX()), ny = map.cellY(p.getZ());
            if (nx != x) {
                int dir = nx > x ? 6 : 4;
                if (!open(x, y, dir) || !open(nx, y, 10 - dir)) return true;
                x = nx;
            }
            if (ny != y) {
                int dir = ny > y ? 2 : 8;
                if (!open(x, y, dir) || !open(x, ny, 10 - dir)) return true;
                y = ny;
            }
            int top = top(x, y);
            if (top == MapLayout.NO_TOP || !supports(p.atY(top))) return true;
            var above = p.atY(top + 1);
            return level.getBlockState(above).getCollisionShape(level, above).isEmpty() ? null : Boolean.TRUE;
        }
    }

    private Vec3 check(Bs2Enemy enemy, double x, double z, List<Bs2Enemy> share) {
        int top = top(map.cellX((int) Math.floor(x)), map.cellY((int) Math.floor(z)));
        if (top == MapLayout.NO_TOP) return null;
        Vec3 feet = new Vec3(x, top + 1, z);
        AABB box = enemy.getDimensions(enemy.getPose()).makeBoundingBox(feet);
        if (!supported(box, top)) return null;
        if (!level.noBlockCollision(enemy, box) || !level.noBorderCollision(enemy, box)) return null;
        // The event is replaced by the troop and may still be solid until the next MapEvents refresh.
        var source = MapEvents.live(map.mapId(), event);
        if (!level.getEntities(enemy, box, e -> e != source && !e.isSpectator() && e.isAlive()
                && (enemy.canCollideWith(e) || e instanceof LivingEntity && !share.contains(e))).isEmpty()) return null;
        var from = origin.add(0, 1, 0);
        var to = feet.add(0, 1, 0);
        // Trim the endpoints so the grid walk does not include blocks beyond a seam.
        if (BlockGetter.traverseBlocks(from.lerp(to, 1e-5), to.lerp(from, 1e-5), new Deck(), Deck::blocked, d -> false))
            return null;
        var ray = new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, enemy);
        if (level.clip(ray).getType() != HitResult.Type.MISS) return null;
        // Closed event doors are entities and do not participate in the block ray.
        return MapEventEntity.doorDistance(level, from, to, source) == Double.POSITIVE_INFINITY ? feet : null;
    }
}
