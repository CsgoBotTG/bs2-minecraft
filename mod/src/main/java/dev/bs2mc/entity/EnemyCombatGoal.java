package dev.bs2mc.entity;

import dev.bs2mc.combat.AttackZone;
import dev.bs2mc.combat.Formula;
import dev.bs2mc.combat.Moves;
import dev.bs2mc.combat.PlayerCombat;
import dev.bs2mc.data.Bs2Game;
import dev.bs2mc.data.EnemyData;
import dev.bs2mc.data.SkillData;
import java.util.EnumSet;
import java.util.List;
import java.util.Random;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * The enemy's side of the fight, the VR mod's (combat/enemies.js updateEnemy): close in; within reach pick an action
 * by its rating, wind it up with its area laid on the floor (the telegraph: step out of it, guard it, dodge it or
 * break it), strike everyone still inside, sometimes go on with another blow or two, get its breath back, again.
 * A Break ({@link Bs2Enemy#breakEnemy}) or a guard ends the wind-up; their timers run here as well.
 */
public class EnemyCombatGoal extends Goal {
    private static final double DT = 0.05;                  // one tick, in seconds
    private static final float M = Bs2Enemy.BLOCKS_PER_METER;
    /** At most this many enemies wind up at one player at once (VR: attacking < 2). */
    private static final int MAX_ATTACKERS = 2;
    /** Telegraph colours: a blow a guard holds; one it does not (heavy, a spell on the floor); a sure hit. */
    private static final int RED = 0xFF3020, PINK = 0xFF5FD0, PURPLE = 0x9A4CFF;

    private final Bs2Enemy enemy;
    private final Random rnd = new Random();
    private int repath;

    public EnemyCombatGoal(Bs2Enemy enemy) {
        this.enemy = enemy;
        this.setFlags(EnumSet.of(Goal.Flag.MOVE, Goal.Flag.LOOK, Goal.Flag.JUMP));
    }

    private boolean targetOk() {
        LivingEntity t = enemy.getTarget();
        return t != null && t.isAlive() && !(t instanceof Player p && (p.isSpectator() || p.isCreative()));
    }

    @Override
    public boolean canUse() {
        return targetOk() || enemy.phase() != Bs2Enemy.Phase.CHASE;
    }

    @Override
    public boolean canContinueToUse() {
        return canUse();
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }

    @Override
    public void stop() {
        enemy.getNavigation().stop();
    }

    @Override
    public void tick() {
        if (!(enemy.level() instanceof ServerLevel level)) return;
        LivingEntity target = targetOk() ? enemy.getTarget() : null;
        enemy.timer -= DT;
        switch (enemy.phase()) {
            case CHASE -> chase(level, target);
            case WINDUP -> windup(level, target);
            default -> {                                     // RECOVER, STAGGER, GUARD: wait it out
                enemy.getNavigation().stop();
                if (enemy.timer <= 0) {
                    enemy.setPhase(Bs2Enemy.Phase.CHASE);
                    enemy.cooldown = 0.5 + rnd.nextDouble();
                }
            }
        }
    }

    // ---- closing in -----------------------------------------------------------------------------------------

    private void chase(ServerLevel level, LivingEntity target) {
        if (target == null) return;
        enemy.cooldown -= DT;
        enemy.getLookControl().setLookAt(target, 30.0F, 30.0F);
        double body = enemy.getBbWidth() / 2.0;
        double dist = Math.hypot(target.getX() - enemy.getX(), target.getZ() - enemy.getZ());
        double reach = body + (1.8 + preferredRange()) * M;
        double strike = enemy.isBoss() ? Math.max(reach, body + 4.5 * M) : reach;
        if (enemy.cooldown <= 0 && dist < strike + 0.3 * M && enemy.hasLineOfSight(target) && attackersOn(level, target) < MAX_ATTACKERS) {
            begin(level, target, chooseSkill());
            return;
        }
        if (dist > reach - 0.2 * M) {
            if (--repath <= 0) {
                enemy.getNavigation().moveTo(target, 1.0);
                repath = 10;
            }
        } else {
            enemy.getNavigation().stop();
        }
    }

    /** One that shoots keeps 4.5 m off (VR preferredRange). */
    private double preferredRange() {
        for (EnemyData.Action a : enemy.actions()) if (Moves.style(skill(a.skillId())) == Moves.Style.PROJECTILE) return 4.5;
        return 0;
    }

    private int attackersOn(ServerLevel level, LivingEntity target) {
        return level.getEntitiesOfClass(Bs2Enemy.class, target.getBoundingBox().inflate(32),
                e -> e != enemy && e.getTarget() == target && e.phase() == Bs2Enemy.Phase.WINDUP).size();
    }

    private static SkillData skill(int id) {
        SkillData s = Bs2Game.skill(id);
        return s != null ? s : Moves.PLAIN_ATTACK;
    }

    /** VX Ace's choice by rating, among the actions whose condition holds (only "always" and HP% are checked: TODO the rest). */
    private SkillData chooseSkill() {
        List<EnemyData.Action> all = enemy.actions();
        java.util.ArrayList<EnemyData.Action> ok = new java.util.ArrayList<>();
        double hp = enemy.getHealth() / enemy.getMaxHealth();
        for (EnemyData.Action a : all) {
            if (a.conditionType() == 2 && (hp < a.param1() || hp > a.param2())) continue;
            ok.add(a);
        }
        if (ok.isEmpty()) return skill(1);
        int[] ratings = ok.stream().mapToInt(EnemyData.Action::rating).toArray();
        return skill(ok.get(Moves.pickAction(ratings, rnd)).skillId());
    }

    // ---- winding up -------------------------------------------------------------------------------------------

    void begin(ServerLevel level, LivingEntity target, SkillData s) {
        enemy.skill = s;
        enemy.style = Moves.style(s);
        enemy.comboStep = 0;
        enemy.getNavigation().stop();
        switch (enemy.style) {
            case WAIT -> {                                   // VX Ace's "wait and see": its turn passes
                enemy.setPhase(Bs2Enemy.Phase.RECOVER);
                enemy.timer = 0.8;
                return;
            }
            case GUARD -> {
                enemy.setPhase(Bs2Enemy.Phase.GUARD);
                enemy.timer = 1.6;
                level.playSound(null, enemy.getX(), enemy.getY(), enemy.getZ(), SoundEvents.ARMOR_EQUIP_IRON.value(), SoundSource.HOSTILE, 1.0F, 0.8F);
                return;
            }
            default -> { }
        }
        int agi = enemy.params()[6];
        enemy.plan = Moves.plan(s, enemy.style, enemy.isBoss(), enemy.getBbWidth() / 2.0 / M);
        enemy.timer0 = Moves.windupTime(s, enemy.style, agi) * Moves.beat(enemy.plan, false, rnd);
        startWindup(level, target);
    }

    private void startWindup(ServerLevel level, LivingEntity target) {
        enemy.timer = enemy.timer0;
        enemy.windupAge = 0;
        enemy.aim = Math.atan2(target.getZ() - enemy.getZ(), target.getX() - enemy.getX());
        enemy.zone = zone(level, target);
        enemy.setPhase(Bs2Enemy.Phase.WINDUP);
    }

    /** The plan laid on the floor, in blocks: where the enemy stands now (or the target, for a spell on the floor). */
    private AttackZone zone(ServerLevel level, LivingEntity target) {
        Moves.Plan p = enemy.plan;
        if (p == null) return null;
        double r = p.radius() * M;
        return switch (p.shape()) {
            case SECTOR -> AttackZone.sector(enemy.getX(), enemy.getZ(), enemy.aim, r, p.half());
            case CIRCLE -> p.onTarget() && target != null ? AttackZone.circle(target.getX(), target.getZ(), r)
                    : AttackZone.circle(enemy.getX(), enemy.getZ(), r);
            case LINE -> AttackZone.line(enemy.getX(), enemy.getZ(), enemy.aim, clearRun(level, enemy.aim, r), p.width() * M);
        };
    }

    /** How far a shot flies before a wall stops it (blocks, at most {@code max}). */
    private double clearRun(ServerLevel level, double aim, double max) {
        Vec3 from = new Vec3(enemy.getX(), enemy.getY() + enemy.getBbHeight() * 0.6, enemy.getZ());
        Vec3 to = from.add(Math.cos(aim) * max, 0, Math.sin(aim) * max);
        var hit = level.clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, enemy));
        return hit.getType() == HitResult.Type.MISS ? max : Math.max(0.5, hit.getLocation().distanceTo(from));
    }

    private void windup(ServerLevel level, LivingEntity target) {
        enemy.getNavigation().stop();
        enemy.windupAge += DT;
        Moves.Plan p = enemy.plan;
        // a sure hit keeps turning to the player; a shot's line too, until it flies
        if (target != null && p != null && (p.certain() || p.shot())) {
            enemy.aim = Math.atan2(target.getZ() - enemy.getZ(), target.getX() - enemy.getX());
            enemy.zone = zone(level, target);
        }
        double lookX = enemy.getX() + Math.cos(enemy.aim) * 4, lookZ = enemy.getZ() + Math.sin(enemy.aim) * 4;
        enemy.getLookControl().setLookAt(lookX, enemy.getEyeY(), lookZ, 30.0F, 30.0F);
        if (enemy.tickCount % 2 == 0) telegraph(level);
        if (enemy.timer > 0) return;
        strike(level);
        if (enemy.phase() != Bs2Enemy.Phase.WINDUP) return;     // (something ended it)
        if (!chainNext(level, target)) {
            enemy.setPhase(Bs2Enemy.Phase.RECOVER);
            enemy.timer = 0.55 + rnd.nextDouble() * 0.4;
            enemy.plan = null;
            enemy.zone = null;
        }
    }

    /** A string of blows: after a plain melee blow now and then one or two more, each laid where the player is now. */
    private boolean chainNext(ServerLevel level, LivingEntity target) {
        Moves.Plan p = enemy.plan;
        if (target == null || enemy.style != Moves.Style.MELEE || p == null || p.certain() || p.heavy()) {
            enemy.comboStep = 0;
            return false;
        }
        if (enemy.comboStep == 0) enemy.comboLen = Moves.comboLength(enemy.params()[6], rnd);
        if (++enemy.comboStep >= enemy.comboLen) {
            enemy.comboStep = 0;
            return false;
        }
        enemy.timer0 = (0.42 + rnd.nextDouble() * 0.18) * Moves.beat(p, true, rnd);
        startWindup(level, target);
        return true;
    }

    // ---- the blow ---------------------------------------------------------------------------------------------

    private void strike(ServerLevel level) {
        SkillData s = enemy.skill;
        Moves.Plan p = enemy.plan;
        int[] me = enemy.params();
        if (enemy.style == Moves.Style.HEAL) {
            Formula f = Formula.parse(s.formula());
            double v = f == null ? 0 : Math.max(0, f.eval(me, me));
            enemy.heal((float) (v * Bs2Enemy.STAT_SCALE));
            level.sendParticles(ParticleTypes.HAPPY_VILLAGER, enemy.getX(), enemy.getY() + enemy.getBbHeight() * 0.5, enemy.getZ(), 12, 0.4, 0.6, 0.4, 0);
            return;
        }
        AttackZone z = enemy.zone;
        if (p == null || z == null) return;                  // a buff / debuff: TODO states
        double y = floorY(p);
        strikeEffects(level, p, z, y);
        double reach = z.radius() + 2;
        AABB box = new AABB(z.x() - reach, y - 2, z.z() - reach, z.x() + reach, y + enemy.getBbHeight() + 2, z.z() + reach);
        for (Player pl : level.getEntitiesOfClass(Player.class, box, pl -> pl.isAlive() && !pl.isSpectator())) {
            if (!z.contains(pl.getX(), pl.getZ(), pl.getBbWidth() / 2.0)) continue;
            int[] hero = Bs2Game.heroParams(Bs2Game.REFERENCE_LEVEL);
            float dmg = (float) (rawDamage(s, me, hero) * p.hits() / hero[0] * pl.getMaxHealth());
            PlayerCombat.takeBlow(level, pl, enemy, dmg, p.blockable(), p.certain());
        }
    }

    /** The skill's formula against the hero, with its random spread (VX Ace: ± variance %); HP damage only. */
    private double rawDamage(SkillData s, int[] user, int[] target) {
        if (s.damageType() != 1 && s.damageType() != 5) return 0;  // MP damage, recovery: TODO
        Formula f = Formula.parse(s.formula());
        if (f == null) f = Formula.parse(Moves.PLAIN_ATTACK.formula());
        double v = Math.max(0, f.eval(user, target));
        double spread = Math.abs(v) * s.variance() / 100.0;
        return Math.max(0, v + (rnd.nextDouble() * 2 - 1) * spread);
    }

    private double floorY(Moves.Plan p) {
        LivingEntity t = enemy.getTarget();
        return (p.onTarget() && t != null ? t.getY() : enemy.getY()) + 0.1;
    }

    private void strikeEffects(ServerLevel level, Moves.Plan p, AttackZone z, double y) {
        switch (z.shape()) {
            case SECTOR -> {
                for (int i = 0; i < 5; i++) {
                    double a = z.aim() + (i - 2) * z.half() / 2.5, d = Math.min(z.radius(), 2.5);
                    level.sendParticles(ParticleTypes.SWEEP_ATTACK, z.x() + Math.cos(a) * d, y + 1.0, z.z() + Math.sin(a) * d, 1, 0, 0, 0, 0);
                }
                level.playSound(null, enemy.getX(), enemy.getY(), enemy.getZ(), SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.HOSTILE, 1.0F, p.heavy() ? 0.6F : 0.9F);
            }
            case CIRCLE -> {
                level.sendParticles(ParticleTypes.EXPLOSION, z.x(), y + 0.5, z.z(), Math.max(3, (int) z.radius()), z.radius() * 0.4, 0.2, z.radius() * 0.4, 0);
                level.playSound(null, z.x(), y, z.z(), SoundEvents.GENERIC_EXPLODE.value(), SoundSource.HOSTILE, 0.7F, 1.3F);
            }
            case LINE -> {
                for (double d = 0; d < z.radius(); d += 0.5)
                    level.sendParticles(ParticleTypes.CRIT, z.x() + Math.cos(z.aim()) * d, y + 1.2, z.z() + Math.sin(z.aim()) * d, 1, 0, 0, 0, 0);
                level.playSound(null, enemy.getX(), enemy.getY(), enemy.getZ(), SoundEvents.BLAZE_SHOOT, SoundSource.HOSTILE, 0.8F, 1.2F);
            }
        }
    }

    // ---- the telegraph -----------------------------------------------------------------------------------------

    /** The area on the floor: its outline, and a second one growing from the enemy as the blow comes (the fill). */
    private void telegraph(ServerLevel level) {
        Moves.Plan p = enemy.plan;
        AttackZone z = enemy.zone;
        if (p == null || z == null) return;
        int color = p.certain() ? PURPLE : p.blockable() ? RED : PINK;
        DustParticleOptions edge = new DustParticleOptions(color, 1.2F);
        DustParticleOptions fill = new DustParticleOptions(color, 0.8F);
        double y = floorY(p);
        double done = enemy.timer0 <= 0 ? 1 : Math.min(1, 1 - enemy.timer / enemy.timer0);
        switch (z.shape()) {
            case SECTOR -> {
                arc(level, edge, z, z.radius(), y);
                for (int side = -1; side <= 1; side += 2) {
                    double a = z.aim() + side * z.half();
                    for (double d = 0.8; d < z.radius(); d += 0.8) dot(level, edge, z.x() + Math.cos(a) * d, y, z.z() + Math.sin(a) * d);
                }
                arc(level, fill, z, z.radius() * done, y);
            }
            case CIRCLE -> {
                ring(level, edge, z.x(), z.z(), z.radius(), y);
                ring(level, fill, z.x(), z.z(), z.radius() * done, y);
            }
            case LINE -> {
                double c = Math.cos(z.aim()), s = Math.sin(z.aim()), w = z.width() / 2;
                for (double d = 0; d <= z.radius(); d += 0.8) {
                    dot(level, edge, z.x() + c * d - s * w, y, z.z() + s * d + c * w);
                    dot(level, edge, z.x() + c * d + s * w, y, z.z() + s * d - c * w);
                }
                double d = z.radius() * done;
                for (double k = -w; k <= w; k += 0.4) dot(level, fill, z.x() + c * d - s * k, y, z.z() + s * d + c * k);
            }
        }
    }

    private static void arc(ServerLevel level, DustParticleOptions dust, AttackZone z, double r, double y) {
        if (r < 0.3) return;
        int n = Math.max(3, (int) Math.ceil(r * z.half() * 2 / 0.7));
        for (int i = 0; i <= n; i++) {
            double a = z.aim() - z.half() + 2 * z.half() * i / n;
            dot(level, dust, z.x() + Math.cos(a) * r, y, z.z() + Math.sin(a) * r);
        }
    }

    private static void ring(ServerLevel level, DustParticleOptions dust, double x, double zc, double r, double y) {
        if (r < 0.3) return;
        int n = Math.min(72, Math.max(8, (int) Math.ceil(2 * Math.PI * r / 0.8)));
        for (int i = 0; i < n; i++) {
            double a = 2 * Math.PI * i / n;
            dot(level, dust, x + Math.cos(a) * r, y, zc + Math.sin(a) * r);
        }
    }

    private static void dot(ServerLevel level, DustParticleOptions dust, double x, double y, double z) {
        // (force: shown far off and whatever the player's particle setting - the telegraph is how a blow is dodged)
        level.sendParticles(dust, true, true, x, y, z, 1, 0, 0, 0, 0);
    }
}
