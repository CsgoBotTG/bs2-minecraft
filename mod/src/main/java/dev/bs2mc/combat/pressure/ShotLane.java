package dev.bs2mc.combat.pressure;

import dev.bs2mc.combat.AttackZone;
import dev.bs2mc.combat.BossMoves;
import dev.bs2mc.combat.Moves;
import dev.bs2mc.entity.Bs2Enemy;
import dev.bs2mc.entity.MapEventEntity;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** Direct fire keeps the marked origin. Cover at muzzle height can differ from eye-level sight on stairs. */
public final class ShotLane {
    private ShotLane() {}

    public static boolean direct(BossMoves.Family family) {
        return switch (family) {
            case THRUST, GRAB, VOLLEY, STAR_SPIN -> true;
            default -> false;
        };
    }

    public static boolean tracks(Moves.Plan plan, double time, boolean lockCertain) {
        if (plan == null) return false;
        if (plan.onTarget()) return plan.follow() || (plan.lockAt() >= 0 && time > plan.lockAt());
        if (plan.certain() && !lockCertain) return true;
        return (plan.shot() || plan.certain()) && time > Moves.SHOT_LOCK;
    }

    public static AttackZone limit(AttackZone zone, double clear) {
        return clear >= zone.radius() ? zone
                : AttackZone.line(zone.x(), zone.z(), zone.aim(), Math.max(0, clear), zone.width());
    }

    public static AttackZone clip(ServerLevel level, Bs2Enemy enemy, AttackZone zone, double feet) {
        double dx = Math.cos(zone.aim()) * zone.radius(), dz = Math.sin(zone.aim()) * zone.radius();
        return limit(zone, clear(level, enemy, zone, feet, dx, dz));
    }

    /** A player at the side of a wide line may have separate cover. */
    public static boolean reaches(ServerLevel level, Bs2Enemy enemy, AttackZone zone, double feet, Player target) {
        double dx = target.getX() - zone.x(), dz = target.getZ() - zone.z();
        return clear(level, enemy, zone, feet, dx, dz) + target.getBbWidth() * .5 >= Math.hypot(dx, dz);
    }

    private static double clear(ServerLevel level, Bs2Enemy enemy, AttackZone zone, double feet, double dx, double dz) {
        Vec3 from = new Vec3(zone.x(), feet + enemy.getBbHeight() * .6, zone.z());
        Vec3 to = from.add(dx, 0, dz);
        var hit = level.clip(new ClipContext(from, to, ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, enemy));
        Vec3 end = hit.getType() == HitResult.Type.MISS ? to : hit.getLocation();
        return Math.min(end.distanceTo(from), MapEventEntity.doorDistance(level, from, end));
    }
}
