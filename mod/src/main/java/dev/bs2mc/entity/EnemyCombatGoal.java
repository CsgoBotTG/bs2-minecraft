package dev.bs2mc.entity;

import dev.bs2mc.combat.AttackCue;
import dev.bs2mc.combat.AttackZone;
import dev.bs2mc.combat.BossMoves;
import dev.bs2mc.combat.Formula;
import dev.bs2mc.combat.Moves;
import dev.bs2mc.combat.PlayerCombat;
import dev.bs2mc.combat.PlayerStates;
import dev.bs2mc.combat.TelegraphData;
import dev.bs2mc.data.Bs2Game;
import dev.bs2mc.data.EnemyData;
import dev.bs2mc.data.SkillData;
import dev.bs2mc.data.StateData;
import dev.bs2mc.map.MapWorld;
import dev.bs2mc.story.Interpreter;
import dev.bs2mc.story.StoryData;
import dev.bs2mc.story.StoryState;
import java.util.EnumSet;
import java.util.List;
import java.util.Random;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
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

    private final Bs2Enemy enemy;
    private final Random rnd = new Random();
    private int repath, chaseTicks, searchTicks, pursued, blockedShotTicks;
    Vec3 lastSeen;
    private double initialAim;
    private double targetFloor;
    private long lastWindupTick;

    public EnemyCombatGoal(Bs2Enemy enemy) {
        this.enemy = enemy;
        this.setFlags(EnumSet.of(Goal.Flag.MOVE, Goal.Flag.LOOK, Goal.Flag.JUMP));
    }

    private boolean targetOk() {
        LivingEntity t = enemy.getTarget();
        return t != null && t.isAlive() && !(t instanceof Player p && (p.isSpectator() || p.isCreative()
                || dev.bs2mc.story.PartyDeath.downed(p) || PlayerCombat.loading(p)));
    }

    @Override
    public boolean canUse() {
        return targetOk() || lastSeen != null || enemy.phase() != Bs2Enemy.Phase.CHASE;
    }

    @Override
    public boolean canContinueToUse() {
        return canUse();
    }

    @Override
    public void start() {
        enemy.leavePost();
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }

    @Override
    public void stop() {
        lastSeen = null;
        repath = chaseTicks = searchTicks = pursued = blockedShotTicks = 0;
        enemy.getNavigation().stop();
    }

    @Override
    public void tick() {
        if (!enemy.isAlive()) return;
        if (!(enemy.level() instanceof ServerLevel level)) return;
        if (enemy.consumeGroggyBreak()) return;
        LivingEntity target = targetOk() ? enemy.getTarget() : null;
        if (lastSeen != null && (target != null || enemy.phase() != Bs2Enemy.Phase.CHASE)) stop();
        if (enemy.storyControlled() && dev.bs2mc.story.StoryRunner.patrolPromptOpen()) {
            // Cancel instead of resuming a stale telegraph on the reader's first free tick.
            if (enemy.phase() == Bs2Enemy.Phase.WINDUP) traceSwing(level, "cancel");
            enemy.cancelWindup();
            return;
        }
        if (enemy.restricted()) {
            if (enemy.phase() == Bs2Enemy.Phase.WINDUP) enemy.cancelWindup();
            enemy.getNavigation().stop();
            enemy.timer = Math.max(.2, enemy.timer - DT);
            return;
        }
        switch (enemy.phase()) {
            case CHASE -> chase(level, target);
            case WINDUP -> {
                advanceWindup(level.getGameTime());
                if (enemy.move != null) moveTick(level); else windup(level, target);
            }
            default -> {                                     // RECOVER, STAGGER, GUARD: wait it out
                stop();
                if ((enemy.timer -= DT) <= 0) {
                    enemy.setPhase(Bs2Enemy.Phase.CHASE);
                    enemy.cooldown = 0.5 + rnd.nextDouble();
                }
            }
        }
    }

    // ---- closing in -----------------------------------------------------------------------------------------

    static boolean shouldChase(double distance, double reach, boolean visible) {
        // Even a ranged fighter must get around a corner before waiting for a shot.
        return !visible || distance > reach - 0.2 * M;
    }

    /** A shot aimed at the centre only has to reach the near edge of the target. */
    static double shotReach(double clear, double targetWidth) {
        return clear + targetWidth * 0.5;
    }

    static double chaseSpeed(int ticks, double distance, double baseSpeed) {
        // On the same ground both bodies have the same friction. The player's
        // straight input is 0.98 at 0.1 speed. MoveControl scales mob input twice.
        double walkRatio = 0.098 / (baseSpeed * baseSpeed);
        double catchUp = Math.clamp((walkRatio - 1) / 4, 0, 0.25) * Math.clamp((distance - 8) / 6, 0, 1);
        double full = (1 + MapWorld.PACE_UP) * (1 + catchUp);
        return Math.sqrt(1 + (full - 1) * Math.clamp(ticks / 8.0, 0.0, 1.0));
    }

    /** Search only the last visible spot. A door can reopen while the alert is still fresh. */
    private void investigate() {
        var nav = enemy.getNavigation();
        if (lastSeen == null || !enemy.patrol() || ++searchTicks > Bs2Enemy.UNSEEN_TICKS) {
            stop();
        } else if (nav.isDone() && enemy.onGround()) {
            if (enemy.distanceToSqr(lastSeen) <= 1 || nav.getPath() != null && nav.getPath().canReach()) {
                stop();
            } else if (--repath <= 0) {
                var node = PatrolNavigation.nodeAt(lastSeen, enemy.getBbWidth());
                nav.moveTo(nav.createPath(node, 0), Math.sqrt(1 + MapWorld.PACE_UP));
                repath = 10;
            }
        }
    }

    private void chase(ServerLevel level, LivingEntity target) {
        if (target == null) { investigate(); return; }
        enemy.cooldown -= DT;
        enemy.getLookControl().setLookAt(target, 30.0F, 30.0F);
        double body = enemy.getBbWidth() / 2.0;
        double dist = Math.hypot(target.getX() - enemy.getX(), target.getZ() - enemy.getZ());
        double reach = body + (1.8 + preferredRange()) * M;
        double strike = enemy.isBoss() ? Math.max(reach, body + 4.5 * M) : reach;
        // a boss: a skill with a move of its own starts from wherever that move reaches (a charge from afar, a leap,
        // a rain of blows...); its other skills wait until it is close (VR combat/enemies.js)
        if (enemy.isBoss() && enemy.cooldown <= 0 && level.getGameTime() >= enemy.nextMove && attackersOn(level, target) < MAX_ATTACKERS) {
            if (enemy.pending == null) enemy.pending = chooseSkill(level);
            if (BossMoves.family(enemy.pending) != null) {
                SkillData s = enemy.pending;
                enemy.skill = s;
                enemy.style = Moves.style(s);
                enemy.comboStep = 0;
                if (beginMove(level, target, s)) {
                    enemy.pending = null;
                    return;
                }
            }
        }
        boolean patrol = enemy.patrol();
        if (patrol && target.getId() != pursued) blockedShotTicks = 0;
        boolean grounded = enemy.onGround() || enemy.isInLiquid() || enemy.isPassenger();
        boolean visible = enemy.getSensing().hasLineOfSight(target);
        if (enemy.cooldown <= 0 && dist < strike + 0.3 * M && visible && attackersOn(level, target) < MAX_ATTACKERS) {
            SkillData s = enemy.pending != null ? enemy.pending : chooseSkill(level);
            Moves.Style style = Moves.style(s);
            Moves.Plan plan = Moves.plan(s, style, enemy.isBoss(), body / M);
            double opening = Double.POSITIVE_INFINITY;
            if (style == Moves.Style.MELEE && plan != null && plan.shape() == AttackZone.Shape.SECTOR) {
                opening = Moves.openingRange(plan, enemy.isBoss()) * M;
            } else if (patrol && plan != null && plan.shot()) {
                // On stairs an eye ray can see over the very step that clips the horizontal warning.
                double aim = Math.atan2(target.getZ() - enemy.getZ(), target.getX() - enemy.getX());
                // A jump can expose a firing line for one tick, then land behind the same riser.
                opening = grounded ? shotReach(clearRun(level, aim, dist), target.getBbWidth()) : 0;
            }
            if (dist <= opening) {
                begin(level, target, s);
                return;
            }
            if (plan != null && plan.shot() && ++blockedShotTicks >= Bs2Enemy.UNSEEN_TICKS) {
                // A visible high ledge need not have stairs. Release the queued shot for
                // normal skill selection without spending an action or starting recovery.
                enemy.pending = null;
                stop();
                return;
            }
            // Close in with the same skill, without rolling a different attack on every step.
            enemy.pending = s;
            reach = opening;
        }
        if (!shouldChase(dist, reach, visible)) {
            stop();
            return;
        }
        var navigation = enemy.getNavigation();
        if (patrol && target.getId() != pursued) {
            // A visible party member can take over even during the retry delay for a blocked path.
            pursued = target.getId();
            navigation.stop();
            repath = 0;
        }
        // GroundPathNavigation rejects a fresh spawn until the first landing.
        // Don't spend the failed-path retry delay waiting on a valid floor.
        if (!grounded) return;
        double speed = 1.0;
        if (patrol) {
            // Preserve the world's enemySpeed multiplier, including on the long straight.
            double base = enemy.getAttribute(Attributes.MOVEMENT_SPEED).getBaseValue() / dev.bs2mc.combat.Tune.get("enemySpeed");
            speed = chaseSpeed(++chaseTicks, dist, base);
        }
        navigation.setSpeedModifier(speed);
        // Keep the path to a stationary target. A moving player can cross an entire
        // cell in three ticks, so refresh sooner and restart immediately after a swing.
        if (--repath <= 0) {
            var dest = patrol ? PatrolNavigation.nodeAt(target.position(), enemy.getBbWidth()) : target.blockPosition();
            if (navigation.isDone() || !dest.equals(navigation.getTargetPos())) {
                boolean moving = patrol ? navigation.moveTo(navigation.createPath(dest, 1), speed)
                        : navigation.moveTo(target, speed);
                repath = moving ? 3 : 8;
            }
        }
    }

    /** One that shoots keeps 4.5 m off (VR preferredRange). */
    private double preferredRange() {
        for (EnemyData.Action a : enemy.actions()) if (Moves.style(skill(a.skillId())) == Moves.Style.PROJECTILE) return 4.5;
        return 0;
    }

    private int attackersOn(ServerLevel level, LivingEntity target) {
        // Drawing aggro mid-swing does not transfer an existing warning to another player.
        return level.getEntitiesOfClass(Bs2Enemy.class, target.getBoundingBox().inflate(32),
                e -> e != enemy && e.phase() == Bs2Enemy.Phase.WINDUP && e.windupTarget == target.getId()).size();
    }

    private static SkillData skill(int id) {
        SkillData s = Bs2Game.skill(id);
        return s != null ? s : Moves.PLAIN_ATTACK;
    }

    private SkillData chooseSkill(ServerLevel level) {
        var actions = enemy.actions();
        if (enemy.dinah()) actions = dinahActions(actions, enemy.dinahTurn, enemy.statesNow());
        return skill(chooseAction(actions, enemy.getHealth() / enemy.getMaxHealth(), StoryState.get(level.getServer()), rnd));
    }

    /** T309: skills repeat every six actions. Only state 34 lets the wave outrank the third action. */
    static List<EnemyData.Action> dinahActions(List<EnemyData.Action> actions, int turn, java.util.Set<Integer> states) {
        return actions.stream().filter(a -> switch (a.conditionType()) {
            case 1 -> {
                int first = (int) a.param1(), period = (int) a.param2();
                yield period == 0 ? turn == first : turn >= first && (turn - first) % period == 0;
            }
            case 4 -> states.contains((int) a.param1());
            default -> true;
        }).toList();
    }

    /** Test HP and switches before rating. E184's skill 53 outweighs the entire action table when S24 is on. */
    static int chooseAction(List<EnemyData.Action> all, double hp, StoryState state, Random rnd) {
        java.util.ArrayList<EnemyData.Action> ok = new java.util.ArrayList<>();
        for (EnemyData.Action a : all) {
            if (a.conditionType() == 2 && (hp < a.param1() || hp > a.param2())) continue;
            if (a.conditionType() == 6 && !state.sw((int) a.param1())) continue;
            ok.add(a);
        }
        if (ok.isEmpty()) return 1;
        int[] ratings = ok.stream().mapToInt(EnemyData.Action::rating).toArray();
        return ok.get(Moves.pickAction(ratings, rnd)).skillId();
    }

    /** CE37/38 contain only switch commands. Run them on release, even if everyone steps out of the charge. */
    private record ChargeHost(StoryState state) implements Interpreter.Host {
        @Override public void transfer(int mapId, int x, int y, int dir) {}
        @Override public void message(String face, int index, int position, String text, List<String> choices, int cancel) {}
    }

    static void chargeEvents(SkillData skill, StoryState state) {
        for (SkillData.Effect effect : skill.effects()) {
            if (effect.code() != 44 || (effect.dataId() != 37 && effect.dataId() != 38)) continue;
            StoryData.Common event = StoryData.common(effect.dataId());
            if (event != null) new Interpreter(new ChargeHost(state), 0, 0, event.list()).tick();
        }
    }

    static boolean requiresCharge(int enemyId, SkillData skill) {
        return enemyId == 184 && skill.id() == 53;
    }

    // ---- winding up -------------------------------------------------------------------------------------------

    void begin(ServerLevel level, LivingEntity target, SkillData s) {
        // Force Action (339) supersedes both a queued attack and any move already winding up.
        enemy.pending = null;
        if (enemy.phase() == Bs2Enemy.Phase.WINDUP) enemy.setPhase(Bs2Enemy.Phase.CHASE);
        enemy.skill = s;
        enemy.style = Moves.style(s);
        enemy.comboStep = 0;
        stop();
        switch (enemy.style) {
            case WAIT -> {                                   // VX Ace's "wait and see" (Cackle): a long opening, and it shows
                enemy.finishAction(Bs2Enemy.Phase.RECOVER);
                enemy.timer = Moves.WAIT_OPENING;
                level.playSound(null, enemy.getX(), enemy.getY(), enemy.getZ(), SoundEvents.WITCH_CELEBRATE, SoundSource.HOSTILE, 1.0F, 0.8F);
                level.sendParticles(ParticleTypes.WAX_OFF, enemy.getX(), enemy.getY() + enemy.getBbHeight() * 0.7, enemy.getZ(), 14, 0.4, 0.5, 0.4, 0.5);
                return;
            }
            case GUARD -> {
                enemy.finishAction(Bs2Enemy.Phase.GUARD);
                enemy.timer = 1.6;
                level.playSound(null, enemy.getX(), enemy.getY(), enemy.getZ(), SoundEvents.ARMOR_EQUIP_IRON.value(), SoundSource.HOSTILE, 1.0F, 0.8F);
                return;
            }
            default -> { }
        }
        if (enemy.isBoss() && level.getGameTime() >= enemy.nextMove && beginMove(level, target, s)) return;
        // During the move cooldown the generic sure-hit fallback would turn the charge into a 14 m circle.
        if (enemy.isBoss() && requiresCharge(enemy.enemyId(), s)) {
            enemy.pending = s;
            return;
        }
        int agi = enemy.params()[6];
        enemy.plan = Moves.plan(s, enemy.style, enemy.isBoss(), enemy.getBbWidth() / 2.0 / M);
        boolean execution = enemy.plan != null && Moves.executes(s);
        if (execution) enemy.plan = enemy.plan.asExecution();
        double t = Moves.windupTime(s, enemy.style, agi) * Moves.beat(enemy.plan, false, rnd);
        t = Moves.openingTime(enemy.plan, enemy.isBoss(), execution, t) * dev.bs2mc.combat.Tune.get("windup");
        if (enemy.bossPhase() > 0) t *= 0.85;                // its later phase: faster, never too fast to read
        enemy.timer0 = Math.max(execution ? Moves.EXECUTION_WINDUP : Moves.MIN_WINDUP, t);
        // Roll before the first telegraph so the player can anticipate the follow-up.
        enemy.comboLen = enemy.style == Moves.Style.MELEE && enemy.plan != null && !enemy.plan.certain() && !enemy.plan.heavy()
                ? Moves.comboLength(agi, rnd) : 1;
        if (execution) level.playSound(null, enemy.getX(), enemy.getY(), enemy.getZ(), SoundEvents.WITHER_AMBIENT, SoundSource.HOSTILE, 1.2F, 0.6F);
        startWindup(level, target);
    }

    private void startWindup(ServerLevel level, LivingEntity target) {
        enemy.windupAge = 0;
        enemy.aim = Math.atan2(target.getZ() - enemy.getZ(), target.getX() - enemy.getX());
        initialAim = enemy.aim;
        enemy.windupTarget = target.getId();
        enemy.zone = zone(level, target);
        enemy.windupStart = level.getGameTime();
        lastWindupTick = enemy.windupStart;
        // The server used to round the warning down but wait one more tick for the strike.
        enemy.windupEnd = enemy.windupStart + (long) Math.ceil(enemy.timer0 * 20);
        enemy.setPhase(Bs2Enemy.Phase.WINDUP);
        enemy.showCombo();
        traceSwing(level, "start");
        publish(true);
        if (!Moves.executes(enemy.skill)) AttackCue.start(level, enemy, enemy.telegraph());
    }

    private void traceSwing(ServerLevel level, String phase) {
        traceSwing(level, phase, enemy.zone, enemy.windupEnd);
    }

    private void traceBlow(PlayerCombat.Outcome outcome, Player victim) {
        if (dev.bs2mc.dev.DevShot.ON)
            com.mojang.logging.LogUtils.getLogger().info("devShot: blow #{} start={} result={} target={}",
                    enemy.getId(), enemy.windupStart, outcome, victim.getId());
    }

    private void traceSwing(ServerLevel level, String phase, AttackZone z, long end) {
        if (!dev.bs2mc.dev.DevShot.ON || z == null || !(level.getEntity(enemy.windupTarget) instanceof LivingEntity target)) return;
        double distance = Math.hypot(target.getX() - z.x(), target.getZ() - z.z());
        com.mojang.logging.LogUtils.getLogger().info(String.format(java.util.Locale.ROOT,
                "devShot: swing %s E%d #%d skill=%d start=%d tick=%d duration=%.2fs %s radius=%.2f distance=%.2f inside=%s hp=%.2f spectator=%s aim=%.3f offset=%.3f end=%d visible=%s target=%d",
                phase, enemy.enemyId(), enemy.getId(), enemy.skill.id(), enemy.windupStart, level.getGameTime(),
                enemy.timer0, z.shape(), z.radius(), distance,
                z.contains(target.getX(), target.getZ(), target.getBbWidth() / 2.0), target.getHealth(), target.isSpectator(),
                z.aim(), AttackZone.angleDiff(Math.atan2(target.getZ() - z.z(), target.getX() - z.x()), z.aim()),
                end, enemy.hasLineOfSight(target), enemy.windupTarget));
    }

    /** The plan laid on the floor, in blocks: where the enemy stands now (or the target, for a spell on the floor). */
    private AttackZone zone(ServerLevel level, LivingEntity target) {
        Moves.Plan p = enemy.plan;
        if (p == null) return null;
        if (p.onTarget() && target != null) targetFloor = target.getY();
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
        var hit = level.clip(new ClipContext(from, to, ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, enemy));
        Vec3 end = hit.getType() == HitResult.Type.MISS ? to : hit.getLocation();
        return Math.max(0.5, Math.min(end.distanceTo(from), enemy.doorDistance(from, end)));
    }

    /** Troop messages suspend AI. Preserve all remaining warnings when the reader regains control. */
    private void advanceWindup(long now) {
        enemy.getNavigation().stop();
        long paused = now - lastWindupTick - 1;
        if (paused > 0) {
            enemy.windupStart += paused;
            enemy.windupEnd += paused;
            if (enemy.move == null) enemy.setTelegraph(enemy.telegraph().delayed(paused));
            else {
                for (MovePart part : enemy.moveParts) if (!part.done) part.at += paused;
                enemy.setParts(enemy.parts().stream().map(t -> t.delayed(paused)).toList());
            }
        }
        lastWindupTick = now;
        enemy.windupAge = (now - enemy.windupStart) / 20.0;
    }

    private void windup(ServerLevel level, LivingEntity target) {
        long ticksLeft = enemy.windupEnd - level.getGameTime();
        enemy.timer = ticksLeft / 20.0;
        Moves.Plan p = enemy.plan;
        // a sure hit keeps turning to the player, a shot's line too - until a moment before it flies (it held on to the
        // player to the last tick: no step aside got out of it); an area on the player's spot stays
        // where it was laid - but one that follows does, and a death circle does until a moment before it strikes
        boolean keepOn = p != null && (p.onTarget()
                ? p.follow() || (p.lockAt() >= 0 && enemy.timer > p.lockAt())
                : p.certain() || (p.shot() && enemy.timer > Moves.SHOT_LOCK));
        boolean tracking = target != null && target.getId() == enemy.windupTarget;
        if (tracking && keepOn && enemy.getSensing().hasLineOfSight(target)) {
            enemy.aim = Math.atan2(target.getZ() - enemy.getZ(), target.getX() - enemy.getX());
            enemy.zone = zone(level, target);
            publish(false);
        } else if (tracking && enemy.style == Moves.Style.MELEE) {
            double bearing = Math.atan2(target.getZ() - enemy.getZ(), target.getX() - enemy.getX());
            double next = Moves.openingAim(p, enemy.isBoss(), enemy.comboStep, enemy.timer, initialAim, enemy.aim, bearing);
            if (Math.abs(next - enemy.aim) > 0.001 && enemy.getSensing().hasLineOfSight(target)) {
                enemy.aim = next;
                enemy.zone = zone(level, target);
                publish(true);
            }
        }
        if (p != null && p.look() == Moves.Look.LOB && enemy.zone != null && enemy.timer <= Moves.LOB_FLIGHT) lobFlight(level, enemy.zone);
        double lookX = enemy.getX() + Math.cos(enemy.aim) * 4, lookZ = enemy.getZ() + Math.sin(enemy.aim) * 4;
        enemy.getLookControl().setLookAt(lookX, enemy.getEyeY(), lookZ, 30.0F, 30.0F);
        if (enemy.timer > 0) {
            // a click as the edge flashes, a moment before the blow: the cue for a perfect guard
            if (ticksLeft == TelegraphData.FLASH_TICKS)
                level.playSound(null, enemy.getX(), enemy.getY(), enemy.getZ(), SoundEvents.NOTE_BLOCK_HAT.value(), SoundSource.HOSTILE, 1.0F, 1.6F);
            return;
        }
        traceSwing(level, "release");
        enemy.releasedBlow();
        strike(level);
        traceSwing(level, "after");
        if (enemy.phase() != Bs2Enemy.Phase.WINDUP) return;     // (something ended it)
        if (!chainNext(level, target)) {
            enemy.finishAction(Bs2Enemy.Phase.RECOVER);
            enemy.timer = Moves.recoverTime(p) + rnd.nextDouble() * 0.2;
            enemy.plan = null;
            enemy.zone = null;
        }
    }

    /** A string of blows: after a plain melee blow now and then one or two more, each laid where the player is now. */
    private boolean chainNext(ServerLevel level, LivingEntity target) {
        Moves.Plan p = enemy.plan;
        if (target == null || target != enemy.getTarget() || !targetOk()
                || enemy.style != Moves.Style.MELEE || p == null || p.certain() || p.heavy()) {
            enemy.comboStep = 0;
            return false;
        }
        if (++enemy.comboStep >= enemy.comboLen || target.getId() != enemy.windupTarget
                || !enemy.getSensing().hasLineOfSight(target) || !Moves.canChain(p, enemy.isBoss(),
                Math.hypot(target.getX() - enemy.getX(), target.getZ() - enemy.getZ()) / M,
                target.getBbWidth() / (2.0 * M))) {
            enemy.comboStep = 0;
            return false;
        }
        enemy.timer0 = Math.max(Moves.MIN_COMBO_WINDUP, (0.42 + rnd.nextDouble() * 0.18) * Moves.beat(p, true, rnd));
        startWindup(level, target);
        return true;
    }

    /**
     * The bottle / jar / stone in the air (VR throwLob): it leaves the hand {@link Moves#LOB_FLIGHT} s before the blow
     * and comes down on the marked spot as it lands - a few motes along its arc each tick.
     */
    private void lobFlight(ServerLevel level, AttackZone z) {
        double t = Mth.clamp(1 - enemy.timer / Moves.LOB_FLIGHT, 0, 1);
        if (t <= DT / Moves.LOB_FLIGHT + 1e-6) level.playSound(null, enemy.getX(), enemy.getY(), enemy.getZ(), SoundEvents.WITCH_THROW, SoundSource.HOSTILE, 1.0F, 0.9F);
        double fx = enemy.getX(), fy = enemy.getY() + enemy.getBbHeight() * 0.75, fz = enemy.getZ();
        double ty = enemy.telegraph().y() + 0.2;
        double h = 1.6 + Math.hypot(z.x() - fx, z.z() - fz) * 0.25;
        double x = Mth.lerp(t, fx, z.x()), zz = Mth.lerp(t, fz, z.z());
        double y = Mth.lerp(t, fy, ty) + 4 * h * t * (1 - t);
        level.sendParticles(new DustParticleOptions(0xD8C8A0, 1.8F), x, y, zz, 3, 0.05, 0.05, 0.05, 0);
    }

    // ---- the blow ---------------------------------------------------------------------------------------------

    // White Shockwave has no ordinary damage. Its negative HP recovery uses the recipient's REC.
    static double waveDamage(SkillData skill, int maxHp, double rec) {
        for (var effect : skill.effects()) if (effect.code() == 11)
            return Math.floor(Math.max(0, -(maxHp * effect.value1() + effect.value2()) * rec));
        return 0;
    }

    private void strike(ServerLevel level) {
        SkillData s = enemy.skill;
        if ((enemy.enemyId() == 184 || enemy.dinah()) && enemy.comboStep == 0)
            chargeEvents(s, StoryState.get(level.getServer()));
        boolean wave = enemy.dinah() && s.id() == 520;
        if (wave) enemy.clearDinahCharge();
        Moves.Plan p = enemy.plan;
        int[] me = enemy.params();
        if (enemy.style == Moves.Style.HEAL) {
            Formula f = Formula.parse(s.formula());
            double v = f == null ? 0 : Math.max(0, f.eval(me, me));
            enemy.heal((float) (v * enemy.hpScale()));
            level.sendParticles(ParticleTypes.HAPPY_VILLAGER, enemy.getX(), enemy.getY() + enemy.getBbHeight() * 0.5, enemy.getZ(), 12, 0.4, 0.6, 0.4, 0);
            return;
        }
        AttackZone z = enemy.zone;
        if (enemy.style == Moves.Style.BUFF) {                // on itself: a charge, a guard, "unbreakable"
            enemy.selfBuff(level, s);
            return;
        }
        if (p == null || z == null) return;                  // a debuff without an area: nothing to land
        double y = enemy.telegraph().y();
        strikeEffects(level, p, z, y);
        double reach = z.radius() + 2;
        double padding = TelegraphData.verticalPadding(false);
        AABB box = new AABB(z.x() - reach, y - padding, z.z() - reach,
                z.x() + reach, y + enemy.getBbHeight() + padding, z.z() + reach);
        double drained = 0;                                   // HP taken, in the game's units (an HP drain gives it back)
        for (Player pl : level.getEntitiesOfClass(Player.class, box, pl -> pl.isAlive() && !pl.isSpectator())) {
            if (!PlayerCombat.inZone(z, pl)) continue;
            // Check every victim at release. A lob or a spell already laid on the floor lands independently.
            if (!p.onTarget() && (enemy.style == Moves.Style.MELEE || p.shot()) && !enemy.hasLineOfSight(pl)) continue;
            int[] hero = PlayerStates.withRates(dev.bs2mc.rpg.Hero.params(pl), pl);
            double raw = wave && pl instanceof net.minecraft.server.level.ServerPlayer serverPlayer
                    ? waveDamage(s, hero[0], dev.bs2mc.rpg.Skills.recoveryRate(serverPlayer))
                    : rawDamage(s, me, hero) * p.hits() * dev.bs2mc.rpg.Skills.heroElementRate(pl, s.id());
            float dmg = (float) (raw / hero[0] * pl.getMaxHealth());
            if (Moves.executes(s)) {                       // an execution: death below 30% of HP, else 60% of max HP
                dmg = pl.getHealth() < pl.getMaxHealth() * Moves.EXECUTION_KILL_BELOW ? pl.getHealth() + 1000F
                        : (float) (pl.getMaxHealth() * Moves.EXECUTION_SHARE);
                raw = dmg / pl.getMaxHealth() * hero[0];
            }
            PlayerCombat.Outcome got = PlayerCombat.takeBlow(level, pl, enemy, dmg, p.blockable(), p.certain());
            traceBlow(got, pl);
            double share = got == PlayerCombat.Outcome.HIT ? 1 : got == PlayerCombat.Outcome.GUARDED ? PlayerCombat.GUARD_MULT : 0;
            if (got == PlayerCombat.Outcome.HIT && raw > 0) PlayerStates.struck(pl, level.getGameTime(), enemy.getRandom());
            // the states the skill adds come with it (VR: even when it does no damage), not past a perfect guard or a dodge
            if (share > 0) for (SkillData.Effect e : s.addsStates()) {
                StateData st = Bs2Game.state(e.dataId());
                // a guard holds off what would leave one helpless (stun, sleep, paralysis: restriction 4)
                if (st != null && !(got == PlayerCombat.Outcome.GUARDED && st.restriction() >= 4))
                    PlayerStates.tryAdd(level, pl, st, e.value1(), enemy.getRandom());
            }
            if (share > 0 && (s.damageType() == 5 || p.look() == Moves.Look.DRAIN)) drainStream(level, pl);
            drained += raw * share;
        }
        // HP drain (VX Ace damage type 5): what it took flows back into it
        if (s.damageType() == 5 && drained > 0) {
            enemy.heal((float) (drained * enemy.hpScale()));
            level.sendParticles(ParticleTypes.HEART, enemy.getX(), enemy.getY() + enemy.getBbHeight() * 0.8, enemy.getZ(), 3, 0.3, 0.2, 0.3, 0);
        }
    }

    /** Life drawn out of the player into the enemy (VR drainStream): red motes along the way. */
    private void drainStream(ServerLevel level, Player pl) {
        double fx = pl.getX(), fy = pl.getY() + pl.getBbHeight() * 0.6, fz = pl.getZ();
        double tx = enemy.getX(), ty = enemy.getY() + enemy.getBbHeight() * 0.6, tz = enemy.getZ();
        int n = (int) Math.clamp(Math.hypot(tx - fx, tz - fz) * 2, 4, 40);
        for (int i = 0; i <= n; i++) {
            double t = i / (double) n;
            level.sendParticles(new DustParticleOptions(0xC01830, 1.2F), Mth.lerp(t, fx, tx), Mth.lerp(t, fy, ty) + Math.sin(t * Math.PI) * 0.6,
                    Mth.lerp(t, fz, tz), 1, 0.05, 0.05, 0.05, 0);
        }
        level.playSound(null, tx, ty, tz, SoundEvents.SOUL_ESCAPE.value(), SoundSource.HOSTILE, 1.0F, 0.7F);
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
        return (p.onTarget() ? targetFloor : enemy.getY()) + 0.1;
    }

    private void strikeEffects(ServerLevel level, Moves.Plan p, AttackZone z, double y) {
        switch (p.look()) {
            case LOB -> {                                     // it lands and bursts
                level.sendParticles(ParticleTypes.SPLASH, z.x(), y + 0.3, z.z(), 40, z.radius() * 0.4, 0.1, z.radius() * 0.4, 0.2);
                level.sendParticles(new DustParticleOptions(0xD8C8A0, 2.0F), z.x(), y + 0.4, z.z(), 20, z.radius() * 0.35, 0.2, z.radius() * 0.35, 0);
                level.playSound(null, z.x(), y, z.z(), SoundEvents.SPLASH_POTION_BREAK, SoundSource.HOSTILE, 1.0F, 0.8F);
                return;
            }
            case DEATH -> {                                   // the dark circle closes
                level.sendParticles(ParticleTypes.SQUID_INK, z.x(), y + 0.4, z.z(), 30, z.radius() * 0.35, 0.3, z.radius() * 0.35, 0.05);
                level.sendParticles(ParticleTypes.SOUL, z.x(), y + 0.5, z.z(), 12, z.radius() * 0.3, 0.4, z.radius() * 0.3, 0.02);
                level.playSound(null, z.x(), y, z.z(), SoundEvents.WITHER_SHOOT, SoundSource.HOSTILE, 0.8F, 0.6F);
                return;
            }
            case GUN, KNIFE -> {                              // fast: a flash at the muzzle, a streak along the line
                boolean gun = p.look() == Moves.Look.GUN;
                double fy = enemy.getY() + enemy.getBbHeight() * 0.6;
                if (gun) level.sendParticles(new DustParticleOptions(0xFFD890, 2.5F), enemy.getX() + Math.cos(z.aim()) * 0.6, fy,
                        enemy.getZ() + Math.sin(z.aim()) * 0.6, 6, 0.05, 0.05, 0.05, 0);
                for (double d = 0.6; d < z.radius(); d += 0.35)
                    level.sendParticles(new DustParticleOptions(0xFFF0C0, 0.7F), z.x() + Math.cos(z.aim()) * d, fy, z.z() + Math.sin(z.aim()) * d, 1, 0, 0, 0, 0);
                if (gun) level.playSound(null, enemy.getX(), enemy.getY(), enemy.getZ(), SoundEvents.FIREWORK_ROCKET_BLAST, SoundSource.HOSTILE, 1.5F, 0.6F);
                else level.playSound(null, enemy.getX(), enemy.getY(), enemy.getZ(), SoundEvents.TRIDENT_THROW.value(), SoundSource.HOSTILE, 1.0F, 1.3F);
                return;
            }
            default -> { }
        }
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

    // ---- a boss's own moves (BossMoves: VR bossacts.js / bossmoves.js) ------------------------------------------

    /** One area of a boss's move, in blocks: the floor's height there, the tick it lands, and whether it has. */
    static final class MovePart {
        final AttackZone zone;
        final double y;
        long at;
        boolean done;

        MovePart(AttackZone zone, double y, long at) {
            this.zone = zone;
            this.y = y;
            this.at = at;
        }
    }

    /** Charge along the deck. Unlike a leap, it needs continuous support and clearance at foot level. */
    private double chargeRun(ServerLevel level, double aim, double max) {
        double length = clearRun(level, aim, max);
        Vec3 feet = enemy.position().add(0, 0.1, 0);
        double dx = Math.cos(aim), dz = Math.sin(aim);
        for (double d = 0.125; d <= length; d += 0.125) {
            var p = net.minecraft.core.BlockPos.containing(feet.x + dx * d, feet.y, feet.z + dz * d);
            if (!level.getBlockState(p).getCollisionShape(level, p).isEmpty()
                    || level.getBlockState(p.below()).getCollisionShape(level, p.below()).isEmpty()) return d - 0.125;
        }
        return length;
    }

    /** The skill as one of the boss's own moves, if it is one and the player is in its reach: true when it began. */
    private boolean beginMove(ServerLevel level, LivingEntity target, SkillData s) {
        BossMoves.Family fam = BossMoves.family(s);
        if (fam == null) return false;
        double body = enemy.getBbWidth() / 2.0 / M;
        double ex = enemy.getX() / M, ez = enemy.getZ() / M, tx = target.getX() / M, tz = target.getZ() / M;
        if (!BossMoves.fits(fam, Math.hypot(tx - ex, tz - ez), body, enemy.hasLineOfSight(target))) return false;
        BossMoves.Plan plan = BossMoves.plan(fam, s, ex, ez, body, tx, tz, rnd,
                (a, max) -> (fam == BossMoves.Family.CHARGE ? chargeRun(level, a, max * M) : clearRun(level, a, max * M)) / M,
                (x, z) -> standable(level, x * M, target.getY(), z * M));
        if (plan.parts().isEmpty()) return false;
        enemy.move = plan;
        enemy.windupTarget = target.getId();
        enemy.plan = null;
        enemy.zone = null;
        enemy.moveParts.clear();
        enemy.moveHits.clear();
        enemy.aim = Math.atan2(target.getZ() - enemy.getZ(), target.getX() - enemy.getX());
        double t = plan.windup() * (enemy.bossPhase() > 0 ? 0.85 : 1) * dev.bs2mc.combat.Tune.get("windup");
        enemy.windupStart = level.getGameTime();
        lastWindupTick = enemy.windupStart;
        enemy.windupEnd = enemy.windupStart + Math.round(t * 20);
        enemy.windupAge = 0;
        enemy.timer0 = t;
        java.util.List<TelegraphData> shown = new java.util.ArrayList<>();
        for (BossMoves.Part part : plan.parts()) {
            AttackZone z = part.zone();
            AttackZone b = new AttackZone(z.shape(), z.x() * M, z.z() * M, z.aim(), z.radius() * M, z.half(), z.width() * M);
            // (the floor there: the player's where the area lies round them, the boss's where it starts at the boss)
            double cx = b.shape() == AttackZone.Shape.LINE ? b.x() + Math.cos(b.aim()) * b.radius() / 2 : b.x();
            double cz = b.shape() == AttackZone.Shape.LINE ? b.z() + Math.sin(b.aim()) * b.radius() / 2 : b.z();
            boolean nearPlayer = Math.hypot(cx - target.getX(), cz - target.getZ()) < Math.hypot(cx - enemy.getX(), cz - enemy.getZ());
            double y = (nearPlayer ? target.getY() : enemy.getY()) + 0.1;
            long at = enemy.windupEnd + Math.round(part.at() * 20);
            enemy.moveParts.add(new MovePart(b, y, at));
            traceSwing(level, "start", b, at);
            shown.add(TelegraphData.of(b, y, plan.blockable(), plan.certain(), enemy.windupStart, at));
        }
        enemy.setParts(shown);
        enemy.setPhase(Bs2Enemy.Phase.WINDUP);
        stop();
        level.playSound(null, enemy.getX(), enemy.getY(), enemy.getZ(), plan.heavy() ? SoundEvents.RAVAGER_ROAR : SoundEvents.EVOKER_PREPARE_ATTACK,
                SoundSource.HOSTILE, 1.0F, 0.9F);
        return true;
    }

    /** Can one stand at (x, z) near height {@code y}: floor under it, room above it. */
    private static boolean standable(ServerLevel level, double x, double y, double z) {
        for (int dy = 1; dy >= -2; dy--) {
            net.minecraft.core.BlockPos p = net.minecraft.core.BlockPos.containing(x, y - 0.5 + dy, z);
            if (level.getBlockState(p).getCollisionShape(level, p).isEmpty()) continue;
            net.minecraft.core.BlockPos up = p.above();
            return level.getBlockState(up).getCollisionShape(level, up).isEmpty();
        }
        return false;
    }

    /** Each tick of a boss's move: it turns to its aim, every area lands at its tick, then it gets its breath back. */
    private void moveTick(ServerLevel level) {
        BossMoves.Plan plan = enemy.move;
        long now = level.getGameTime();
        double lookX = enemy.getX() + Math.cos(enemy.aim) * 4, lookZ = enemy.getZ() + Math.sin(enemy.aim) * 4;
        enemy.getLookControl().setLookAt(lookX, enemy.getEyeY(), lookZ, 30.0F, 30.0F);
        boolean left = false, struck = false, clicked = false;
        for (MovePart part : enemy.moveParts) {
            if (part.done) continue;
            if (!clicked && part.at - now == TelegraphData.FLASH_TICKS) {
                level.playSound(null, enemy.getX(), enemy.getY(), enemy.getZ(), SoundEvents.NOTE_BLOCK_HAT.value(), SoundSource.HOSTILE, 1.0F, 1.6F);
                clicked = true;
            }
            if (part.at > now) { left = true; continue; }
            part.done = true;
            struck = true;
            if (enemy.enemyId() == 184 && part == enemy.moveParts.getFirst())
                chargeEvents(enemy.skill, StoryState.get(level.getServer()));
            enemy.releasedBlow();
            traceSwing(level, "release", part.zone, part.at);
            strikePart(level, plan, part);
            traceSwing(level, "after", part.zone, part.at);
            if (enemy.phase() != Bs2Enemy.Phase.WINDUP || enemy.move == null) return;   // (it fell, a Break...)
        }
        if (struck) {
            java.util.List<TelegraphData> still = new java.util.ArrayList<>();
            for (TelegraphData t : enemy.parts()) if (t.end() > now) still.add(t);
            enemy.setParts(still);
        }
        if (left) return;
        enemy.move = null;
        enemy.moveParts.clear();
        enemy.finishAction(Bs2Enemy.Phase.RECOVER);
        enemy.timer = (plan.heavy() || !plan.blockable() ? Moves.RECOVER_HEAVY : Moves.RECOVER_PLAIN) + rnd.nextDouble() * 0.3;
        enemy.nextMove = now + Math.round((2.5 + rnd.nextDouble() * 2.5) * 20);
    }

    /** One area of the move lands: what the boss does with it (a charge, a leap, a blink), the blast, the blows. */
    private void strikePart(ServerLevel level, BossMoves.Plan plan, MovePart part) {
        AttackZone z = part.zone;
        switch (plan.motion()) {
            case CHARGE, BLINK -> {
                double body = enemy.getBbWidth() / 2.0;
                double len = Math.max(0, z.radius() - body);
                if (plan.motion() == BossMoves.Motion.BLINK) blinkTo(level, z.x(), part.y, z.z());
                dash(level, z.x(), z.z(), z.aim(), len, part.y);
            }
            case LEAP -> blinkTo(level, z.x(), part.y, z.z());
            default -> { }
        }
        // the blast as it lands
        switch (z.shape()) {
            case CIRCLE -> {
                level.sendParticles(ParticleTypes.EXPLOSION, z.x(), part.y + 0.3, z.z(), Math.max(1, (int) (z.radius() / 2)), z.radius() / 3, 0.2, z.radius() / 3, 0);
                level.playSound(null, z.x(), part.y, z.z(), SoundEvents.GENERIC_EXPLODE.value(), SoundSource.HOSTILE, 0.6F, 1.2F);
            }
            case SECTOR -> {
                level.sendParticles(ParticleTypes.SWEEP_ATTACK, enemy.getX() + Math.cos(z.aim()) * 2, part.y + 1, enemy.getZ() + Math.sin(z.aim()) * 2, 5, 1.2, 0.3, 1.2, 0);
                level.playSound(null, enemy.getX(), enemy.getY(), enemy.getZ(), SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.HOSTILE, 1.0F, 0.7F);
            }
            case LINE -> {
                int n = (int) Math.clamp(z.radius() * 1.5, 3, 40);
                for (int i = 0; i <= n; i++) {
                    double d = z.radius() * i / n;
                    level.sendParticles(ParticleTypes.CRIT, z.x() + Math.cos(z.aim()) * d, part.y + 0.4, z.z() + Math.sin(z.aim()) * d, 2, z.width() / 4, 0.2, z.width() / 4, 0);
                }
                level.playSound(null, z.x(), part.y, z.z(), SoundEvents.TRIDENT_THROW.value(), SoundSource.HOSTILE, 0.8F, 0.8F);
            }
        }
        // VR bossacts.js checks the shield on contact. The Minecraft dash has already moved to its far end.
        Vec3 from = plan.motion() == BossMoves.Motion.CHARGE ? new Vec3(z.x(), part.y, z.z()) : enemy.position();
        SkillData s = enemy.skill;
        int[] me = enemy.params();
        double reach = z.radius() + z.width() + 2;
        double cx = z.shape() == AttackZone.Shape.LINE ? z.x() + Math.cos(z.aim()) * z.radius() / 2 : z.x();
        double cz = z.shape() == AttackZone.Shape.LINE ? z.z() + Math.sin(z.aim()) * z.radius() / 2 : z.z();
        double padding = TelegraphData.verticalPadding(true);
        AABB box = new AABB(cx - reach, part.y - padding, cz - reach,
                cx + reach, part.y + enemy.getBbHeight() + padding, cz + reach);
        double drained = 0;
        for (Player pl : level.getEntitiesOfClass(Player.class, box, pl -> pl.isAlive() && !pl.isSpectator())) {
            if (!PlayerCombat.inZone(z, pl)) continue;
            int got0 = enemy.moveHits.getOrDefault(pl.getUUID(), 0);
            if (got0 >= plan.cap()) continue;                 // (a rain: no more of it on one player than its hits)
            enemy.moveHits.put(pl.getUUID(), got0 + 1);
            int[] hero = PlayerStates.withRates(dev.bs2mc.rpg.Hero.params(pl), pl);
            double raw = rawDamage(s, me, hero) * (plan.parts().size() == 1 ? plan.cap() : 1) * dev.bs2mc.rpg.Skills.heroElementRate(pl, s.id());
            float dmg = (float) (raw / hero[0] * pl.getMaxHealth());
            PlayerCombat.Outcome got = PlayerCombat.takeBlow(level, pl, enemy, dmg, plan.blockable(), plan.certain(), from);
            traceBlow(got, pl);
            double share = got == PlayerCombat.Outcome.HIT ? 1 : got == PlayerCombat.Outcome.GUARDED ? PlayerCombat.GUARD_MULT : 0;
            if (got == PlayerCombat.Outcome.HIT && raw > 0) PlayerStates.struck(pl, level.getGameTime(), enemy.getRandom());
            if (share > 0) for (SkillData.Effect e : s.addsStates()) {
                StateData st = Bs2Game.state(e.dataId());
                // a guard holds off what would leave one helpless (stun, sleep, paralysis: restriction 4)
                if (st != null && !(got == PlayerCombat.Outcome.GUARDED && st.restriction() >= 4))
                    PlayerStates.tryAdd(level, pl, st, e.value1(), enemy.getRandom());
            }
            drained += raw * share;
        }
        if (s.damageType() == 5 && drained > 0) enemy.heal((float) (drained * enemy.hpScale()));
    }

    /** Gone in a puff and there at (x, y, z) - if the body fits there and it stays in its arena. */
    private void blinkTo(ServerLevel level, double x, double y, double z) {
        if (!fits(level, x, y, z)) return;
        level.sendParticles(ParticleTypes.LARGE_SMOKE, enemy.getX(), enemy.getY() + 1, enemy.getZ(), 12, 0.4, 0.8, 0.4, 0.02);
        enemy.teleportTo(x, y, z);
        level.sendParticles(ParticleTypes.LARGE_SMOKE, x, y + 1, z, 12, 0.4, 0.8, 0.4, 0.02);
        level.playSound(null, x, y, z, SoundEvents.ENDERMAN_TELEPORT, SoundSource.HOSTILE, 0.8F, 0.7F);
    }

    /** Runs along a band: on to its far end (as far as the body fits), a trail behind it. */
    private void dash(ServerLevel level, double x, double z, double aim, double len, double y) {
        double c = Math.cos(aim), s = Math.sin(aim);
        double best = -1;
        for (double d = len; d > 0; d -= 0.5) if (fits(level, x + c * d, y, z + s * d)) { best = d; break; }
        if (best <= 0) return;
        for (double d = 0; d < best; d += 0.7)
            level.sendParticles(ParticleTypes.CLOUD, x + c * d, y + 0.3, z + s * d, 1, 0.2, 0.1, 0.2, 0);
        enemy.teleportTo(x + c * best, y, z + s * best);
    }

    private boolean fits(ServerLevel level, double x, double y, double z) {
        if (enemy.arenaRadius() > 0) {
            Vec3 c = enemy.arenaCenter();
            if (Math.hypot(x - c.x, z - c.z) > enemy.arenaRadius() - 1.5) return false;
        }
        AABB at = enemy.getDimensions(enemy.getPose()).makeBoundingBox(x, y, z);
        return level.noCollision(enemy, at) && standable(level, x, y + 0.5, z);
    }

    // ---- the telegraph -----------------------------------------------------------------------------------------

    /**
     * Tells clients where the blow will land (Bs2Enemy's synched telegraph): they draw the area on the floor and fill it
     * as the blow comes. A following area is sent again only when it moved enough to see.
     */
    private void publish(boolean force) {
        Moves.Plan p = enemy.plan;
        AttackZone z = enemy.zone;
        if (p == null || z == null) return;
        TelegraphData old = enemy.telegraph();
        if (!force && old.matches(z, floorY(p))) {
            // A correction too small to send must not move the damage past the visible edge.
            enemy.zone = old.zone();
            if (z.shape() != AttackZone.Shape.CIRCLE) enemy.aim = old.aim();
            return;
        }
        enemy.setTelegraph(TelegraphData.of(z, floorY(p), p.blockable(), p.certain(), enemy.windupStart, enemy.windupEnd));
    }
}
