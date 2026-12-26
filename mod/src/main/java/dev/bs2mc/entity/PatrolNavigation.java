package dev.bs2mc.entity;

import dev.bs2mc.map.MapLayout;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.navigation.GroundPathNavigation;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.PathNavigationRegion;
import net.minecraft.world.level.pathfinder.Node;
import net.minecraft.world.level.pathfinder.PathFinder;
import net.minecraft.world.level.pathfinder.PathType;
import net.minecraft.world.level.pathfinder.PathfindingContext;
import net.minecraft.world.level.pathfinder.WalkNodeEvaluator;
import net.minecraft.world.phys.Vec3;

/** The map's solid event sprites are entities. Vanilla ground paths only see blocks. */
final class PatrolNavigation extends GroundPathNavigation {
    PatrolNavigation(Bs2Enemy enemy, Level level) {
        super(enemy, level);
    }

    /** Invert Path.getEntityPosAtNode. A two-block body stands on a seam, not a block centre. */
    static BlockPos nodeAt(Vec3 feet, float width) {
        double offset = ((int) (width + 1F) - 1) * 0.5;
        return BlockPos.containing(feet.x - offset, feet.y, feet.z - offset);
    }

    /** One formation slot per member. A temporary obstruction may require another walk. */
    static final class Post {
        private final Vec3 home;
        private int attempts, retryAt;

        Post(Vec3 home) { this.home = home; }

        void leave() {
            attempts = 4;
            retryAt = 0;
        }

        boolean ready(Vec3 feet, int tick) {
            if (attempts == 0 || tick < retryAt) return false;
            if (feet.distanceToSqr(home) <= 1) arrive();
            return attempts > 0;
        }

        void arrive() { attempts = 0; }

        boolean near(Vec3 feet) { return feet.distanceToSqr(home) <= MapLayout.BLOCKS * MapLayout.BLOCKS; }

        boolean occupiedBy(Post other, Vec3 feet) {
            return other != null && other != this && home.equals(other.home) && feet.distanceToSqr(home) <= 1;
        }

        BlockPos destination(float width) { return nodeAt(home, width); }

        void finishedPath(int tick) {
            if (attempts > 0) attempts--;
            retryAt = tick + 20;
        }
    }

    @Override
    protected PathFinder createPathFinder(int maxVisitedNodes) {
        nodeEvaluator = new EventNodes();
        return new PathFinder(nodeEvaluator, maxVisitedNodes);
    }

    @Override
    protected double getGroundY(Vec3 target) {
        double floor = super.getGroundY(target);
        if (mob.getBbWidth() < 1F || !(mob instanceof Bs2Enemy enemy) || !enemy.patrol()) return floor;
        return wideGroundY(mob.getY(), target.y, floor, mob.maxUpStep());
    }

    static double wideGroundY(double feet, double node, double floor, float step) {
        // On 34 and 57 the north half of a wide node can be a full stair higher than
        // its centre column. MoveControl must see that rise to climb it.
        return node > feet && node - floor > step ? node : floor;
    }

    static boolean againstRiser(Vec3 feet, Vec3 node, float width, float step) {
        double rise = node.y - feet.y;
        if (width >= 1F || rise <= step || rise > 1) return false;
        double dx = node.x - feet.x, dz = node.z - feet.z;
        // MoveControl jumps within a one-block circle. When pushed sideways by another
        // member, a narrow body can touch the next block just outside that circle.
        return dx * dx + dz * dz >= 1 && Math.max(Math.abs(dx), Math.abs(dz)) <= 0.5 + width * 0.5 + 1e-6;
    }

    @Override
    public void tick() {
        if (mob.horizontalCollision && !isDone() && !hasDelayedRecomputation && mob instanceof Bs2Enemy enemy && enemy.patrol()) {
            // A door can close after this path was built. Vanilla limits recomputations to one per second.
            if (!level.getEntitiesOfClass(MapEventEntity.class, mob.getBoundingBox().inflate(0.01, 0, 0.01),
                    mob::canCollideWith).isEmpty()) recomputePath();
            else if (mob.onGround() && againstRiser(mob.position(), path.getNextEntityPos(mob), mob.getBbWidth(), mob.maxUpStep()))
                mob.getJumpControl().jump();
        }
        super.tick();
    }

    @Override
    public void stop() {
        super.stop();
        // Do not resurrect a delayed path after losing the target or starting a swing.
        hasDelayedRecomputation = false;
    }

    private static final class EventNodes extends WalkNodeEvaluator {
        private List<MapEventEntity> events = List.of();

        @Override
        public void prepare(PathNavigationRegion region, Mob mob) {
            super.prepare(region, mob);
            // One local query per path, never per node. A low body the mob can step over stays passable.
            if (mob instanceof Bs2Enemy enemy && enemy.patrol())
                events = mob.level().getEntitiesOfClass(MapEventEntity.class,
                        mob.getBoundingBox().inflate(mob.getAttributeValue(Attributes.FOLLOW_RANGE)), mob::canCollideWith);
        }

        @Override
        public void done() {
            events = List.of();
            super.done();
        }

        @Override
        public Node getStart() {
            // Starting at floor(x,z) steers a wide patrol a block right and down on every replan.
            if (entityWidth > 1 && mob instanceof Bs2Enemy enemy && enemy.patrol() && mob.onGround() && !mob.isInLiquid()) {
                var start = nodeAt(mob.position().add(0, 0.5, 0), mob.getBbWidth());
                if (canStartAt(start)) return getStartNode(start);
            }
            return super.getStart();
        }

        @Override
        public PathType getPathTypeOfMob(PathfindingContext context, int x, int y, int z, Mob mob) {
            if (!events.isEmpty()) {
                // Path.getEntityPosAtNode offsets wide mobs by half their occupied grid width.
                double cx = x + entityWidth * 0.5, cz = z + entityDepth * 0.5, r = mob.getBbWidth() * 0.5;
                for (var event : events) {
                    if (event.getBoundingBox().intersects(cx - r, y + mob.maxUpStep(), cz - r,
                            cx + r, y + mob.getBbHeight(), cz + r)) return PathType.FENCE;
                }
            }
            return super.getPathTypeOfMob(context, x, y, z, mob);
        }
    }
}
