package dev.bs2mc.entity;

import java.util.List;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.navigation.GroundPathNavigation;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.PathNavigationRegion;
import net.minecraft.world.level.pathfinder.PathFinder;
import net.minecraft.world.level.pathfinder.PathType;
import net.minecraft.world.level.pathfinder.PathfindingContext;
import net.minecraft.world.level.pathfinder.WalkNodeEvaluator;

/** The map's solid event sprites are entities. Vanilla ground paths only see blocks. */
final class PatrolNavigation extends GroundPathNavigation {
    PatrolNavigation(Bs2Enemy enemy, Level level) {
        super(enemy, level);
    }

    @Override
    protected PathFinder createPathFinder(int maxVisitedNodes) {
        nodeEvaluator = new EventNodes();
        return new PathFinder(nodeEvaluator, maxVisitedNodes);
    }

    @Override
    public void tick() {
        // A door can close after this path was built. Vanilla limits recomputations to one per second.
        if (mob.horizontalCollision && !isDone() && !hasDelayedRecomputation && mob instanceof Bs2Enemy enemy && enemy.patrol()
                && !level.getEntitiesOfClass(MapEventEntity.class, mob.getBoundingBox().inflate(0.01, 0, 0.01),
                        mob::canCollideWith).isEmpty()) recomputePath();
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
