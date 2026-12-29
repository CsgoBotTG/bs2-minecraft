package dev.bs2mc.entity;

import dev.bs2mc.combat.AttackCue;
import dev.bs2mc.combat.AttackZone;
import dev.bs2mc.combat.BossMoves;
import dev.bs2mc.combat.Formula;
import dev.bs2mc.combat.Moves;
import dev.bs2mc.combat.PlayerCombat;
import dev.bs2mc.combat.PlayerStates;
import dev.bs2mc.combat.TelegraphData;
import dev.bs2mc.combat.progression.CounterStance;
import dev.bs2mc.combat.boss.decision.BossDecision;
import dev.bs2mc.combat.boss.decision.MoveRecovery;
import dev.bs2mc.combat.boss.patterns.DashPath;
import dev.bs2mc.combat.boss.patterns.BlinkStrike;
import dev.bs2mc.combat.boss.patterns.BossStep;
import dev.bs2mc.combat.boss.patterns.BossAdvance;
import dev.bs2mc.combat.boss.patterns.EnemyVitals;
import dev.bs2mc.combat.boss.patterns.DlcExecution;
import dev.bs2mc.combat.boss.patterns.EnemyMana;
import dev.bs2mc.combat.boss.patterns.BossCadence;
import dev.bs2mc.combat.boss.patterns.BossSequence;
import dev.bs2mc.combat.boss.patterns.BossFollow;
import dev.bs2mc.combat.boss.patterns.BossAim;
import dev.bs2mc.combat.boss.patterns.BossTechnique;
import dev.bs2mc.combat.boss.patterns.OrbPursuit;
import dev.bs2mc.combat.boss.patterns.BossSpread;
import dev.bs2mc.combat.boss.patterns.SignatureMove;
import dev.bs2mc.combat.boss.patterns.TheaterMoves;
import dev.bs2mc.combat.boss.patterns.DelayedMove;
import dev.bs2mc.combat.pressure.AttackTempo;
import dev.bs2mc.combat.pressure.PairedTempo;
import dev.bs2mc.combat.pressure.EnemyFlask;
import dev.bs2mc.combat.pressure.FlankPath;
import dev.bs2mc.combat.pressure.EscapeStep;
import dev.bs2mc.combat.pressure.GroupApproach;
import dev.bs2mc.combat.pressure.OrbitCut;
import dev.bs2mc.combat.pressure.PatrolActions;
import dev.bs2mc.combat.pressure.PatrolSeries;
import dev.bs2mc.combat.pressure.PatrolVolley;
import dev.bs2mc.combat.pressure.PatrolLeap;
import dev.bs2mc.combat.pressure.PatrolThrust;
import dev.bs2mc.combat.progression.ArmorEffects;
import dev.bs2mc.combat.pressure.RecentContacts;
import dev.bs2mc.combat.pressure.ShotLane;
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

    // Verified fixes can be switched off independently. Timing and movement trials are opt-in.
    static final boolean PATROL_ACTIONS = Boolean.parseBoolean(System.getProperty("bs2mc.patrolActions", "true"));
    static final boolean DECISIONS = Boolean.parseBoolean(System.getProperty("bs2mc.bossDecisions", "true"));
    private static final boolean WAVES = Boolean.parseBoolean(System.getProperty("bs2mc.bossWaves", "true"));
    private static final boolean ARENA = Boolean.parseBoolean(System.getProperty("bs2mc.bossArena", "true"));
    private static final boolean PATTERNS = Boolean.getBoolean("bs2mc.bossPatterns");
    private static final boolean FLURRY = Boolean.parseBoolean(System.getProperty("bs2mc.flurry", "true"));
    private static final boolean PAIRED = Boolean.parseBoolean(System.getProperty("bs2mc.pairedTempo", "true"));
    private static final boolean PRESSURE = Boolean.getBoolean("bs2mc.pressure");
    static final boolean TRACE = Boolean.getBoolean("bs2mc.combatTrace");

    private static final boolean COVER = Boolean.parseBoolean(System.getProperty("bs2mc.shotCover", "true"));
    private static final boolean GROUPS = Boolean.parseBoolean(System.getProperty("bs2mc.groupApproach", "true"));
    private final FlankPath flank = new FlankPath();
    private final FlankPath intercept = new FlankPath();
    private final OrbitCut orbit = new OrbitCut();
    private final OrbitCut lineOrbit = new OrbitCut();
    private GroupApproach.Slot lineLead;
    private final GroupApproach.Pursuit pursuit = new GroupApproach.Pursuit();
    private int steppingForm = -1;
    private int signatureForm = -1;
    private SignatureMove signature;
    private final Bs2Enemy enemy;
    private final Random rnd = new Random();
    private int repath, chaseTicks, searchTicks, pursued, blockedShotTicks;
    Vec3 lastSeen;
    private int comboTarget;
    private boolean canStepBack, steppingBack, fleeing;
    private double initialAim;
    private boolean bossOpener;
    private double targetFloor;
    private static final boolean FOLLOW = Boolean.parseBoolean(System.getProperty("bs2mc.bossFollow", "true"));
    private boolean following;
    private int followForm = -1;
    private static final boolean ORB = Boolean.parseBoolean(System.getProperty("bs2mc.orbPursuit", "true"));
    private static final boolean SPREAD = Boolean.parseBoolean(System.getProperty("bs2mc.bossSpread", "true"));
    private static final boolean AIM = Boolean.parseBoolean(System.getProperty("bs2mc.bossAim", "true"));
    private Vec3 waveOrigin;
    private boolean guidingOrb;
    private static final boolean TECHNIQUES = Boolean.parseBoolean(System.getProperty("bs2mc.bossTechniques", "true"));
    private SkillData rider;
    private static final boolean ADVANCE = Boolean.parseBoolean(System.getProperty("bs2mc.bossAdvance", "true"));
    private Moves.Plan advancingPlan;
    private boolean spacedSequence;
    private static final boolean VOLLEYS = Boolean.parseBoolean(System.getProperty("bs2mc.patrolVolley", "true"));
    // Present only for a volley. One roll for added states per victim, even when the first shot missed.
    private java.util.Set<Integer> volleyEffects;
    private long lastWindupTick;

    public EnemyCombatGoal(Bs2Enemy enemy) {
        this.enemy = enemy;
        this.setFlags(EnumSet.of(Goal.Flag.MOVE, Goal.Flag.LOOK, Goal.Flag.JUMP));
    }

    private boolean targetOk() {
        LivingEntity t = enemy.getTarget();
        return t != null && t.isAlive() && !(t instanceof Player p && (p.isSpectator() || p.isCreative()
                || dev.bs2mc.story.PartyDeath.downed(p) || PlayerCombat.loading(p) || !enemy.canEngage(p)));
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
        canStepBack = steppingBack = fleeing = false;
        flank.clear(enemy);
        intercept.clear(enemy);
        orbit.reset();
        pursuit.reset();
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
                if (!fleeing || enemy.phase() != Bs2Enemy.Phase.RECOVER || target == null
                        || target.getId() != enemy.windupTarget || !enemy.getSensing().hasLineOfSight(target)) stop();
                if ((enemy.timer -= DT) <= 0) {
                    if (fleeing) stop();
                    canStepBack = GROUPS && enemy.patrol() && enemy.phase() == Bs2Enemy.Phase.RECOVER
                            && enemy.style == Moves.Style.PROJECTILE;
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
        lineLead = AIM && ARENA && enemy.isBoss() && enemy.onGround() && target.onGround()
                && Math.abs(enemy.getY() - target.getY()) < .5 && enemy.getSensing().hasLineOfSight(target)
                ? lineOrbit.lead(level.getGameTime(), target.getId(), target.getX(), target.getZ(),
                        target.getX() - enemy.getX(), target.getZ() - enemy.getZ()) : null;
        enemy.cooldown -= DT;
        enemy.getLookControl().setLookAt(target, 30.0F, 30.0F);
        double body = enemy.getBbWidth() / 2.0;
        double dist = Math.hypot(target.getX() - enemy.getX(), target.getZ() - enemy.getZ());
        // The rabbits and shards only have Escape, Wait or Cry. They should not chase the player between runs.
        if (PATROL_ACTIONS && !enemy.isBoss() && EscapeStep.passive(enemy.actions())) {
            stop();
            if (dist <= 4 && enemy.cooldown <= 0 && enemy.getSensing().hasLineOfSight(target)
                    && attackersOn(level, target) < MAX_ATTACKERS)
                begin(level, target, chooseSkill(level), true);
            return;
        }
        double preferred = preferredRange();
        double reach = body + (1.8 + preferred) * M;
        double strike = enemy.isBoss() ? Math.max(reach, body + 4.5 * M) : reach;
        boolean closingForDisc = false;
        if (enemy.usesActionTable() && enemy.pending != null && enemy.cooldown <= 0
                && !BossDecision.retain(available(level), enemy.pending.id())) {
            traceDecision(level, "invalidated", enemy.pending.id());
            enemy.pending = null;
        }
        // a boss: a skill with a move of its own starts from wherever that move reaches (a charge from afar, a leap,
        // a rain of blows...); its other skills wait until it is close (VR combat/enemies.js)
        if (enemy.isBoss() && enemy.cooldown <= 0 && level.getGameTime() >= enemy.nextMove && attackersOn(level, target) < MAX_ATTACKERS) {
            if (enemy.pending == null) enemy.pending = chooseSkill(level);
            if (family(enemy.pending) != null) {
                SkillData s = enemy.pending;
                enemy.skill = s;
                enemy.style = Moves.style(s);
                enemy.comboStep = 0;
                if (beginMove(level, target, s, true)) {
                    if (RECOVERY && enemy.usesActionTable()) enemy.recovery.start(s, level.getGameTime());
                    enemy.pending = null;
                    return;
                }
                // A stationary spin with an out-of-reach target must close in, not fall back to a large generic circle.
                if (ARENA && BossMoves.family(s) == BossMoves.Family.SPIN) {
                    closingForDisc = true;
                    reach = body + 2.2 * M;
                }
            }
        }
        boolean patrol = enemy.patrol();
        if (patrol && target.getId() != pursued) blockedShotTicks = 0;
        boolean grounded = enemy.onGround() || enemy.isInLiquid() || enemy.isPassenger();
        boolean visible = enemy.getSensing().hasLineOfSight(target);
        if (canStepBack || steppingBack) {
            boolean first = canStepBack;
            canStepBack = false;
            steppingBack = enemy.cooldown > 0 && target.getId() == enemy.windupTarget && visible && patrol
                    && enemy.onGround() && !enemy.isInLiquid() && !enemy.isPassenger()
                    && Math.abs(enemy.getY() - target.getY()) < .5 && dist < reach - M
                    && (!first || (dist <= 3.5 && covered(level, target)))
                    && flank.withdraw(level, enemy, target, reach, p -> PatrolNavigation.nodeAt(p, enemy.getBbWidth()), first);
            if (steppingBack) return;
            flank.clear(enemy);
        }
        // A dedicated leaper may open at range. Mixed fighters still roll their normal actions.
        if (PATROL_ACTIONS && !enemy.isBoss() && dist >= strike + .3 * M && dist <= PatrolLeap.METRES * M
                && enemy.cooldown <= 0 && visible && enemy.onGround() && enemy.tickCount % 5 == 0
                && enemy.actions().size() == 1 && enemy.actions().getFirst().skillId() == PatrolLeap.SKILL
                && attackersOn(level, target) < MAX_ATTACKERS && BossDecision.retain(available(level), PatrolLeap.SKILL)) {
            var band = leapBand(level, target);
            if (band != null && band.radius() >= dist) {
                begin(level, target, skill(PatrolLeap.SKILL), true);
                return;
            }
        }
        boolean blockedShot = false;
        if (!closingForDisc && enemy.cooldown <= 0 && dist < strike + 0.3 * M && visible && attackersOn(level, target) < MAX_ATTACKERS) {
            SkillData s = enemy.pending != null ? enemy.pending : chooseSkill(level);
            Moves.Style style = Moves.style(s);
            Moves.Plan plan = ordinaryPlan(s, style, body / M);
            double opening = Double.POSITIVE_INFINITY;
            if (style == Moves.Style.MELEE && plan != null && plan.shape() == AttackZone.Shape.SECTOR) {
                opening = Moves.openingRange(plan, enemy.isBoss()) * M;
            } else if ((patrol || style == Moves.Style.MELEE) && plan != null && plan.shot()) {
                // On stairs an eye ray can see over the very step that clips the horizontal warning.
                double aim = Math.atan2(target.getZ() - enemy.getZ(), target.getX() - enemy.getX());
                // A jump can expose a firing line for one tick, then land behind the same riser.
                opening = grounded ? shotReach(clearRun(level, aim, dist), target.getBbWidth()) : 0;
                if (style == Moves.Style.MELEE) opening = Math.min(opening, (plan.radius() - .3) * M);
            }
            // Keep the original choice while closing. Revalidate it above on every tick so an
            // HP transition, charge expiring or new target still supersedes it before commitment.
            if (ARENA && enemy.isBoss() && level.getGameTime() < enemy.nextMove
                    && MoveRecovery.preserve(family(s), s)) {
                if (enemy.pending == null) traceDecision(level, "hold", s.id());
                enemy.pending = s;
            } else if (dist <= opening) {
                begin(level, target, s, true);
                return;
            } else {
                if (plan != null && plan.shot() && ++blockedShotTicks >= Bs2Enemy.UNSEEN_TICKS) {
                    // A visible high ledge need not have stairs. Release the queued shot for
                    // normal skill selection without spending an action or starting recovery.
                    enemy.pending = null;
                    stop();
                    return;
                }
                blockedShot = plan != null && plan.shot();
                // Close in with the same skill, without rolling a different attack on every step.
                enemy.pending = s;
                reach = opening;
            }
        }
        boolean mobile = GROUPS && !enemy.isBoss() && visible
                && enemy.onGround() && !enemy.isInLiquid() && !enemy.isPassenger();
        boolean melee = mobile && preferred == 0 && Math.abs(target.getY() - enemy.getY()) < 0.5;
        boolean spread = (melee && dist < 9 && (dist > reach - 0.2 * M || enemy.cooldown <= 0))
                || (mobile && patrol && blockedShot && dist >= 3.5 && Math.abs(target.getY() - enemy.getY()) <= 2);
        if (!spread) flank.clear(enemy);
        if (!spread && !shouldChase(dist, reach, visible)) {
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
            if (melee) speed = pursuit.speed(level.getGameTime(), target.getId(), target.getX(), target.getZ(),
                    target.getX() - enemy.getX(), target.getZ() - enemy.getZ(), base, speed, 1 + MapWorld.PACE_UP);
            else pursuit.reset();
        }
        if (spread && flank.move(level, enemy, target, blockedShot ? strike : reach, speed, blockedShot,
                p -> PatrolNavigation.nodeAt(p, enemy.getBbWidth()))) {
            repath = 0;
            return;
        }
        if (spread && !shouldChase(dist, reach, visible)) {
            stop();
            return;
        }
        // The lead pursuer can cut across an orbit. Formation slots and firing lanes take priority.
        // Bosses keep their own movement speed and only cut when closing for a close-range attack.
        boolean closeBoss = ARENA && enemy.isBoss() && visible && !enemy.dinah() && enemy.onGround()
                && Math.abs(target.getY() - enemy.getY()) < .5 && (closingForDisc || preferred == 0
                || enemy.pending != null && Moves.style(enemy.pending) == Moves.Style.MELEE);
        if (closeBoss && enemy.arenaRadius() > 0 && dist > 6) {
            double base = enemy.getAttribute(Attributes.MOVEMENT_SPEED).getBaseValue() / dev.bs2mc.combat.Tune.get("enemySpeed");
            speed = Moves.closingSpeed(enemy.enemyId(), dist, base, 1 + MapWorld.PACE_UP);
        }
        var slot = (patrol && melee || closeBoss) ? orbit.observe(level.getGameTime(), target.getId(),
                target.getX(), target.getZ(), target.getX() - enemy.getX(), target.getZ() - enemy.getZ()) : null;
        if (intercept.intercept(level, enemy, target, reach, speed,
                p -> PatrolNavigation.nodeAt(p, enemy.getBbWidth()), slot)) {
            repath = 0;
            return;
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

    /** Only a nearby ally engaged at arm's length gives a shooter room to withdraw. */
    private boolean covered(ServerLevel level, LivingEntity target) {
        return !level.getEntitiesOfClass(Bs2Enemy.class, target.getBoundingBox().inflate(3.5, 1, 3.5),
                ally -> ally != enemy && ally.patrol() && ally.isAlive() && ally.getTarget() == target
                        && ally.distanceToSqr(target) <= 3.5 * 3.5 && ally.phase() != Bs2Enemy.Phase.STAGGER
                        && ally.getSensing().hasLineOfSight(target) && ally.actions().stream()
                                .anyMatch(a -> Moves.style(skill(a.skillId())) == Moves.Style.MELEE)).isEmpty();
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

    private static final boolean RECOVERY = Boolean.parseBoolean(System.getProperty("bs2mc.skillRecovery", "true"));
    private static final boolean VITALS = Boolean.parseBoolean(System.getProperty("bs2mc.enemyVitals", "true"));

    private List<EnemyData.Action> available(ServerLevel level) {
        var actions = enemy.actions();
        if (RECOVERY) actions = enemy.recovery.filter(actions, level.getGameTime());
        if (!enemy.isBoss()) actions = actions.stream().filter(a -> PatrolActions.valid(a,
                id -> Bs2Game.skill(id) != null, id -> Bs2Game.state(id) != null)).toList();
        if (enemy.nextRecovery > level.getGameTime())
            actions = actions.stream().filter(a -> !EnemyVitals.restoresHp(Bs2Game.skill(a.skillId()))).toList();
        return EnemyFlask.pool(actions, enemy.actionTurn, enemy.statesNow(),
                enemy.getHealth() / enemy.getMaxHealth(), StoryState.get(level.getServer())::sw, enemy.flaskUsed);
    }

    private SkillData chooseSkill(ServerLevel level) {
        var actions = enemy.actions();
        int id;
        if (enemy.usesActionTable()) {
            var pool = available(level);
            id = pool.isEmpty() ? 1 : pool.get(Moves.pickAction(pool.stream()
                    .mapToInt(EnemyData.Action::rating).toArray(), rnd)).skillId();
            if (pool.isEmpty()) traceDecision(level, "empty-pool", id);
        } else {
            if (enemy.dinah()) actions = dinahActions(actions, enemy.actionTurn, enemy.statesNow());
            id = chooseAction(actions, enemy.getHealth() / enemy.getMaxHealth(), StoryState.get(level.getServer()), rnd);
        }
        SkillData selected = skill(id);
        traceDecision(level, selected.id() == id ? "choose" : "missing", id);
        return selected;
    }

    private void traceDecision(ServerLevel level, String reason, int skillId) {
        if (!TRACE) return;
        var target = enemy.getTarget();
        com.mojang.logging.LogUtils.getLogger().info(
                "combat: {} E{} #{} tick={} turn={} hp={} phase={} states={} skill={} family={} target={} distance={} visible={} nextMove={}",
                reason, enemy.enemyId(), enemy.getId(), level.getGameTime(), enemy.actionTurn, enemy.getHealth(),
                enemy.bossPhase(), enemy.statesNow(), skillId, enemy.move != null ? enemy.move.family() : BossMoves.family(skill(skillId)),
                target == null ? -1 : target.getId(), target == null ? -1 : enemy.distanceTo(target),
                target != null && enemy.hasLineOfSight(target), enemy.nextMove);
    }

    static List<EnemyData.Action> dinahActions(List<EnemyData.Action> actions, int turn, java.util.Set<Integer> states) {
        return actions.stream().filter(a -> BossDecision.onTurn(a, turn, states)).toList();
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
        begin(level, target, s, false);
    }

    private void begin(ServerLevel level, LivingEntity target, SkillData s, boolean selected) {
        boolean technique = TECHNIQUES && ARENA && selected && enemy.isBoss() && !following;
        if (technique && FLURRY && (s.id() == 350 || s.id() == 596 || s.id() == 597))
            s = BossTechnique.variant(enemy.enemyId(), s, enemy.statesNow(), Bs2Game::skill);
        rider = technique ? BossTechnique.rider(enemy.enemyId(), s, Bs2Game::skill) : null;
        startAction(level, target, s, selected);
        if (RECOVERY && enemy.usesActionTable() && enemy.pending == null) enemy.recovery.start(s, level.getGameTime());
    }

    private void startAction(ServerLevel level, LivingEntity target, SkillData s, boolean selected) {
        // Force Action (339) supersedes both a queued attack and any move already winding up.
        enemy.pending = null;
        followForm = FOLLOW && selected && ARENA && enemy.isBoss() && !following ? enemy.enemyId() : -1;
        // S931 is a scope-zero marker with no effects. Its only action is to launch S932.
        if (followForm == 543 && s.id() == 931 && s.effects().isEmpty()) {
            var opener = BossFollow.next(followForm, s, Bs2Game::skill, 0);
            if (opener != null) s = opener;
        }
        steppingForm = ARENA && enemy.isBoss() && BossStep.available(enemy.enemyId(), s, selected)
                ? enemy.enemyId() : -1;
        if (enemy.phase() == Bs2Enemy.Phase.WINDUP) enemy.setPhase(Bs2Enemy.Phase.CHASE);
        enemy.skill = s;
        enemy.style = Moves.style(s);
        enemy.comboStep = 0;
        stop();
        traceDecision(level, "begin", s.id());
        switch (enemy.style) {
            case WAIT -> {                                   // VX Ace's "wait and see" (Cackle): a long opening, and it shows
                enemy.finishAction(Bs2Enemy.Phase.RECOVER);
                enemy.timer = Moves.WAIT_OPENING;
                if (selected) enemy.waitOpening(target);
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
        if (enemy.isBoss() && level.getGameTime() >= enemy.nextMove && beginMove(level, target, s, selected)) return;
        // During the move cooldown the generic sure-hit fallback would turn the charge into a 14 m circle.
        if (enemy.isBoss() && (requiresCharge(enemy.enemyId(), s)
                || (selected && ARENA && level.getGameTime() < enemy.nextMove && delayed(s) != null))) {
            enemy.pending = s;
            return;
        }
        if (enemy.isBoss() && BossMoves.family(s) != null)
            traceDecision(level, level.getGameTime() < enemy.nextMove ? "generic-cooldown" : "generic-fit", s.id());
        int agi = enemy.params()[6];
        enemy.plan = ordinaryPlan(s, enemy.style, enemy.getBbWidth() / 2.0 / M);
        AttackZone prepared = null;
        if (leaping()) {
            var band = leapBand(level, target);
            if (band != null && band.contains(target.getX(), target.getZ(), target.getBbWidth() / 2.0)) prepared = band;
            // On stairs, keep the same damage and a short blockable swipe instead of crossing a gap.
            enemy.plan = prepared != null
                    ? PatrolLeap.plan(enemy.getBbWidth() / (2.0 * M))
                    : Moves.plan(Moves.PLAIN_ATTACK, Moves.Style.MELEE, false, enemy.getBbWidth() / (2.0 * M));
        }
        if (ARENA && enemy.isBoss()) {
            double radius = enemy.getBbWidth() / (2.0 * M);
            var sequence = selected ? BossSequence.of(enemy.enemyId(), s) : null;
            spacedSequence = sequence != null || (TECHNIQUES && selected && enemy.enemyId() == 194 && s.id() == 598);
            enemy.plan = sequence == null ? BossCadence.melee(s, enemy.plan, radius)
                    : sequence.ordinary(enemy.plan, radius);
        }
        if (rider != null && rider.id() == 675)
            enemy.plan = BossTechnique.warning(enemy.getBbWidth() / (2.0 * M));
        if (following) {
            enemy.plan = BossFollow.ordinary(s, enemy.plan, enemy.getBbWidth() / (2.0 * M));
            if (enemy.enemyId() == 543 && s.id() == 933) spacedSequence = true;
        }
        dlcPlan = ARENA && VITALS && enemy.isBoss()
                ? DlcExecution.plan(enemy.enemyId(), s, enemy.getBbWidth() / (2.0 * M), selected) : null;
        boolean execution = dlcPlan != null || (enemy.plan != null && Moves.executes(s));
        if (dlcPlan != null) enemy.plan = dlcPlan;
        else if (execution) enemy.plan = enemy.plan.asExecution();
        double t = Moves.windupTime(s, enemy.style, agi) * Moves.beat(enemy.plan, false, rnd);
        t = Moves.openingTime(enemy.plan, enemy.isBoss(), execution, t) * dev.bs2mc.combat.Tune.get("windup");
        if (enemy.bossPhase() > 0) t *= 0.85;                // its later phase: faster, never too fast to read
        enemy.timer0 = Math.max(execution ? Moves.EXECUTION_WINDUP : Moves.MIN_WINDUP, t);
        if (following || rider != null && rider.id() == 675) enemy.timer0 = Math.max(enemy.timer0, 1.5);
        if (followForm == 543 && s.id() == 932) enemy.timer0 = Math.max(enemy.timer0, Moves.WAIT_OPENING);
        // Roll before the first telegraph so the player can anticipate the follow-up.
        enemy.comboLen = enemy.style == Moves.Style.MELEE && enemy.plan != null && !enemy.plan.certain() && !enemy.plan.heavy()
                ? Moves.comboLength(agi, rnd) : 1;
        int swings = flurryLength();
        advancingPlan = ADVANCE && ARENA && selected && !following && enemy.isBoss() && swings > 1
                && BossAdvance.available(enemy.enemyId(), s, enemy.plan) ? enemy.plan : null;
        if (swings > 0) enemy.comboLen = swings;
        else if (!enemy.isBoss() && enemy.plan != null && enemy.plan.hits() > 1) enemy.comboLen = 1;
        if (leaping() || (following && swings == 0)) enemy.comboLen = 1;
        if (s.id() == EnemyFlask.ID && enemy.usesActionTable() && !enemy.flaskUsed) {
            level.playSound(null, enemy.blockPosition(), SoundEvents.GENERIC_DRINK.value(), SoundSource.HOSTILE, 1F, .9F);
            level.sendParticles(new DustParticleOptions(0xB62233, 1.5F), enemy.getX(), enemy.getEyeY(), enemy.getZ(),
                    10, .2, .2, .2, 0);
        }
        if (execution) level.playSound(null, enemy.getX(), enemy.getY(), enemy.getZ(), SoundEvents.WITHER_AMBIENT, SoundSource.HOSTILE, 1.2F, 0.6F);
        startWindup(level, target, prepared);
    }

    private static final boolean COUNTERS = Boolean.parseBoolean(System.getProperty("bs2mc.enemyCounters", "true"));
    private Moves.Plan counterPlan;
    private Moves.Plan dlcPlan;

    boolean canCounter() {
        return COUNTERS && enemy.usesActionTable()
                && (enemy.phase() == Bs2Enemy.Phase.CHASE || enemy.phase() == Bs2Enemy.Phase.RECOVER)
                && enemy.counter.available(enemy.level().getGameTime()) && !enemy.restricted() && enemy.getTarget() != null;
    }

    void counter(ServerLevel level, Player player, SkillData hit) {
        if (!canCounter() || !CounterStance.physical(hit)
                || !Bs2Enemy.fighter(player) || PlayerCombat.loading(player) || dev.bs2mc.story.PartyDeath.downed(player)
                || !enemy.hasLineOfSight(player) || attackersOn(level, player) >= MAX_ATTACKERS) return;
        int id = CounterStance.response(enemy.enemyId(), enemy.statesNow(), rnd.nextDouble());
        if (id == 0) return;
        var answer = skill(id);
        boolean execution = id == 305 || id == 512 || Moves.executes(answer);
        var plan = CounterStance.plan(enemy.isBoss(), enemy.getBbWidth() / (2.0 * M), execution);
        if (enemy.distanceTo(player) > plan.radius() * M + player.getBbWidth() * .5) return;
        stop();
        enemy.pending = null;
        enemy.skill = answer;
        enemy.style = Moves.Style.MELEE;
        enemy.comboStep = 0;
        enemy.comboLen = 1;
        spacedSequence = false;
        rider = null;
        enemy.plan = counterPlan = plan;
        enemy.timer0 = execution ? Moves.EXECUTION_WINDUP : .6;
        enemy.counter.spend(level.getGameTime());
        traceDecision(level, "counter", id);
        startWindup(level, player);
        level.sendParticles(ParticleTypes.ENCHANTED_HIT, enemy.getX(), enemy.getEyeY(), enemy.getZ(),
                14, .35, .25, .35, .1);
    }

    private Moves.Plan ordinaryPlan(SkillData skill, Moves.Style style, double body) {
        var plan = Moves.plan(skill, style, enemy.isBoss(), body);
        return PATROL_ACTIONS ? PatrolThrust.plan(skill, style, enemy.isBoss(), body, plan) : plan;
    }

    private boolean leaping() {
        return PATROL_ACTIONS && !enemy.isBoss() && enemy.skill.id() == PatrolLeap.SKILL;
    }

    private AttackZone leapBand(ServerLevel level, LivingEntity target) {
        if (!enemy.onGround() || Math.abs(enemy.getY() - target.getY()) > .5) return null;
        double aim = Math.atan2(target.getZ() - enemy.getZ(), target.getX() - enemy.getX());
        var p = PatrolLeap.plan(enemy.getBbWidth() / (2.0 * M));
        var band = AttackZone.line(enemy.getX(), enemy.getZ(), aim, clearRun(level, aim, p.radius() * M), p.width() * M);
        return PatrolLeap.clip(level, enemy, band, enemy.getY());
    }

    private int flurryLength() {
        // S933 deals HP loss only, so the usual ATK-based flurry detector cannot split it.
        if (spacedSequence && enemy.plan != null && enemy.skill != null && enemy.enemyId() == 543 && enemy.skill.id() == 933)
            return enemy.plan.hits();
        if (ARENA && enemy.isBoss() && BossCadence.series(enemy.enemyId(), enemy.skill, enemy.plan))
            return enemy.plan.hits();
        if (!enemy.isBoss()) return FLURRY ? PatrolSeries.swings(enemy.skill, enemy.plan) : 0;
        return FLURRY ? BossMoves.flurryLength(enemy.skill, enemy.plan) : 0;
    }

    private void pairedImpact(ServerLevel level, LivingEntity target) {
        long end = enemy.windupEnd;
        long partner = Long.MIN_VALUE;
        // The previous attacker can already be in recovery when a third takes its place.
        // Apply that floor first, then compare with the one other committed warning.
        for (var other : level.getEntitiesOfClass(Bs2Enemy.class, target.getBoundingBox().inflate(32),
                e -> e != enemy && !e.isBoss())) {
            if (other.contacts != null)
                end = other.contacts.earliest(target.getId(), end, PlayerCombat.EVADE_COOLDOWN);
            if (!other.isAlive() || other.phase() != Bs2Enemy.Phase.WINDUP || other.plan == null
                    || other.windupTarget != target.getId() || other.plan.certain()) continue;
            partner = other.windupEnd;
        }
        if (partner >= enemy.windupStart)
            end = PairedTempo.wave(enemy.comboStep, enemy.windupStart, end, partner,
                    PlayerCombat.IFRAME_TICKS, PlayerCombat.EVADE_COOLDOWN);
        if (end != enemy.windupEnd) {
            enemy.windupEnd = end;
            enemy.timer0 = (end - enemy.windupStart) / 20.0;
        }
    }

    private void spaceImpact(ServerLevel level, LivingEntity target) {
        var occupied = new java.util.ArrayList<AttackTempo.Contact>();
        long earliest = enemy.windupEnd;
        for (var other : level.getEntitiesOfClass(Bs2Enemy.class, target.getBoundingBox().inflate(32), e -> e != enemy)) {
            if (other.contacts != null)
                earliest = other.contacts.earliest(target.getId(), earliest, PlayerCombat.EVADE_COOLDOWN);
            if (other.phase() != Bs2Enemy.Phase.WINDUP || other.windupTarget != target.getId()) continue;
            if (other.move != null) {
                for (var part : other.moveParts) if (!part.done)
                    occupied.add(new AttackTempo.Contact(other.windupTarget, part.at));
            } else if (other.plan != null) {
                occupied.add(new AttackTempo.Contact(other.windupTarget, other.windupEnd));
            }
        }
        long end = AttackTempo.impact(earliest, target.getId(), occupied, PlayerCombat.EVADE_COOLDOWN);
        if (end != enemy.windupEnd) {
            enemy.windupEnd = end;
            enemy.timer0 = (end - enemy.windupStart) / 20.0;
        }
    }

    private void startWindup(ServerLevel level, LivingEntity target) {
        startWindup(level, target, null);
    }

    private void startWindup(ServerLevel level, LivingEntity target, AttackZone prepared) {
        volleyEffects = null;
        if (VOLLEYS && !enemy.isBoss() && enemy.plan != counterPlan && PatrolVolley.eligible(enemy.skill, enemy.plan)) {
            volleyEffects = new java.util.HashSet<>();
            enemy.comboLen = enemy.plan.hits();
        }
        enemy.windupAge = 0;
        enemy.aim = Math.atan2(target.getZ() - enemy.getZ(), target.getX() - enemy.getX());
        initialAim = enemy.aim;
        bossOpener = ARENA && enemy.isBoss() && !following && !spacedSequence && enemy.plan != counterPlan;
        if (enemy.comboStep == 0) comboTarget = target.getId();
        enemy.windupTarget = target.getId();
        enemy.zone = prepared != null ? prepared : zone(level, target);
        enemy.windupStart = level.getGameTime();
        lastWindupTick = enemy.windupStart;
        // The server used to round the warning down but wait one more tick for the strike.
        enemy.windupEnd = enemy.windupStart + (long) Math.ceil(enemy.timer0 * 20);
        if (PRESSURE && !enemy.isBoss() && enemy.plan != null) spaceImpact(level, target);
        else if (PAIRED && !enemy.isBoss() && enemy.plan != null && !enemy.plan.certain()
                && (enemy.comboStep > 0 || enemy.patrol()))
            pairedImpact(level, target);
        enemy.setPhase(Bs2Enemy.Phase.WINDUP);
        enemy.showCombo();
        traceSwing(level, "start");
        publish(true);
        if (!executionPlan(enemy.plan, enemy.skill)) AttackCue.start(level, enemy, enemy.telegraph());
    }

    private void traceSwing(ServerLevel level, String phase) {
        traceSwing(level, phase, enemy.zone, enemy.windupEnd);
    }

    private boolean executionPlan(Moves.Plan plan, SkillData skill) {
        return Moves.executes(skill) || (plan != null && (plan == dlcPlan || (plan == counterPlan && plan.heavy())));
    }

    private static float executionDamage(Player player) {
        return player.getHealth() < player.getMaxHealth() * Moves.EXECUTION_KILL_BELOW ? player.getHealth() + 1000F
                : (float) (player.getMaxHealth() * Moves.EXECUTION_SHARE);
    }

    private void recordContact(PlayerCombat.Outcome outcome, Player victim) {
        if (outcome == PlayerCombat.Outcome.PERFECT) {
            enemy.perfectGuarded(victim);
            if (!enemy.isBoss() && volleyEffects == null && victim.getId() == enemy.windupTarget
                    && (flurryLength() > 1 || (PlayerCombat.PARRY_ONCE && enemy.comboLen > 1)))
                enemy.comboLen = enemy.comboStep + 1;
        }
        if (PRESSURE || PAIRED && !enemy.isBoss()) {
            if (enemy.contacts == null) enemy.contacts = new RecentContacts();
            enemy.contacts.record(victim.getId(), enemy.level().getGameTime(), PlayerCombat.EVADE_COOLDOWN);
        }
        if (TRACE) com.mojang.logging.LogUtils.getLogger().info(
                "combat: contact tick={} source={} skill={} target={} result={} hp={} spectator={} stamina={}",
                enemy.level().getGameTime(), enemy.getId(), enemy.skill.id(), victim.getId(), outcome,
                victim.getHealth(), victim.isSpectator(), PlayerCombat.stamina(victim));
        if (TRACE || dev.bs2mc.dev.DevShot.ON)
            com.mojang.logging.LogUtils.getLogger().info("devShot: blow #{} start={} result={} target={}",
                    enemy.getId(), enemy.windupStart, outcome, victim.getId());
    }

    private void traceSwing(ServerLevel level, String phase, AttackZone z, long end) {
        if ((!TRACE && !dev.bs2mc.dev.DevShot.ON) || z == null || !(level.getEntity(enemy.windupTarget) instanceof LivingEntity target)) return;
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
        boolean keepOn = (volleyEffects == null || enemy.comboStep == 0)
                && p != dlcPlan && ShotLane.tracks(p, enemy.timer, (ARENA && enemy.isBoss()) || (COVER && p != null && p.shot()));
        boolean tracking = p != dlcPlan && target != null && target.getId() == enemy.windupTarget;
        if (tracking && keepOn && enemy.getSensing().hasLineOfSight(target)) {
            enemy.aim = Math.atan2(target.getZ() - enemy.getZ(), target.getX() - enemy.getX());
            enemy.zone = zone(level, target);
            publish(false);
        } else if (tracking && enemy.style == Moves.Style.MELEE) {
            double bearing = Math.atan2(target.getZ() - enemy.getZ(), target.getX() - enemy.getX());
            double next = bossOpener
                    ? Moves.bossOpeningAim(p, enemy.enemyId(), enemy.comboStep, enemy.timer, initialAim, enemy.aim, bearing)
                    : Moves.openingAim(p, enemy.isBoss(), enemy.comboStep, enemy.timer, initialAim, enemy.aim, bearing);
            if (Math.abs(next - enemy.aim) > 0.001 && enemy.getSensing().hasLineOfSight(target)) {
                enemy.aim = next;
                enemy.zone = zone(level, target);
                publish(true);
            }
        }
        if (COVER && p != null && p.shot() && enemy.zone != null && !keepOn) {
            var clipped = ShotLane.clip(level, enemy, enemy.zone, enemy.telegraph().y() - .1);
            if (clipped.radius() + .001 < enemy.zone.radius()) {
                enemy.zone = clipped;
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
        if (enemy.zone == null) traceDecision(level, "self-release", enemy.skill.id());
        traceSwing(level, "release");
        enemy.releasedBlow();
        strike(level);
        traceSwing(level, "after");
        if (enemy.phase() != Bs2Enemy.Phase.WINDUP) return;     // (something ended it)
        if (volleyEffects != null && enemy.isAlive() && enemy.comboStep + 1 < enemy.comboLen) {
            // Keep the same action and zone. Each release rechecks the wall, victims and their current defenses.
            int step = ++enemy.comboStep;
            int gap = PatrolVolley.offset(step) - PatrolVolley.offset(step - 1);
            enemy.windupEnd += gap;
            enemy.timer = gap / 20.0;
            enemy.showCombo();
            publish(true);
            traceSwing(level, "start");
            return;
        }
        if (p != null && p == counterPlan) {
            // A reaction neither consumes a charged action nor advances a scripted turn.
            enemy.setPhase(Bs2Enemy.Phase.RECOVER);
            enemy.timer = .65;
            enemy.plan = counterPlan = null;
            enemy.zone = null;
        } else if (!chainNext(level, target)) {
            if (follow(level, target)) return;
            enemy.finishAction(Bs2Enemy.Phase.RECOVER);
            // Grant S675 after finishAction has consumed the previous preparation.
            if (rider != null && enemy.isAlive()) {
                if (rider.id() == 675 && enemy.enemyId() == 447) enemy.selfBuff(level, rider);
                else if (BossTechnique.swordsman(enemy.enemyId())) enemy.swordMark(rider.id() - 287);
                rider = null;
            }
            enemy.timer = fleeing ? 1.1 : leaping() ? 1 : Moves.recoverTime(p) + rnd.nextDouble() * 0.2;
            enemy.plan = null;
            enemy.zone = null;
        }
    }

    /** Extra cast in the original turn. No queued task can survive a break, form change or retarget. */
    private boolean follow(ServerLevel level, LivingEntity target) {
        if (followForm != enemy.enemyId() || target == null || target.getId() != enemy.windupTarget
                || !enemy.isAlive() || !targetOk() || target != enemy.getTarget() || enemy.restricted()
                || !enemy.hasLineOfSight(target) || attackersOn(level, target) >= MAX_ATTACKERS) return false;
        var s = enemy.skill;
        if (s.note() == null || !s.note().contains("使用後追加行動")) return false;
        var next = BossFollow.next(followForm, s, Bs2Game::skill, rnd.nextDouble());
        if (next == null || (enemy.enemyId() == 543 && !VITALS && next.id() == 937)) return false;
        double body = enemy.getBbWidth() / (2.0 * M);
        double distance = enemy.distanceTo(target) / M;
        var fam = BossMoves.family(next);
        if (fam != null) {
            if (!BossMoves.fitsArena(fam, distance, body, target.getBbWidth() / (2.0 * M), true)) return false;
        } else if (distance > (Moves.style(next) == Moves.Style.MELEE ? body + 3.6 : 12)) return false;
        var raw = dev.bs2mc.rpg.Skills.raw(next.id());
        if (raw == null || raw.i("mp_cost") > enemy.mp()) return false;
        if (RECOVERY && !enemy.recovery.ready(next.id(), level.getGameTime())) return false;
        traceDecision(level, "follow", next.id());
        boolean special = enemy.move != null;
        long saved = enemy.nextMove;
        enemy.nextMove = 0;
        following = true;
        try {
            begin(level, target, next, true);
        } finally {
            following = false;
        }
        // Permit only the next verified edge. Each release rechecks the form, range, target,
        // sight, cooldown and MP. A cancelled swing leaves no queued follow-up.
        if (BossFollow.continues(enemy.enemyId(), next.id()) && enemy.phase() == Bs2Enemy.Phase.WINDUP)
            followForm = enemy.enemyId();
        if (enemy.move == null)
            enemy.nextMove = special ? level.getGameTime() + Math.round((2.5 + rnd.nextDouble() * 2.5) * 20) : saved;
        if (raw.i("mp_cost") > 0) enemy.addGameMp(-raw.i("mp_cost"));
        return true;
    }

    /** Never step into another body, through an event door, or off a ledge. Let ordinary
     * Minecraft collision handle the final displacement before computing the next sector. */
    private void advanceFlurry(ServerLevel level, LivingEntity target, Moves.Plan p) {
        if (!enemy.onGround() || enemy.isPassenger() || enemy.isInLiquid()
                || Math.abs(target.getY() - enemy.getY()) > .5) return;
        double dx = target.getX() - enemy.getX(), dz = target.getZ() - enemy.getZ();
        double d = Math.hypot(dx, dz);
        double step = M * BossAdvance.step(d / M, enemy.getBbWidth() / (2.0 * M),
                p.radius(), target.getBbWidth() / (2.0 * M));
        if (step < .05) return;
        Vec3 delta = new Vec3(dx * step / d, 0, dz * step / d);
        Vec3 from = enemy.position().add(0, .75, 0);
        AABB swept = enemy.getBoundingBox().expandTowards(delta);
        if (!level.noCollision(enemy, swept) || !clearStep(level, from, from.add(delta))
                || !level.getEntitiesOfClass(LivingEntity.class, swept, other -> other != enemy && other.isAlive()).isEmpty())
            return;
        for (int i = 1; i <= 3; ++i) {
            Vec3 at = enemy.position().add(delta.scale(i / 3.0));
            var floor = net.minecraft.core.BlockPos.containing(at.x, at.y - .05, at.z);
            if (!level.getBlockState(floor).isFaceSturdy(level, floor, net.minecraft.core.Direction.UP)
                    || !level.getFluidState(floor.above()).isEmpty() || !fits(level, at.x, at.y, at.z)) return;
        }
        enemy.move(net.minecraft.world.entity.MoverType.SELF, delta);
        traceDecision(level, "advance", enemy.skill.id());
    }

    /** A string of blows: after a plain melee blow now and then one or two more, each laid where the player is now. */
    private boolean chainNext(ServerLevel level, LivingEntity target) {
        Moves.Plan p = enemy.plan;
        if (target == null || target != enemy.getTarget() || !targetOk()
                || enemy.style != Moves.Style.MELEE || p == null
                || ((p.heavy() || p.certain()) && !(ARENA && enemy.isBoss()
                        && BossCadence.series(enemy.enemyId(), enemy.skill, p)))) {
            enemy.comboStep = 0;
            return false;
        }
        if (++enemy.comboStep >= enemy.comboLen || target.getId() != comboTarget
                || !enemy.getSensing().hasLineOfSight(target) || !Moves.canChain(p, enemy.isBoss(),
                Math.hypot(target.getX() - enemy.getX(), target.getZ() - enemy.getZ()) / M,
                target.getBbWidth() / (2.0 * M))) {
            enemy.comboStep = 0;
            return false;
        }
        if (ARENA && enemy.isBoss() && flurryLength() > 1) {
            if (enemy.distanceTo(target) > p.radius() * M + target.getBbWidth() / 2) {
                enemy.comboStep = 0;
                return false;
            }
            if (p == advancingPlan) advanceFlurry(level, target, p);
            enemy.timer0 = enemy.comboStep == enemy.comboLen - 1 ? 1.0 : .8;
            startWindup(level, target);
            return true;
        }
        enemy.timer0 = Math.max(Moves.MIN_COMBO_WINDUP, (0.42 + rnd.nextDouble() * 0.18) * Moves.beat(p, true, rnd));
        if (GROUPS && !enemy.isBoss() && target instanceof Player && flurryLength() > 1
                && PatrolSeries.spread(enemy.skill) && level.players().size() > 1) {
            // Redirect only a fresh warning. Existing zones, aggro and the player's defence remain independent.
            var eligible = level.players().stream().filter(pl -> Bs2Enemy.fighter(pl) && enemy.canAttack(pl)
                    && Math.abs(pl.getY() - enemy.getY()) <= 1 && enemy.distanceTo(pl) <= p.radius() * M + pl.getBbWidth() / 2
                    && enemy.getSensing().hasLineOfSight(pl) && attackersOn(level, pl) < MAX_ATTACKERS).toList();
            if (eligible.isEmpty()) {
                enemy.comboStep = 0;
                return false;
            }
            int next = PatrolSeries.next(enemy.windupTarget, eligible.stream().mapToInt(Player::getId).toArray());
            if (next != enemy.windupTarget) enemy.timer0 = Math.max(Moves.MIN_WINDUP, enemy.timer0);
            for (Player candidate : eligible) if (candidate.getId() == next) target = candidate;
        }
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

    private void loseMana(Player pl, SkillData s, int[] me, int[] hero, double share, int hits, int prior) {
        if (!VITALS || share <= 0 || hero[1] <= 0 || !EnemyMana.affects(s)
                || !(pl instanceof net.minecraft.server.level.ServerPlayer player)
                || !player.isAlive() || player.isCreative() || dev.bs2mc.story.PartyDeath.downed(player)) return;
        int current = dev.bs2mc.rpg.Hero.mp(player);
        if (current <= 0) return;
        double base = EnemyMana.formula(s) ? EnemyMana.base(s, me, hero, rnd.nextDouble())
                * dev.bs2mc.rpg.Skills.heroElementRate(pl, s.id()) * ArmorEffects.incoming(pl, s) : 0;
        int lost = EnemyMana.loss(s, current, hero[1], dev.bs2mc.rpg.Skills.recoveryRate(player),
                base, share * dev.bs2mc.combat.Tune.get("enemyDamage"), hits, prior);
        if (lost <= 0) return;
        dev.bs2mc.rpg.Hero.addMp(player, -lost);
        if (s.damageType() == 6) enemy.addGameMp(lost);
    }

    private double contactDamage(Player pl, SkillData s, int[] me, int[] hero, int hits, int prior) {
        if (VITALS && EnemyVitals.takesHp(s) && pl instanceof net.minecraft.server.level.ServerPlayer serverPlayer)
            return EnemyVitals.loss(s, hero[0], dev.bs2mc.rpg.Skills.recoveryRate(serverPlayer), hits, prior);
        return rawDamage(s, me, hero) * hits * dev.bs2mc.rpg.Skills.heroElementRate(pl, s.id())
                * ArmorEffects.incoming(pl, s);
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
            if (s.id() == EnemyFlask.ID) {
                if (!enemy.usesActionTable() || enemy.flaskUsed || enemy.getHealth() > enemy.getMaxHealth() * .5F) return;
                enemy.flaskUsed = true;
                v += EnemyFlask.recovery(s, enemy.maxHp());
            } else if (VITALS && enemy.usesActionTable() && EnemyVitals.restoresHp(s)) {
                if (enemy.nextRecovery > level.getGameTime()) return;
                enemy.nextRecovery = level.getGameTime() + EnemyVitals.REST;
                v += EnemyVitals.recovery(s, enemy.maxHp());
            }
            enemy.heal((float) (v * enemy.hpScale()));
            level.sendParticles(ParticleTypes.HAPPY_VILLAGER, enemy.getX(), enemy.getY() + enemy.getBbHeight() * 0.5, enemy.getZ(), 12, 0.4, 0.6, 0.4, 0);
            return;
        }
        AttackZone z = enemy.zone;
        if (enemy.style == Moves.Style.BUFF) {                // on itself: a charge, a guard, "unbreakable"
            if (VITALS && enemy.usesActionTable() && EnemyVitals.selfStun(s)) {
                var cost = Formula.parse(s.formula());
                enemy.exposeAfterMiss(cost == null ? 0 : (int) cost.eval(me, me));
                return;
            }
            if (PATROL_ACTIONS && !enemy.isBoss() && s.id() == EscapeStep.SKILL) {
                var threat = enemy.getTarget();
                if (targetOk() && threat.getId() == enemy.windupTarget && enemy.onGround() && !enemy.isPassenger()
                        && !enemy.isInLiquid() && enemy.getSensing().hasLineOfSight(threat)
                        && Math.abs(threat.getY() - enemy.getY()) <= .5) {
                    fleeing = flank.escape(level, enemy, threat, pos -> PatrolNavigation.nodeAt(pos, enemy.getBbWidth()));
                    level.sendParticles(ParticleTypes.CLOUD, enemy.getX(), enemy.getY() + .2, enemy.getZ(),
                            7, .3, .1, .3, .02);
                }
                return;
            }
            enemy.selfBuff(level, s);
            // E289's only action is Birth. The other fighters on T344 keep their own openings.
            if (enemy.enemyId() == 289 && s.id() == 564 && enemy.phase() == Bs2Enemy.Phase.WINDUP)
                enemy.waitOpening(enemy.getTarget());
            if (steppingForm == enemy.enemyId() && enemy.phase() == Bs2Enemy.Phase.WINDUP)
                stepAside(level);
            return;
        }
        if (p == null || z == null) return;                  // a debuff without an area: nothing to land
        double y = enemy.telegraph().y();
        boolean leap = leaping() && z.shape() == AttackZone.Shape.LINE;
        if (leap) {
            z = PatrolLeap.clip(level, enemy, z, y - .1);
            if (z == null) return;
        }
        strikeEffects(level, p, z, y);
        double reach = z.radius() + 2;
        double padding = TelegraphData.verticalPadding(false);
        AABB box = new AABB(z.x() - reach, y - padding, z.z() - reach,
                z.x() + reach, y + enemy.getBbHeight() + padding, z.z() + reach);
        double drained = 0;                                   // HP taken, in the game's units (an HP drain gives it back)
        for (Player pl : level.getEntitiesOfClass(Player.class, box, pl -> pl.isAlive() && !pl.isSpectator())) {
            if (!enemy.canEngage(pl) || !PlayerCombat.inZone(z, pl) || (DECISIONS && enemy.isBoss() && dev.bs2mc.story.PartyDeath.downed(pl))) continue;
            // Check every victim at release. A lob or a spell already laid on the floor lands independently.
            if (!p.onTarget() && (p == dlcPlan || enemy.style == Moves.Style.MELEE || p.shot()) && !enemy.hasLineOfSight(pl)) continue;
            if (COVER && p.shot() && !ShotLane.reaches(level, enemy, z, y - .1, pl)) continue;
            int[] hero = PlayerCombat.defending(pl, dev.bs2mc.rpg.Hero.params(pl), level.getGameTime());
            int hits = volleyEffects != null || flurryLength() > 0 ? 1 : p.hits();
            double raw = wave && pl instanceof net.minecraft.server.level.ServerPlayer serverPlayer
                    ? waveDamage(s, hero[0], dev.bs2mc.rpg.Skills.recoveryRate(serverPlayer))
                    : contactDamage(pl, s, me, hero, hits, 0);
            float dmg = (float) (raw / hero[0] * pl.getMaxHealth());
            if (executionPlan(p, s)) {                       // an execution: death below 30% of HP, else 60% of max HP
                dmg = executionDamage(pl);
                raw = dmg / pl.getMaxHealth() * hero[0];
            }
            float hpBefore = pl.getHealth(), hpMax = pl.getMaxHealth();
            PlayerCombat.Outcome got = PlayerCombat.takeBlow(level, pl, enemy, dmg, p.blockable(), p.certain());
            recordContact(got, pl);
            double share = got == PlayerCombat.Outcome.HIT ? 1 : got == PlayerCombat.Outcome.GUARDED ? PlayerCombat.GUARD_MULT * ArmorEffects.guard(pl) : 0;
            loseMana(pl, s, me, hero, share, hits, enemy.comboStep);
            if (got == PlayerCombat.Outcome.HIT && raw > 0) PlayerStates.struck(pl, level.getGameTime(), enemy.getRandom());
            // the states the skill adds come with it (VR: even when it does no damage), not past a perfect guard or a dodge
            if (share > 0 && (volleyEffects != null ? volleyEffects.add(pl.getId())
                    : !spacedSequence || enemy.comboStep == 0)) for (SkillData.Effect e : s.addsStates()) {
                StateData st = Bs2Game.state(e.dataId());
                // a guard holds off what would leave one helpless (stun, sleep, paralysis: restriction 4)
                if (st != null && !(got == PlayerCombat.Outcome.GUARDED && st.restriction() >= 4))
                    PlayerStates.tryAdd(level, pl, st, e.value1() * dev.bs2mc.rpg.Hero.stateRate(pl, st.id()), enemy.getRandom());
            }
            if (share > 0 && (s.damageType() == 5 || p.look() == Moves.Look.DRAIN)) drainStream(level, pl);
            if (s.damageType() == 5 && share > 0)
                drained += VITALS ? EnemyVitals.drain(raw * share, hpBefore, pl.getHealth(), hpMax, hero[0]) : raw * share;
        }
        // Resolve guards from the approach side, then move to the free end of the painted band.
        if (leap && enemy.isAlive() && enemy.phase() == Bs2Enemy.Phase.WINDUP)
            dash(level, z.x(), z.z(), z.aim(), z.radius() - enemy.getBbWidth() / 2, y - .1);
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
        if (s.damageType() != 1 && s.damageType() != 5) return 0;  // MP is handled separately after the guard check.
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

    private DelayedMove delayed(SkillData source) {
        return DelayedMove.resolve(enemy.enemyId(), source, Bs2Game::skill);
    }

    /** Lookup only after normal action selection. A form change invalidates the cached signature. */
    private BossMoves.Family family(SkillData source) {
        if (!ARENA || source == null) return BossMoves.family(source);
        // S994 uses a local roar here instead of the full-stage TheaterMoves circle.
        if (VITALS && DlcExecution.matches(enemy.enemyId(), source)) return null;
        var delay = delayed(source);
        if (delay != null) return delay.family();
        var family = TheaterMoves.family(enemy.enemyId(), source);
        if (family != null) return family;
        var sequence = BossSequence.of(enemy.enemyId(), source);
        if (sequence != null) return sequence.family;
        if (signatureForm != enemy.enemyId()) {
            signatureForm = enemy.enemyId();
            signature = SignatureMove.select(Bs2Game.enemy(signatureForm), Bs2Game::skill);
        }
        return signature != null && signature.skillId() == source.id() ? signature.family() : null;
    }

    /** The skill as one of the boss's own moves, if it is one and the player is in its reach: true when it began. */
    private boolean beginMove(ServerLevel level, LivingEntity target, SkillData s, boolean selected) {
        BossMoves.Family fam = selected ? family(s) : BossMoves.family(s);
        if (fam == null) return false;
        var delay = selected && ARENA ? delayed(s) : null;
        boolean special = selected && ARENA && delay == null && signatureForm == enemy.enemyId()
                && signature != null && signature.skillId() == s.id() && TheaterMoves.family(enemy.enemyId(), s) == null;
        double body = enemy.getBbWidth() / 2.0 / M;
        double ex = enemy.getX() / M, ez = enemy.getZ() / M, tx = target.getX() / M, tz = target.getZ() / M;
        double distance = Math.hypot(tx - ex, tz - ez);
        boolean visible = enemy.hasLineOfSight(target);
        if (!(ARENA ? BossMoves.fitsArena(fam, distance, body, target.getBbWidth() / (2.0 * M), visible)
                : BossMoves.fits(fam, distance, body, visible))) return false;
        BossMoves.Run run = (a, max) -> (fam == BossMoves.Family.CHARGE
                ? chargeRun(level, a, max * M) : clearRun(level, a, max * M)) / M;
        if (special && !signature.fits(distance, body, visible)) return false;
        // Intercept the repeated path before showing a single lane. The warning then stays fixed.
        if (selected && !following && !special && delay == null && lineLead != null
                && (fam == BossMoves.Family.GRAB || fam == BossMoves.Family.THRUST)
                && !Moves.executes(s) && visible) {
            double x = target.getX() + lineLead.x(), z = target.getZ() + lineLead.z();
            double bearing = Math.atan2(z - enemy.getZ(), x - enemy.getX());
            if (canSidestep(level, target, x, z) && run.clear(bearing, distance) >= distance - .01) {
                tx = x / M;
                tz = z / M;
            }
        }
        var sequence = selected && ARENA && delay == null ? BossSequence.of(enemy.enemyId(), s) : null;
        BossMoves.Plan plan = sequence != null ? sequence.plan(s, ex, ez, body, tx, tz, enemy.bossPhase(),
                (x, z) -> standable(level, x * M, target.getY(), z * M))
                : special ? signature.plan(ex, ez, body, tx, tz, run)
                : BossMoves.plan(fam, delay == null ? s : delay.impact(), ex, ez, body, tx, tz, rnd, run,
                        (x, z) -> standable(level, x * M, target.getY(), z * M), ARENA ? enemy.bossPhase() : 0);
        if (AIM && ARENA && selected && !special && sequence == null && delay == null && !Moves.executes(s))
            plan = BossAim.align(plan, enemy.bossPhase(), ex, ez, tx, tz, target.getBbWidth() / (2.0 * M), run,
                    (x, z) -> canSidestep(level, target, x * M, z * M));
        if (ARENA && selected && plan.motion() == BossMoves.Motion.BLINK)
            plan = BlinkStrike.arrange(plan, s.id(), enemy.bossPhase(), body, tx, tz,
                    (x, z) -> fits(level, x * M, target.getY() + .1, z * M)
                            && clearStep(level, target.getEyePosition(),
                                    new Vec3(x * M, target.getY() + 1, z * M)));
        if (plan.parts().isEmpty()) return false;
        if (delay != null) {
            plan = delay.prepare(plan);
            enemy.skill = delay.impact();
            enemy.style = Moves.style(enemy.skill);
        }
        boolean execution = ARENA && Moves.executes(s);
        if (execution) plan = plan.execution();
        else if (ARENA && WAVES) plan = BossCadence.spins(plan);
        followForm = FOLLOW && selected && ARENA && !following && delay == null ? enemy.enemyId() : -1;
        spacedSequence = sequence != null;
        guidingOrb = ORB && ARENA && selected && delay == null && !execution && fam == BossMoves.Family.FAR_ORB;
        var originalMarks = plan.parts();
        if (SPREAD && ARENA && selected && !special && !execution && delay == null && sequence == null
                && target instanceof Player primary && enemy.inBattle(primary) && level.players().size() > 1) {
            int limit = BossSpread.targets(plan, s);
            if (limit > 1) {
                var spots = new java.util.ArrayList<BossSpread.Spot>();
                for (var p : level.players()) {
                    if (p == primary || !enemy.inBattle(p) || !enemy.canAttack(p) || PlayerCombat.loading(p)
                            || dev.bs2mc.story.PartyDeath.downed(p) || Math.abs(p.getY() - primary.getY()) > .1
                            || enemy.distanceTo(p) > 15 * M || !enemy.hasLineOfSight(p)
                            || !standable(level, p.getX(), p.getY(), p.getZ())) continue;
                    spots.add(new BossSpread.Spot(p.getX() / M, p.getZ() / M));
                }
                plan = BossSpread.place(plan, limit, tx, tz, spots);
            }
        }
        // bossacts.js updateWaves. Lock the origin even for an outer band or rear echo.
        waveOrigin = ARENA && (fam == BossMoves.Family.QUAKE || fam == BossMoves.Family.ROAR
                || fam == BossMoves.Family.WAVE || fam == BossMoves.Family.FISSURE)
                ? enemy.position().add(0, .75, 0) : null;
        enemy.move = plan;
        enemy.windupTarget = target.getId();
        enemy.plan = null;
        enemy.zone = null;
        enemy.moveParts.clear();
        enemy.moveHits.clear();
        enemy.aim = Math.atan2(tz - ez, tx - ex);
        double t = plan.windup() * (enemy.bossPhase() > 0 ? 0.85 : 1) * dev.bs2mc.combat.Tune.get("windup");
        if (execution) t = Math.max(t, Moves.EXECUTION_WINDUP);
        if (delay != null) t = Math.max(t, DelayedMove.MIN_WINDUP);
        if (spacedSequence) t = Math.max(t, 1.35);
        if (following) t = Math.max(t, 1.5);
        boolean blink = ARENA && plan.motion() == BossMoves.Motion.BLINK;
        if (blink) t = Math.max(t, plan.heavy() ? 1.7 : 1.2);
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
            double y = (nearPlayer || (plan.parts() != originalMarks && !originalMarks.contains(part)) ? target.getY() : enemy.getY()) + 0.1;
            if (COVER && b.shape() == AttackZone.Shape.LINE && ShotLane.direct(plan.family())) {
                y = enemy.getY() + .1;
                b = ShotLane.clip(level, enemy, b, enemy.getY());
            }
            if (plan.motion() == BossMoves.Motion.CHARGE) {
                y = enemy.getY() + .1;
                b = PatrolLeap.clip(level, enemy, b, y - .1);
                if (b == null) continue;
            }
            if ((PATTERNS || blink) && plan.motion() == BossMoves.Motion.BLINK) y = target.getY() + 0.1;
            if (blink) {
                if (!fits(level, b.x(), y, b.z())
                        || !clearStep(level, target.getEyePosition(), new Vec3(b.x(), y + .9, b.z()))) continue;
                if (b.shape() == AttackZone.Shape.LINE) {
                    b = clippedDash(level, ShotLane.clip(level, enemy, b, y - .1), y);
                    if (b == null || !b.contains(target.getX(), target.getZ(), target.getBbWidth() * .5)) continue;
                }
            }
            if (PATTERNS && plan.motion() == BossMoves.Motion.LEAP && !fits(level, b.x(), y, b.z())) {
                enemy.move = null;
                return false;
            }
            if (!blink && PATTERNS && plan.motion() == BossMoves.Motion.BLINK) {
                b = clippedDash(level, b, y);
                if (b == null) continue;
            }
            long at = enemy.windupEnd + Math.round(part.at() * 20);
            enemy.moveParts.add(new MovePart(b, y, at));
            traceSwing(level, "start", b, at);
            shown.add(TelegraphData.of(b, y, plan.blockable(), plan.certain(), enemy.windupStart, at));
        }
        if (shown.isEmpty()) {
            enemy.move = null;
            return false;
        }
        traceDecision(level, "special", s.id());
        enemy.setParts(shown);
        enemy.setPhase(Bs2Enemy.Phase.WINDUP);
        stop();
        level.playSound(null, enemy.getX(), enemy.getY(), enemy.getZ(), execution ? SoundEvents.WITHER_AMBIENT : plan.heavy() ? SoundEvents.RAVAGER_ROAR : SoundEvents.EVOKER_PREPARE_ATTACK,
                SoundSource.HOSTILE, 1.0F, 0.9F);
        return true;
    }

    /** A lattice or volley may close a gap only if the target can actually walk out.
     * Test the whole body at each sample, including low ceilings, other fighters and the fog. */
    private boolean canSidestep(ServerLevel level, LivingEntity target, double x, double z) {
        Vec3 center = enemy.arenaCenter();
        if (enemy.arenaRadius() > 0 && Math.hypot(x - center.x, z - center.z) >= enemy.arenaRadius() - Bs2Enemy.FOG_INSET)
            return false;
        Vec3 feet = new Vec3(x, target.getY(), z);
        var box = target.getDimensions(target.getPose()).makeBoundingBox(feet);
        return level.noCollision(target, box) && !level.noBlockCollision(target, box.deflate(.01, 0, .01).move(0, -.05, 0))
                && level.getEntitiesOfClass(LivingEntity.class, box, e -> e != target && e.isAlive() && !e.isSpectator()).isEmpty()
                && clearStep(level, target.getEyePosition(), feet.add(0, 1, 0));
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

    /** Move an orb and its later fragments as one warning. Freeze all marks together if
     * cover, a new target or an invalid floor prevents the next correction. */
    private void guideOrb(ServerLevel level, BossMoves.Plan plan, long now) {
        if (enemy.moveParts.isEmpty()) return;
        MovePart first = enemy.moveParts.getFirst();
        long left = first.at - now;
        LivingEntity target = enemy.getTarget();
        if (left <= OrbPursuit.lockTicks(first.zone.radius()) || target == null
                || target.getId() != enemy.windupTarget || !targetOk() || !enemy.hasLineOfSight(target)
                || Math.abs(target.getY() - (first.y - .1)) > 1.25) {
            guidingOrb = false;
            return;
        }
        if ((now - enemy.windupStart) % 2 != 0) return;
        var shift = OrbPursuit.advance(first.zone, target.getX(), target.getZ(), left);
        if (shift == null) return;
        for (MovePart part : enemy.moveParts) {
            double x = part.zone.x() + shift.x(), z = part.zone.z() + shift.z();
            if (!standable(level, x, part.y, z) || !clearStep(level,
                    new Vec3(part.zone.x(), part.y + .5, part.zone.z()), new Vec3(x, part.y + .5, z))) {
                guidingOrb = false;
                return;
            }
        }
        var shown = new java.util.ArrayList<TelegraphData>(enemy.moveParts.size());
        for (int i = 0; i < enemy.moveParts.size(); i++) {
            MovePart part = enemy.moveParts.get(i);
            var zone = shift.apply(part.zone);
            enemy.moveParts.set(i, new MovePart(zone, part.y, part.at));
            shown.add(TelegraphData.of(zone, part.y, plan.blockable(), plan.certain(), enemy.windupStart, part.at));
        }
        enemy.setParts(shown);
    }

    /** Each tick of a boss's move: it turns to its aim, every area lands at its tick, then it gets its breath back. */
    private void moveTick(ServerLevel level) {
        BossMoves.Plan plan = enemy.move;
        long now = level.getGameTime();
        if (guidingOrb) guideOrb(level, plan, now);
        double lookX = enemy.getX() + Math.cos(enemy.aim) * 4, lookZ = enemy.getZ() + Math.sin(enemy.aim) * 4;
        enemy.getLookControl().setLookAt(lookX, enemy.getEyeY(), lookZ, 30.0F, 30.0F);
        boolean left = false, struck = false, clicked = false;
        // All parts at the same deadline are resolved in this tick, even after a pause.
        var wave = new java.util.HashMap<java.util.UUID, Long>();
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
            strikePart(level, plan, part, wave);
            traceSwing(level, "after", part.zone, part.at);
            if (enemy.phase() != Bs2Enemy.Phase.WINDUP || enemy.move == null) return;   // (it fell, a Break...)
        }
        if (struck) {
            java.util.List<TelegraphData> still = new java.util.ArrayList<>();
            for (TelegraphData t : enemy.parts()) if (t.end() > now) still.add(t);
            enemy.setParts(still);
        }
        if (left) return;
        if (follow(level, enemy.getTarget())) return;
        enemy.move = null;
        enemy.moveParts.clear();
        enemy.finishAction(Bs2Enemy.Phase.RECOVER);
        enemy.timer = (ARENA && Moves.executes(enemy.skill) ? Moves.RECOVER_CRIMSON
                : plan.heavy() || !plan.blockable() ? Moves.RECOVER_HEAVY : Moves.RECOVER_PLAIN) + rnd.nextDouble() * 0.3;
        enemy.nextMove = now + Math.round((2.5 + rnd.nextDouble() * 2.5) * 20);
    }

    /** One area of the move lands: what the boss does with it (a charge, a leap, a blink), the blast, the blows. */
    private void strikePart(ServerLevel level, BossMoves.Plan plan, MovePart part, java.util.Map<java.util.UUID, Long> wave) {
        AttackZone z = part.zone;
        boolean direct = COVER && z.shape() == AttackZone.Shape.LINE && ShotLane.direct(plan.family());
        if (direct) z = ShotLane.clip(level, enemy, z, part.y - .1);
        if (PATTERNS && plan.motion() == BossMoves.Motion.LEAP && !fits(level, z.x(), part.y, z.z())) return;
        boolean blink = ARENA && plan.motion() == BossMoves.Motion.BLINK;
        if (blink) {
            if (!fits(level, z.x(), part.y, z.z())) return;
            if (z.shape() == AttackZone.Shape.LINE) {
                z = clippedDash(level, ShotLane.clip(level, enemy, z, part.y - .1), part.y);
                if (z == null) return;
            }
        } else if (plan.motion() == BossMoves.Motion.CHARGE) {
            // A gate may have closed or the bridge may have disappeared after the warning.
            z = PatrolLeap.clip(level, enemy, ShotLane.clip(level, enemy, z, part.y - .1), part.y - .1);
            if (z == null) return;
        } else if (PATTERNS && plan.motion() == BossMoves.Motion.BLINK) {
            z = clippedDash(level, z, part.y);
            if (z == null) return;
        }
        switch (plan.motion()) {
            case CHARGE, BLINK -> {
                double body = enemy.getBbWidth() / 2.0;
                double len = Math.max(0, z.radius() - body);
                if (plan.motion() == BossMoves.Motion.BLINK) blinkTo(level, z.x(), part.y, z.z());
                if (z.shape() == AttackZone.Shape.LINE) dash(level, z.x(), z.z(), z.aim(), len, part.y);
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
        Vec3 from = blink || plan.motion() == BossMoves.Motion.CHARGE ? new Vec3(z.x(), part.y, z.z()) : enemy.position();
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
            if (!enemy.canEngage(pl) || !PlayerCombat.inZone(z, pl) || (DECISIONS && enemy.isBoss() && dev.bs2mc.story.PartyDeath.downed(pl))) continue;
            if (waveOrigin != null) {
                if (!clearStep(level, waveOrigin, pl.position().add(0, .75, 0))) continue;
            } else if (ARENA && BossMoves.requiresSight(plan.family()) && !enemy.hasLineOfSight(pl)) continue;
            if ((blink || direct || plan.motion() == BossMoves.Motion.CHARGE) && !ShotLane.reaches(level, enemy, z, part.y - .1, pl)) continue;
            int got0 = enemy.moveHits.getOrDefault(pl.getUUID(), 0);
            if (WAVES) {
                if (!plan.canHit(got0, wave.getOrDefault(pl.getUUID(), Long.MIN_VALUE) == part.at)) continue;
                wave.put(pl.getUUID(), part.at);
            } else if (got0 >= plan.cap()) continue;
            enemy.moveHits.put(pl.getUUID(), got0 + 1);
            int[] hero = PlayerCombat.defending(pl, dev.bs2mc.rpg.Hero.params(pl), level.getGameTime());
            int hits = WAVES ? plan.damageHits() : (plan.parts().size() == 1 ? plan.cap() : 1);
            double raw = contactDamage(pl, s, me, hero, hits, got0);
            float dmg = (float) (raw / hero[0] * pl.getMaxHealth());
            if (ARENA && Moves.executes(s)) {
                dmg = executionDamage(pl);
                raw = dmg / pl.getMaxHealth() * hero[0];
            }
            float hpBefore = pl.getHealth(), hpMax = pl.getMaxHealth();
            PlayerCombat.Outcome got = PlayerCombat.takeBlow(level, pl, enemy, dmg, plan.blockable(), plan.certain(), from);
            recordContact(got, pl);
            double share = got == PlayerCombat.Outcome.HIT ? 1 : got == PlayerCombat.Outcome.GUARDED ? PlayerCombat.GUARD_MULT * ArmorEffects.guard(pl) : 0;
            loseMana(pl, s, me, hero, share, hits, got0);
            if (got == PlayerCombat.Outcome.HIT && raw > 0) PlayerStates.struck(pl, level.getGameTime(), enemy.getRandom());
            // Splitting an ordinary hit into waves must not multiply its stun or poison rolls.
            if (share > 0 && (!spacedSequence || got0 == 0)) for (SkillData.Effect e : s.addsStates()) {
                StateData st = Bs2Game.state(e.dataId());
                // a guard holds off what would leave one helpless (stun, sleep, paralysis: restriction 4)
                if (st != null && !(got == PlayerCombat.Outcome.GUARDED && st.restriction() >= 4))
                    PlayerStates.tryAdd(level, pl, st, e.value1() * dev.bs2mc.rpg.Hero.stateRate(pl, st.id()), enemy.getRandom());
            }
            if (s.damageType() == 5 && share > 0)
                drained += VITALS ? EnemyVitals.drain(raw * share, hpBefore, pl.getHealth(), hpMax, hero[0]) : raw * share;
        }
        if (s.damageType() == 5 && drained > 0) enemy.heal((float) (drained * enemy.hpScale()));
    }

    /** A successful self-buff can end in a quick step. Keep the usual recovery before the next attack. */
    private void stepAside(ServerLevel level) {
        LivingEntity target = enemy.getTarget();
        if (target == null || target.getId() != enemy.windupTarget || !targetOk() || !enemy.isAlive()
                || !enemy.onGround() || enemy.isPassenger() || !enemy.hasLineOfSight(target)
                || Math.abs(target.getY() - enemy.getY()) > 1 || enemy.distanceTo(target) > 9 * M) return;
        double y = enemy.getY();
        double yaw = Math.toRadians(target.getYRot() + 90);
        var spot = BossStep.find(target.getX(), target.getZ(), yaw, enemy.getBbWidth() * .5, M, rnd, (x, z) -> {
            if (Math.hypot(x - enemy.getX(), z - enemy.getZ()) < M) return false;
            var floor = net.minecraft.core.BlockPos.containing(x, y - .05, z);
            if (level.getBlockState(floor).getCollisionShape(level, floor).isEmpty()
                    || !level.getFluidState(floor.above()).isEmpty() || !fits(level, x, y, z)) return false;
            AABB box = enemy.getDimensions(enemy.getPose()).makeBoundingBox(x, y, z);
            if (!level.getEntitiesOfClass(LivingEntity.class, box, other -> other != enemy && other.isAlive()).isEmpty())
                return false;
            Vec3 at = new Vec3(x, y + Math.min(1.4, enemy.getBbHeight() * .7), z);
            return clearStep(level, target.getEyePosition(), at) && clearStep(level, enemy.getEyePosition(), at);
        });
        if (spot == null) return;
        blinkTo(level, spot.x(), y, spot.z());
        traceDecision(level, "step", enemy.skill.id());
    }

    private boolean clearStep(ServerLevel level, Vec3 from, Vec3 to) {
        return level.clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, enemy))
                .getType() == HitResult.Type.MISS && !Double.isFinite(enemy.doorDistance(from, to));
    }

    /** Gone in a puff and there at (x, y, z) - if the body fits there and it stays in its arena. */
    private void blinkTo(ServerLevel level, double x, double y, double z) {
        if (!fits(level, x, y, z)) return;
        level.sendParticles(ParticleTypes.LARGE_SMOKE, enemy.getX(), enemy.getY() + 1, enemy.getZ(), 12, 0.4, 0.8, 0.4, 0.02);
        enemy.teleportTo(x, y, z);
        level.sendParticles(ParticleTypes.LARGE_SMOKE, x, y + 1, z, 12, 0.4, 0.8, 0.4, 0.02);
        level.playSound(null, x, y, z, SoundEvents.ENDERMAN_TELEPORT, SoundSource.HOSTILE, 0.8F, 0.7F);
    }

    /** The warning ends at the front edge of the body. Recheck a closing passage on release. */
    private AttackZone clippedDash(ServerLevel level, AttackZone z, double y) {
        double body = enemy.getBbWidth() / 2.0;
        if (!fits(level, z.x(), y, z.z())) return null;
        double dx = Math.cos(z.aim()), dz = Math.sin(z.aim());
        double clear = DashPath.clearLength(z.radius() - body,
                d -> fits(level, z.x() + dx * d, y, z.z() + dz * d));
        return AttackZone.line(z.x(), z.z(), z.aim(), Math.min(z.radius(), clear + body), z.width());
    }

    /** Runs along a band: on to its far end (as far as the body fits), a trail behind it. */
    private void dash(ServerLevel level, double x, double z, double aim, double len, double y) {
        double c = Math.cos(aim), s = Math.sin(aim);
        double best = PATTERNS ? len : -1;
        if (!PATTERNS) {
            for (double d = len; d > 0; d -= 0.5) {
                if (fits(level, x + c * d, y, z + s * d)) { best = d; break; }
            }
        }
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
