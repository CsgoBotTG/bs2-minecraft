package dev.bs2mc.combat.pressure;

import dev.bs2mc.entity.Bs2Enemy;
import dev.bs2mc.entity.MapEventEntity;
import java.util.function.Function;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** Per-goal side path. Losing visibility or the target must release it to the regular pursuit immediately. */
public final class FlankPath {
    private long nextCheck;
    private int targetId;
    private Vec3 center;
    private Path path;
    private boolean shooting;

    public void clear(Bs2Enemy enemy) {
        if (path != null && enemy.getNavigation().getPath() == path) enemy.getNavigation().stop();
        path = null;
    }

    /** Start once after recovery. A moving target aborts the step instead of triggering another path search. */
    public boolean withdraw(ServerLevel level, Bs2Enemy enemy, LivingEntity target, double reach,
                            Function<Vec3, BlockPos> nodeAt, boolean start) {
        if (!start) return path != null && targetId == target.getId() && center.distanceToSqr(target.position()) < 2.25
                && enemy.getNavigation().getPath() == path && !enemy.getNavigation().isDone();
        clear(enemy);
        targetId = target.getId();
        center = target.position();
        shooting = true;
        nextCheck = 0;
        var self = member(enemy);
        return tryPath(level, enemy, target, reach, 1, nodeAt, GroupApproach.withdraw(self, false))
                || tryPath(level, enemy, target, reach, 1, nodeAt, GroupApproach.withdraw(self, true));
    }

    public boolean escape(ServerLevel level, Bs2Enemy enemy, LivingEntity target, Function<Vec3, BlockPos> nodeAt) {
        clear(enemy);
        targetId = target.getId();
        center = target.position();
        nextCheck = 0;
        shooting = true;
        var self = member(enemy);
        for (int attempt = 0; attempt < 3; attempt++) {
            var slot = EscapeStep.destination(self, attempt);
            if (tryPath(level, enemy, target, 10, 1, nodeAt, slot)) return true;
        }
        return false;
    }

    /** Separate from formation slots. A reversal invalidates the path immediately, even during the retry delay. */
    public boolean intercept(ServerLevel level, Bs2Enemy enemy, LivingEntity target, double reach, double speed,
                             Function<Vec3, BlockPos> nodeAt, GroupApproach.Slot slot) {
        var nav = enemy.getNavigation();
        long now = level.getGameTime();
        if (slot == null) {
            clear(enemy);
            return false;
        }
        if (now < nextCheck && targetId == target.getId()) {
            if (path == null || nav.getPath() != path || nav.isDone()) return false;
            nav.setSpeedModifier(speed);
            return true;
        }
        clear(enemy);
        center = target.position();
        targetId = target.getId();
        nextCheck = now + 5;
        return tryPath(level, enemy, target, reach, speed, nodeAt, slot);
    }

    public boolean move(ServerLevel level, Bs2Enemy enemy, LivingEntity target, double reach, double speed, boolean blockedShot,
                        Function<Vec3, BlockPos> nodeAt) {
        var nav = enemy.getNavigation();
        long now = level.getGameTime();
        if (center != null && shooting == blockedShot && targetId == target.getId() && now < nextCheck
                && center.distanceToSqr(target.position()) < 2.25) {
            if (path == null || nav.getPath() != path || nav.isDone()) return false;
            nav.setSpeedModifier(speed);
            return true;
        }
        clear(enemy);
        targetId = target.getId();
        center = target.position();
        nextCheck = now + 10;
        shooting = blockedShot;
        var self = member(enemy);
        if (blockedShot) {
            return tryPath(level, enemy, target, reach, speed, nodeAt, GroupApproach.firingPosition(self, false))
                    || tryPath(level, enemy, target, reach, speed, nodeAt, GroupApproach.firingPosition(self, true));
        }
        var peers = level.getEntitiesOfClass(Bs2Enemy.class, target.getBoundingBox().inflate(9, 1, 9),
                e -> e != enemy && e.isAlive() && !e.isBoss() && e.getTarget() == target
                        && e.getId() < enemy.getId() && Math.abs(e.getY() - target.getY()) < 0.5
                        && e.getSensing().hasLineOfSight(target));
        if (peers.isEmpty()) return false;

        var members = peers.stream().map(this::member).toList();
        return tryPath(level, enemy, target, reach, speed, nodeAt, GroupApproach.flank(self, members, reach))
                || tryPath(level, enemy, target, reach, speed, nodeAt, GroupApproach.flank(self, members, reach, true));
    }

    private boolean tryPath(ServerLevel level, Bs2Enemy enemy, LivingEntity target, double reach, double speed,
                            Function<Vec3, BlockPos> nodeAt, GroupApproach.Slot slot) {
        if (slot == null) return false;
        var node = nodeAt.apply(center.add(slot.x(), 0, slot.z()));
        var nav = enemy.getNavigation();
        var route = nav.createPath(node, 0);
        if (route == null || !route.canReach() || route.getNodeCount() < 2
                || route.getNodeCount() > (shooting ? 5 : enemy.distanceTo(target) + 4)) return false;
        var end = route.getEntityPosAtNode(enemy, route.getNodeCount() - 1);
        if (Math.hypot(end.x - center.x, end.z - center.z) > reach || enemy.distanceToSqr(end) < 1) return false;
        // Test the exact same horizontal line the shot uses at release, including closed event doors.
        var from = end.add(0, enemy.getBbHeight() * 0.6, 0);
        var to = new Vec3(center.x, from.y, center.z);
        if (level.clip(new ClipContext(from, to, ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, enemy))
                .getType() != HitResult.Type.MISS || Double.isFinite(MapEventEntity.doorDistance(level, from, to)))
            return false;
        if (enemy.arenaRadius() > 0 && Math.hypot(end.x - enemy.arenaCenter().x, end.z - enemy.arenaCenter().z)
                > enemy.arenaRadius() - enemy.getBbWidth() * 0.5) return false;
        var box = enemy.getDimensions(enemy.getPose()).makeBoundingBox(end);
        if (!level.noCollision(enemy, box) || !level.getEntitiesOfClass(LivingEntity.class, box,
                e -> e != enemy && e.isAlive() && !e.isSpectator()).isEmpty()) return false;
        // Keep ordinary pathfinding on stairs, bridges with missing support, and paths through the player.
        for (int i = 1; i < route.getNodeCount(); i++) {
            var feet = route.getEntityPosAtNode(enemy, i);
            if (Math.abs(feet.y - enemy.getY()) > 0.25 || feet.distanceToSqr(center) < 1) return false;
            var body = enemy.getDimensions(enemy.getPose()).makeBoundingBox(feet);
            for (var below : BlockPos.betweenClosed(BlockPos.containing(body.minX, feet.y - 0.1, body.minZ),
                    BlockPos.containing(body.maxX - 1e-6, feet.y - 0.1, body.maxZ - 1e-6))) {
                if (!level.isLoaded(below) || !level.getBlockState(below).isCollisionShapeFullBlock(level, below))
                    return false;
            }
        }
        if (!nav.moveTo(route, speed)) return false;
        path = nav.getPath();
        return true;
    }

    private GroupApproach.Member member(Bs2Enemy enemy) {
        return new GroupApproach.Member(enemy.getId(), enemy.getX() - center.x, enemy.getZ() - center.z);
    }
}
