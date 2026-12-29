package dev.bs2mc.entity;

import dev.bs2mc.combat.Groggy;
import dev.bs2mc.combat.Moves;
import dev.bs2mc.combat.PlayerCombat;
import dev.bs2mc.combat.TelegraphData;
import dev.bs2mc.combat.boss.decision.ArenaBoundary;
import dev.bs2mc.combat.boss.decision.ChargeWindow;
import dev.bs2mc.combat.progression.WeaponAttack;
import dev.bs2mc.combat.progression.WeaponCritical;
import dev.bs2mc.combat.progression.WeaponSweep;
import dev.bs2mc.combat.progression.SpellDamage;
import dev.bs2mc.combat.progression.WeaponEffects;
import dev.bs2mc.combat.progression.Riposte;
import dev.bs2mc.data.Bs2Game;
import dev.bs2mc.data.EnemyData;
import dev.bs2mc.data.GameFiles;
import dev.bs2mc.data.Pictures;
import dev.bs2mc.data.SkillData;
import dev.bs2mc.diagnostics.PerformanceLog;
import dev.bs2mc.map.MapLayout;
import java.io.IOException;
import java.util.List;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.BossEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.entity.ai.targeting.TargetingConditions;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

/**
 * An enemy of BLACK SOULS II (any of the 601 in Enemies.rvdata2): a monster that clients draw as a flat picture
 * from Graphics/Battlers, always turned to the viewer - a "billboard", as in the VR mod.
 *
 * The server picks the enemy ({@link #setEnemy}); its id, picture and size reach the clients through
 * synched data (values Minecraft copies from the server's entity to every client's copy of it).
 * Each client then loads the picture from its own copy of the game.
 */
public class Bs2Enemy extends Monster {
    private static final boolean RIPOSTE = Boolean.parseBoolean(System.getProperty("bs2mc.riposte", "true"));
    private Riposte reply;
    final dev.bs2mc.combat.progression.CounterStance.Window counter =
            new dev.bs2mc.combat.progression.CounterStance.Window();
    final dev.bs2mc.combat.boss.decision.SkillRecovery recovery = new dev.bs2mc.combat.boss.decision.SkillRecovery();

    private static final boolean ROLL_REPLY = Boolean.parseBoolean(System.getProperty("bs2mc.rollReply", "true"));

    private static final boolean ELITE_REPLY = Boolean.parseBoolean(System.getProperty("bs2mc.eliteReply", "true"));

    private boolean takesReply() {
        if (!RIPOSTE || (!isBoss() && !ELITE_REPLY)) return false;
        var data = Bs2Game.enemy(enemyId());
        return data != null && data.mhp() > 5000;
    }

    // E132/133 sit below the elite multiplier. Scale their openings down to avoid a cliff at 10k.
    private double replyScale(int hp) {
        return isBoss() || hp >= ELITE_HP ? K_BOSS : K_BOSS / K_ELITE;
    }

    /** A passive elite has no damaging swing to parry. The marked wait is its punish window.
     * Elite and boss replies use the same damage for the same database HP. Elites have the smaller
     * health multiplier, so an ordinary encounter can end in fewer successful counters. */
    void waitOpening(LivingEntity target) {
        if (isBoss() || !takesReply() || !(target instanceof Player p)) return;
        if (reply == null) reply = new Riposte();
        reply.open(p.getUUID(), level().getGameTime(), (int) (20 * Moves.WAIT_OPENING));
    }

    public void rolledThrough(Player defender) {
        if (!ROLL_REPLY || !takesReply()) return;
        if (reply == null) reply = new Riposte();
        reply.rolled(defender.getUUID(), level().getGameTime());
    }

    private double spendReply(Player p, ServerLevel level) {
        double factor = reply == null ? 0 : reply.spend(p.getUUID(), level.getGameTime());
        if (factor > 0) level.sendParticles(ParticleTypes.ENCHANTED_HIT,
                getX(), getY(.55), getZ(), 12, .35, .25, .35, .1);
        return factor;
    }

    void perfectGuarded(Player defender) {
        if (!takesReply()) return;
        if (reply == null) reply = new Riposte();
        reply.open(defender.getUUID(), level().getGameTime(), PlayerCombat.POWER_TICKS);
    }

    private static final boolean WEAPON_ATTACK = Boolean.parseBoolean(System.getProperty("bs2mc.weaponAttack", "true"));
    /** The VR mod builds 1 tile = 1.5 m; this mod 1 tile = 2 blocks. */
    public static final float BLOCKS_PER_METER = 2.0F / 1.5F;
    /**
     * Until the combat port (CLAUDE.md §9.6-9.7, own HP bar and damage numbers) the game's numbers become
     * Minecraft's at this rate: the Headless Hollow's 180 HP are 18 Minecraft health (9 hearts).
     */
    public static final double STAT_SCALE = 0.1;
    /** Minecraft keeps max health within 1024: a bigger enemy shows its game HP at a smaller rate ({@link #hpScale()}). */
    public static final double MC_HP_CAP = 1000.0;
    /**
     * Real-time HP (design doc, «HP врага»): the game's HP × class × party. An ATB fight of 30-40 turns is over in
     * half a minute in real time, so elites (HP ≥ {@link #ELITE_HP}) get ×2.5 and bosses ×6; each more player in
     * the fight adds 0.3 / 0.45 / 0.6 of it (the VR mod: bosses ×(1 + 0.6·(N−1)) by the peak number of players).
     */
    public static final double ELITE_HP = 10000, K_ELITE = 2.5, K_BOSS = 6.0;
    public static final double C_NORMAL = 0.3, C_ELITE = 0.45, C_BOSS = 0.6;
    /** One blow takes at most this share of a boss's HP (a big attack: the second) - over-levelling shortens a fight, never ends it in a blow. */
    public static final double BOSS_HIT_CAP = 0.08, BOSS_BIG_HIT_CAP = 0.12;
    /** The same attacker hits it again after this many ticks (VR HIT_AGAIN 0.45 s), in place of Minecraft's 10 ticks for anyone. */
    public static final int HIT_AGAIN = 9;
    static final int UNSEEN_TICKS = 100;

    private static final EntityDataAccessor<Integer> ENEMY_ID = SynchedEntityData.defineId(Bs2Enemy.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<String> BATTLER = SynchedEntityData.defineId(Bs2Enemy.class, EntityDataSerializers.STRING);
    private static final EntityDataAccessor<Integer> HUE = SynchedEntityData.defineId(Bs2Enemy.class, EntityDataSerializers.INT);
    /** The picture's size in the world, in blocks. */
    private static final EntityDataAccessor<Float> PICTURE_W = SynchedEntityData.defineId(Bs2Enemy.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> PICTURE_H = SynchedEntityData.defineId(Bs2Enemy.class, EntityDataSerializers.FLOAT);
    /** The fight's phase ({@link Phase#ordinal()}), which clients show: the wind-up leans in, a stagger reels. */
    /** Minecraft health per game HP (synced: the damage numbers are in game units). */
    private static final EntityDataAccessor<Float> HP_SCALE = SynchedEntityData.defineId(Bs2Enemy.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Byte> PHASE = SynchedEntityData.defineId(Bs2Enemy.class, EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Boolean> BOSS = SynchedEntityData.defineId(Bs2Enemy.class, EntityDataSerializers.BOOLEAN);
    /**
     * The area of the blow being wound up, for clients to draw on the floor ({@link TelegraphData#NONE} when none).
     */
    private static final EntityDataAccessor<TelegraphData> TELEGRAPH = SynchedEntityData.defineId(Bs2Enemy.class, TelegraphData.SERIALIZER);
    /** A boss's own move (BossMoves): its areas still to come, each filling to its own landing tick. */
    private static final EntityDataAccessor<java.util.List<TelegraphData>> PARTS = SynchedEntityData.defineId(Bs2Enemy.class, TelegraphData.LIST_SERIALIZER);
    /** What is left of the groggy gauge, 0-1 (in steps of 1/62, for the bar); -1 when it has none. */
    private static final EntityDataAccessor<Float> GROGGY = SynchedEntityData.defineId(Bs2Enemy.class, EntityDataSerializers.FLOAT);
    /** A boss fight's arena (the fog round it): its middle and radius in blocks; radius 0 when there is none. */
    private static final EntityDataAccessor<Float> ARENA_X = SynchedEntityData.defineId(Bs2Enemy.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> ARENA_Y = SynchedEntityData.defineId(Bs2Enemy.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> ARENA_Z = SynchedEntityData.defineId(Bs2Enemy.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> ARENA_R = SynchedEntityData.defineId(Bs2Enemy.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Byte> BLOWS = SynchedEntityData.defineId(Bs2Enemy.class, EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Boolean> BRACED = SynchedEntityData.defineId(Bs2Enemy.class, EntityDataSerializers.BOOLEAN);

    /**
     * The VR mod's enemy states (combat/enemies.js): closing in, winding up a blow (its area on the floor), getting
     * its breath back, staggered by a Break (open to the big attack), guarding (blows do 30%).
     */
    public enum Phase { CHASE, WINDUP, RECOVER, STAGGER, GUARD }

    /** VR: a Break leaves it staggered this long (s). */
    public static final double STAGGER_TIME = 2.2;
    private int staggerState;
    /** VR (BREAK_WINDOW): a wind-up can be broken in its first 1.5 s, a boss's in its first 0.8 s. */
    public static final double BREAK_WINDOW = 1.5, BREAK_WINDOW_BOSS = 0.8;
    /** Blows on a guarding enemy do this much (VR damage.js). */
    public static final float GUARDED_MULT = 0.3F;
    /** A charged swing: Minecraft's attack indicator at least this full. */
    public static final float STRONG_SWING = 0.9F;

    // the fight, on the server (EnemyCombatGoal runs it)
    double timer, timer0, cooldown, aim, windupAge;
    long windupStart, windupEnd;
    int windupTarget;
    int comboStep, comboLen;
    long nextRecovery;
    boolean flaskUsed; // Local to this active encounter, like the cooldowns.
    int actionTurn = 1; // Keep the existing DinahTurn save key and EnemyStatus slot across transformations.
    boolean usesActionTable() {
        return isBoss() ? EnemyCombatGoal.DECISIONS : EnemyCombatGoal.PATROL_ACTIONS;
    }

    boolean countsActions() {
        return dinah() || (usesActionTable() && (isBoss() || actions().stream().anyMatch(a -> a.conditionType() == 1)));
    }
    boolean dinah() { return enemyId() == 268 || enemyId() == 269; }

    void clearDinahCharge() {
        boolean changed = buffs.remove(34) != null;
        if (eventStates.remove(34) || changed) battleChanged.run();
        if (pending != null && pending.id() == 520) pending = null;
    }
    dev.bs2mc.data.SkillData skill;
    Moves.Style style;
    Moves.Plan plan;
    dev.bs2mc.combat.AttackZone zone;
    /** A boss's own move (BossMoves) going on: its plan, its areas (blocks) with their landing ticks, hits per player. */
    dev.bs2mc.combat.BossMoves.Plan move;
    final java.util.List<EnemyCombatGoal.MovePart> moveParts = new java.util.ArrayList<>();
    final java.util.Map<java.util.UUID, Integer> moveHits = new java.util.HashMap<>();
    /** No boss move before this game tick (VR BOSS_MOVE_REST: 2.5-5 s between them). */
    long nextMove;
    /** A boss's next skill, chosen while it closes in (a move of its own starts from as far as it reaches). */
    dev.bs2mc.data.SkillData pending;
    public static final double BOSS_BAR_RANGE = 32;
    private ServerBossEvent bossEvent;
    /** The groggy gauge on the server ({@link Groggy}): what is left, its size (for enemy {@code grogOf}), emptied, last blow. */
    private double grog, grogMax;
    private int grogOf = -1;
    private boolean grogDown;
    private long grogT;

    /**
     * The boss arena (VR arena.js: a Souls fog gate): once a boss fight starts, fog closes a circle of this radius
     * round where it began. Anyone may walk in; no one inside gets out until the boss falls, or everyone inside has
     * fallen (then the boss goes home healed). Until maps stand in the world the circle stands in for the map's room.
     */
    public static final double ARENA_RADIUS = 20.0;
    /** Inner face of the fog, measured from the nominal radius to a fighter's centre. */
    public static final double FOG_INSET = ArenaBoundary.INSET;
    private final java.util.Map<java.util.UUID, Vec3> arenaFeet = new java.util.HashMap<>();
    /** The fight starts when a player it fights comes this close (blocks). */
    public static final double ARENA_START = 12.0;
    /** The players inside the fog (server). */
    private final java.util.Set<java.util.UUID> inArena = new java.util.HashSet<>();
    private int arenaEmpty;
    // Live server roster. Only the bearer publishes a curtain and manages player returns.
    private List<Bs2Enemy> arenaTroop = List.of();
    /** A boss's phase: how many of its HP lines it has crossed; a roar (no harm done to it) until this game time. */
    private int bossPhase;
    private long roarUntil;
    /** The roar at a new phase: this long, pushing players this far away. */
    public static final int ROAR_TICKS = 40;
    public static final double ROAR_PUSH = 6.0;
    /** When each player last hit it (game time), for {@link #HIT_AGAIN}. */
    private final java.util.Map<java.util.UUID, Long> hitBy = new java.util.HashMap<>();

    /** Client-side hit numbers, in game HP. Keep each side fixed as earlier numbers expire. */
    public record DamagePopup(int amount, int tick, boolean big, boolean left) {}
    public static final int POPUP_TICKS = 22;
    private final DamageNumbers numbers = new DamageNumbers();

    static final class DamageNumbers {
        final java.util.ArrayDeque<DamagePopup> visible = new java.util.ArrayDeque<>();
        private float lastHealth = -1, lastMax;
        private int lastForm;
        private Phase lastPhase = Phase.CHASE;

        void sample(int tick, int form, float hp, float max, double scale, Phase phase) {
            while (!visible.isEmpty() && tick - visible.getFirst().tick() >= POPUP_TICKS) visible.removeFirst();
            // A 336 or a party resize can change the HP pool without dealing damage.
            if (form == lastForm && max == lastMax && lastHealth >= 0 && hp < lastHealth - 1e-3) {
                int amount = Math.max(1, (int) Math.round((lastHealth - hp) / scale));
                boolean big = phase == Phase.RECOVER && lastPhase == Phase.STAGGER;
                boolean left = !visible.isEmpty() && !visible.getLast().left();
                visible.addLast(new DamagePopup(amount, tick, big, left));
                if (visible.size() > 6) visible.removeFirst();
            }
            lastHealth = hp;
            lastMax = max;
            lastForm = form;
            lastPhase = phase;
        }
    }

    /** Set in registerGoals, which Mob's constructor calls (so: no initializer here, it would run after and wipe it). */
    private EnemyCombatGoal combat;
    // Allocated only by the optional group timing trial, for this enemy's victims.
    dev.bs2mc.combat.pressure.RecentContacts contacts;

    public Bs2Enemy(EntityType<? extends Bs2Enemy> type, Level level) {
        super(type, level);
        xpReward = 0; // Monster defaults to five vanilla XP, separate from the RPG reward.
    }

    /** Defaults before {@link #setEnemy}: a man-sized monster. */
    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, 20.0)
                .add(Attributes.ATTACK_DAMAGE, 3.0)
                .add(Attributes.MOVEMENT_SPEED, 0.23)
                .add(Attributes.FOLLOW_RANGE, 24.0)
                .add(Attributes.KNOCKBACK_RESISTANCE, 1.0);  // no Minecraft knockback: pushes come from the moves only
    }

    @Override
    protected PathNavigation createNavigation(Level level) {
        return new PatrolNavigation(this, level);
    }

    @Override
    public int getMaxFallDistance() {
        // Vanilla spends spare HP on shortcuts. A patrol must not leave the deck to bypass a gate.
        return patrol() ? MapLayout.BLOCKS : super.getMaxFallDistance();
    }

    /** AI: goals with priorities (lower runs first). Close in on the nearest player and fight; wander otherwise. */
    @Override
    protected void registerGoals() {
        this.goalSelector.addGoal(0, new FloatGoal(this));
        combat = new EnemyCombatGoal(this);
        this.goalSelector.addGoal(2, combat);
        this.goalSelector.addGoal(7, new WaterAvoidingRandomStrollGoal(this, 0.8) {
            @Override public boolean canUse() {
                return patrol() ? onGround() && post.ready(position(), tickCount) : super.canUse();
            }

            @Override public void start() {
                if (!patrol()) { super.start(); return; }
                var nav = getNavigation();
                // Formation positions are already safe. Walk to the actual post, not an adjacent node.
                nav.moveTo(nav.createPath(post.destination(getBbWidth()), 0), speedModifier);
            }

            @Override public boolean canContinueToUse() {
                if (!super.canContinueToUse()) return false;
                // BattleFooting can share a slot on a crowded landing (57, troop 303).
                // Stop beside its occupant instead of pushing it off the last step.
                if (patrol() && onGround() && post.near(position()) && !level().getEntitiesOfClass(
                        Bs2Enemy.class, getBoundingBox().inflate(1.0),
                        e -> e.isAlive() && post.occupiedBy(e.post, e.position())).isEmpty()) {
                    post.arrive();
                    return false;
                }
                return true;
            }

            @Override public void stop() {
                super.stop();
                if (patrol()) post.finishedPath(tickCount);
            }
        });
        this.goalSelector.addGoal(8, new LookAtPlayerGoal(this, Player.class, 8.0F));
        this.goalSelector.addGoal(8, new RandomLookAroundGoal(this));
        this.targetSelector.addGoal(1, new HurtByTargetGoal(this) {
            @Override protected double getFollowDistance() { return pursuitRange(super.getFollowDistance()); }
            @Override public boolean canContinueToUse() { return super.canContinueToUse() && !visibleAlternative(); }

            @Override public void start() {
                super.start(); // HurtByTargetGoal resets this to 300 on every new attacker.
                if (patrol()) setUnseenMemoryTicks(UNSEEN_TICKS);
            }
        });
        // No random delay after the patrol's alert. Keep sight mandatory for acquisition,
        // but allow five seconds to round a corner once the chase has started.
        this.targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, 0, true, false, null) {
            @Override protected double getFollowDistance() { return pursuitRange(super.getFollowDistance()); }
            @Override public boolean canContinueToUse() { return super.canContinueToUse() && !visibleAlternative(); }

            @Override protected void findTarget() {
                super.findTarget();
                // An opening strike or command 339 can set the target before the first AI tick.
                // If already behind cover, it still needs a running goal to expire its sight memory.
                if (target != null || !patrol() || !(getTarget() instanceof Player assigned)) return;
                double range = getFollowDistance();
                if (assigned.level() == level() && Bs2Enemy.this.canAttack(assigned) && distanceToSqr(assigned) <= range * range)
                    target = assigned;
                else Bs2Enemy.this.setTarget(null);
            }
        }.setUnseenMemoryTicks(UNSEEN_TICKS));
    }

    /** A hidden player keeps aggro unless a visible party member can actually be acquired. */
    private boolean visibleAlternative() {
        if ((!patrol() && arenaRadius() <= 0) || phase() != Phase.CHASE || !(level() instanceof ServerLevel level)
                || level.players().size() < 2 || !(getTarget() instanceof Player target)
                || getSensing().hasLineOfSight(target)) return false;
        double range = getAttributeValue(Attributes.FOLLOW_RANGE);
        var conditions = TargetingConditions.forCombat().range(arenaRadius() > 0 ? pursuitRange(range) : range);
        return level.getNearestPlayer(conditions, this, getX(), getEyeY(), getZ()) != null;
    }

    @Override
    public boolean canAttack(LivingEntity target) {
        // HurtByTargetGoal remembers the attacker even after PartyDeath clears the mob's target.
        return super.canAttack(target) && !(target instanceof Player p
                && (dev.bs2mc.story.PartyDeath.downed(p) || PlayerCombat.loading(p)
                || !canEngage(p)));
    }

    @Override
    public boolean hasLineOfSight(Entity target) {
        return super.hasLineOfSight(target) && doorDistance(getEyePosition(), target.getEyePosition()) == Double.POSITIVE_INFINITY;
    }

    double doorDistance(Vec3 from, Vec3 to) {
        return MapEventEntity.doorDistance(level(), from, to);
    }

    private double pursuitRange(double normal) {
        // Opposite edges of a closed ring can be 38 blocks apart. Only enrolled
        // fighters qualify, and acquisition still requires a clear view.
        if (arenaRadius() > 0) return Math.max(normal, arenaRadius() * 2);
        // Allow one dash beyond the old escape radius during sustained separation.
        // Never extend a patrol's initial search.
        return patrol() && getTarget() != null ? Math.max(normal, 32.0) : normal;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(ENEMY_ID, 0);
        builder.define(BATTLER, "");
        builder.define(HUE, 0);
        builder.define(PICTURE_W, 1.0F * BLOCKS_PER_METER);
        builder.define(PICTURE_H, 1.8F * BLOCKS_PER_METER);
        builder.define(PHASE, (byte) 0);
        builder.define(BLOWS, (byte) 0);
        builder.define(BRACED, false);
        builder.define(BOSS, false);
        builder.define(TELEGRAPH, TelegraphData.NONE);
        builder.define(PARTS, java.util.List.of());
        builder.define(GROGGY, -1.0F);
        builder.define(ARENA_X, 0.0F);
        builder.define(ARENA_Y, 0.0F);
        builder.define(ARENA_Z, 0.0F);
        builder.define(ARENA_R, 0.0F);
        builder.define(HP_SCALE, (float) STAT_SCALE);
    }

    /**
     * Server side: become enemy {@code id} of the game's database - its name, picture, size and (scaled) stats.
     *
     * @param heal set health to the new maximum (false when loading a saved enemy, which keeps its wounds)
     * @return false when the game is not available or has no such enemy (the id is kept anyway)
     */
    public boolean setEnemy(int id, boolean heal) {
        EnemyData e = Bs2Game.enemy(id);
        if (e == null) return false;
        counter.reset();
        this.entityData.set(ENEMY_ID, id);
        this.setCustomName(e.name().isEmpty() ? null : Component.literal(e.name()));
        if (bossEvent != null) bossEvent.setName(getDisplayName());
        this.entityData.set(BATTLER, e.battlerName());
        this.entityData.set(HUE, e.battlerHue());
        float[] size = billboardSize(e.battlerName());
        this.entityData.set(PICTURE_W, size[0]);
        this.entityData.set(PICTURE_H, size[1]);
        this.getAttribute(Attributes.ATTACK_DAMAGE).setBaseValue(e.atk() * STAT_SCALE);
        this.getAttribute(Attributes.ARMOR).setBaseValue(Math.min(30.0, e.def() * STAT_SCALE));
        this.getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(moveSpeed(e.agi()));
        mp = heal ? e.mmp() : Math.min(mp, e.mmp());
        applyHp(heal);
        this.refreshDimensions();
        return true;
    }

    /**
     * The VR mod's walking speed, clamp(1.25 + AGI / 70, 1.3, 3.4) m/s, as Minecraft's movement attribute. A mob walks
     * about 44 × attribute² blocks a second (ground friction eats the rest), so attribute = √(blocks per second / 44).
     */
    static double moveSpeed(int agi) {
        double mps = Mth.clamp(1.25 + agi / 70.0, 1.3, 3.4);
        return Math.sqrt(mps * BLOCKS_PER_METER / 44.0) * dev.bs2mc.combat.Tune.get("enemySpeed");
    }

    /**
     * The picture's size in blocks, as the VR mod sizes it (combat/common.js): height = pixels / 105 metres,
     * kept within 0.9-4.2 m, width by the picture's proportions. The server reads only the PNG header.
     */
    static float[] billboardSize(String battler) {
        float w = 1.0F, h = 1.8F;                          // no picture: the VR mod's default
        GameFiles files = Bs2Game.files();
        String path = files == null ? null : files.find("Graphics/Battlers", battler, ".png");
        if (path != null) {
            try {
                int[] px = Pictures.pngSize(files.read(path));
                if (px != null && px[0] > 0 && px[1] > 0) {
                    h = Mth.clamp(px[1] / 105.0F, 0.9F, 4.2F);
                    w = h * px[0] / px[1];
                }
            } catch (IOException ignored) {
                // unreadable picture: keep the default size
            }
        }
        return new float[] {w * BLOCKS_PER_METER, h * BLOCKS_PER_METER};
    }

    /** Both 480×300 paintings span six blocks at normal scale. Keep the face and claws
     * inside the two-block lane and the aim point on the visible body in both forms. */
    public void fitDinahInPassage(boolean spacious) {
        if (!dinah() || spacious || pictureWidth() <= 1.8F) return;
        float height = pictureHeight() * 1.8F / pictureWidth();
        entityData.set(PICTURE_W, 1.8F);
        entityData.set(PICTURE_H, height);
    }

    /** A roaming encounter replaces its field sprite in place. Keep the relative size of the original actor. */
    public void matchFieldHeight(float height) {
        if (height <= 0 || pictureHeight() <= 0 || isBoss()) return;
        float width = pictureWidth() * height / pictureHeight();
        entityData.set(PICTURE_W, width);
        entityData.set(PICTURE_H, height);
    }

    // ---- real-time HP --------------------------------------------------------------------------------------------

    /** The players its HP is made for (the peak of the fight; 1 again after a rest). */
    private int party = 1;

    /** Minecraft health per game HP. */
    public double hpScale() {
        return this.entityData.get(HP_SCALE);
    }

    /** Its HP and max HP in game units (real-time: class and party included). */
    public double hp() { return this.getHealth() / hpScale(); }
    public double maxHp() { return this.getMaxHealth() / hpScale(); }

    /** The class factor: ×6 a boss, ×2.5 an elite, ×1 the rest. */
    static double classMult(int mhp, boolean boss) {
        return boss ? K_BOSS : mhp >= ELITE_HP ? K_ELITE : 1.0;
    }

    /** The party factor for {@code n} players: 1 + c·(n − 1). */
    static double partyMult(int mhp, boolean boss, int n) {
        double c = boss ? C_BOSS : mhp >= ELITE_HP ? C_ELITE : C_NORMAL;
        return 1.0 + c * (Math.max(1, n) - 1);
    }

    public int party() { return party; }

    /** More players joined the fight: more HP and groggy, the share of each that is left kept. Never shrinks mid-fight. */
    /** The balance knobs changed (combat.Tune): HP (same share) and speed again. */
    public void retune() {
        EnemyData e = Bs2Game.enemy(enemyId());
        if (e == null) return;
        this.getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(moveSpeed(e.agi()));
        applyHp(false);
    }

    public void growParty(int n) {
        if (n <= party) return;
        party = n;
        float before = getHealth();
        applyHp(false);
        if (before == getHealth()) battleChanged.run(); // at the MC cap setHealth did not fire
        grogOf = -1;                                      // the gauge is worked out again, its share kept
    }

    /** Max health from the game's HP × class × party; {@code heal}: full, else the same share of it as before. */
    void applyHp(boolean heal) {
        EnemyData e = Bs2Game.enemy(enemyId());
        if (e == null) return;
        double game = Math.max(1, e.mhp() * classMult(e.mhp(), isBoss()) * partyMult(e.mhp(), isBoss(), party) * dev.bs2mc.combat.Tune.get("enemyHp"));
        double mc = Mth.clamp(game * STAT_SCALE, 1.0, MC_HP_CAP);
        float frac = this.getMaxHealth() > 0 ? Mth.clamp(this.getHealth() / this.getMaxHealth(), 0F, 1F) : 1F;
        this.getAttribute(Attributes.MAX_HEALTH).setBaseValue(mc);
        this.entityData.set(HP_SCALE, (float) (mc / game));
        if (heal) this.setHealth((float) mc);
        else if (this.isAlive()) this.setHealth(Math.max(Float.MIN_VALUE, (float) (mc * frac)));
    }

    private int mp;
    public int mp() { return mp; }
    public void addGameMp(int delta) {
        int before = mp;
        mp = Math.clamp((long) mp + delta, 0, params()[1]);
        if (mp != before) battleChanged.run();
    }

    // Story enemies are rebuilt from their troop slot instead of an entity tag.
    private Runnable battleChanged = () -> {};

    public void onBattleChanged(Runnable listener) { battleChanged = listener; }

    public EnemyStatus battleStatus(int original) {
        return new EnemyStatus(original, getHealth() / getMaxHealth(), party, bossPhase, actionTurn,
                eventStates.stream().sorted().toList(), savedBuffs());
    }

    /** The caller already matched the saved slot and spawned the correct form. */
    public void restoreStatus(EnemyStatus saved) {
        growParty(saved.party());
        setHealth(getMaxHealth() * saved.health());
        bossPhase = saved.phase();
        actionTurn = saved.turn();
        for (int id : saved.states()) if (id > 1 && Bs2Game.state(id) != null) eventStates.add(id);
        restoreBuffs(saved.buffs());
    }

    private List<EnemyStatus.Buff> savedBuffs() {
        long now = level().getGameTime();
        return buffs.keySet().stream().filter(id -> buffs.get(id) > now).sorted()
                .map(id -> new EnemyStatus.Buff(id, buffs.get(id))).toList();
    }

    private void restoreBuffs(List<EnemyStatus.Buff> saved) {
        buffs.clear();
        for (var buff : saved) {
            if (buff.until() > level().getGameTime() && Bs2Game.state(buff.id()) != null)
                buffs.put(buff.id(), buff.until());
        }
    }

    public EnemyAfflictions.Saved spellStates() { return afflictions.save(); }

    public void restoreMagic(int savedMp, EnemyAfflictions.Saved states) {
        mp = Math.clamp(savedMp, 0, params()[1]);
        afflictions.restore(states, level().getGameTime(), Bs2Game::state);
    }

    public int enemyId() { return this.entityData.get(ENEMY_ID); }
    public String battler() { return this.entityData.get(BATTLER); }
    public int hue() { return this.entityData.get(HUE); }
    public float pictureWidth() { return this.entityData.get(PICTURE_W); }
    public float pictureHeight() { return this.entityData.get(PICTURE_H); }
    public boolean isBoss() { return this.entityData.get(BOSS); }

    public Phase phase() {
        Phase[] all = Phase.values();
        int i = this.entityData.get(PHASE);
        return i >= 0 && i < all.length ? all[i] : Phase.CHASE;
    }

    public int blowsLeft() { return entityData.get(BLOWS); }
    void showCombo() { entityData.set(BLOWS, (byte) Math.max(1, comboLen - comboStep)); }
    public boolean braced() { return entityData.get(BRACED); }
    void releasedBlow() { entityData.set(BRACED, false); }

    /** VR actionDone: guard and wait count too. A forced cancellation or a phase roar does not. */
    void finishAction(Phase next) {
        counter.nextAction();
        setPhase(next);
        boolean consumed = false;
        if (usesActionTable() && !buffs.isEmpty()) {
            var applied = style == Moves.Style.BUFF ? skill : null;
            consumed = buffs.keySet().removeIf(id -> ChargeWindow.expires(id, applied));
        }
        boolean advance = countsActions();
        if (advance) actionTurn++;
        if (afflictions.endAction() || advance || consumed) battleChanged.run();
    }

    void setPhase(Phase p) {
        if (phase() == Phase.STAGGER && p != Phase.STAGGER) {
            staggerState = 0;
            groggyRefill();
        }
        if (EnemyCombatGoal.TRACE && phase() == Phase.WINDUP && p != Phase.WINDUP)
            com.mojang.logging.LogUtils.getLogger().info(
                    "combat: exit E{} #{} tick={} skill={} turn={} next={} target={} step={} remaining={}",
                    enemyId(), getId(), level().getGameTime(), skill == null ? -1 : skill.id(),
                    actionTurn, p, windupTarget, comboStep, moveParts.stream().filter(part -> !part.done).count());
        this.entityData.set(PHASE, (byte) p.ordinal());
        if (p != Phase.WINDUP && !telegraph().none()) this.entityData.set(TELEGRAPH, TelegraphData.NONE);
        if (p != Phase.WINDUP) {                     // (a Break, a stagger: the move's areas still to come go with it)
            entityData.set(BLOWS, (byte) 0);
            move = null;
            moveParts.clear();
            moveHits.clear();
            if (!parts().isEmpty()) this.entityData.set(PARTS, java.util.List.of());
        }
    }

    /** A boss's move: the areas still to come (clients draw them); empty when it makes none. */
    public java.util.List<TelegraphData> parts() {
        return this.entityData.get(PARTS);
    }

    void setParts(java.util.List<TelegraphData> parts) {
        this.entityData.set(PARTS, java.util.List.copyOf(parts));
    }

    /** The blow's area on the floor ({@link #TELEGRAPH}); NONE when it winds nothing up. */
    public TelegraphData telegraph() {
        return this.entityData.get(TELEGRAPH);
    }

    void setTelegraph(TelegraphData tag) {
        this.entityData.set(TELEGRAPH, tag);
    }

    /** A boss: bigger areas, a shorter Break window and a health bar at the top of the screen. */
    public void setBoss(boolean boss) {
        boolean was = isBoss();
        this.entityData.set(BOSS, boss);
        if (was != boss) {
            reply = null;
            applyHp(false);
            grogOf = -1;
        }
        if (!boss && bossEvent != null) bossEvent.removeAllPlayers();
    }

    /** The enemy's eight parameters (mhp mmp atk def mat mdf agi luk): from the game, else made up from its attributes. */
    public int[] params() {
        EnemyData e = Bs2Game.enemy(enemyId());
        if (e != null) {
            int[] out = e.params().clone();
            // its states now (a charge's ATK ×2, a guard's DEF...): feature 21, rates of the parameters (not its HP / MP)
            for (int id : statesNow()) {
                var st = Bs2Game.state(id);
                if (st != null) for (int i = 2; i < 8; i++) out[i] = (int) Math.round(out[i] * st.paramRate(i));
            }
            if (WEAPON_ATTACK) debuffs.scale(out, level().getGameTime());
            return out;
        }
        int atk = (int) Math.round(this.getAttributeValue(Attributes.ATTACK_DAMAGE) / STAT_SCALE);
        int def = (int) Math.round(this.getAttributeValue(Attributes.ARMOR) / STAT_SCALE);
        return new int[] {(int) Math.round(maxHp()), 0, atk, def, atk, def, 50, 0};
    }

    /** The enemy's actions with their ratings, or just the plain attack when the game is not available. */
    List<EnemyData.Action> actions() {
        EnemyData e = Bs2Game.enemy(enemyId());
        if (e != null && !e.actions().isEmpty()) return e.actions();
        return List.of(new EnemyData.Action(1, 5, 0, 0, 0));
    }

    /**
     * Force Action (the event command 339, and tests): wind up {@code skill} at {@code target} now, whatever it was doing.
     */
    public void forceAction(LivingEntity target, dev.bs2mc.data.SkillData skill) {
        if (!isAlive()) return;
        if (this.level() instanceof ServerLevel level && combat != null) {
            this.setTarget(target);
            combat.begin(level, target, skill);
        }
    }

    private final dev.bs2mc.combat.progression.EnemyDebuffs debuffs = new dev.bs2mc.combat.progression.EnemyDebuffs();

    private void applyPenalties(SkillData skill) {
        debuffs.receive(skill, level().getGameTime(), enemyId(), this::statesNow, id -> {
            // Spell dispels may remove temporary effects only. Never undo event commands or immortal forms.
            if (eventStates.contains(id)) return;
            var state = Bs2Game.state(id);
            if (state == null || state.resistsDeath()) return;
            boolean changed = buffs.remove(id) != null;
            if (afflictions.remove(id) || changed) battleChanged.run();
        });
    }

    private final EnemyAfflictions afflictions = new EnemyAfflictions();

    /** States its own skills gave it (a charge, "unbreakable"): state id -> the game tick it wears off. */
    private final java.util.Map<Integer, Long> buffs = new java.util.HashMap<>();
    /** BS2's states that keep a foe from being broken (VR bs2ids.js UNBREAKABLE_STATES: Forbidden Break, Unbreakable(Lie)). */
    static final java.util.Set<Integer> UNBREAKABLE_STATES = java.util.Set.of(33, 135);

    /** Active states from battle events, its own skills and the hero. */
    public java.util.Set<Integer> statesNow() {
        long now = this.level().getGameTime();
        buffs.values().removeIf(until -> until <= now);
        if (staggerState == 0 && buffs.isEmpty() && afflictions.ids().isEmpty()) return eventStates;
        java.util.Set<Integer> all = new java.util.HashSet<>(eventStates);
        if (staggerState != 0) all.add(staggerState);
        all.addAll(buffs.keySet());
        all.addAll(afflictions.ids());
        return all;
    }

    /**
     * A skill of its own on itself (scope "the user": a charge, a guard, "unbreakable"): its "add state" effects for the
     * state's turns ({@link dev.bs2mc.data.StateData#TURN_SECONDS} s each; to the end of the fight when it never wears
     * off by itself). A state that holds one still staggers it, as an event's does.
     */
    public void selfBuff(ServerLevel level, dev.bs2mc.data.SkillData s) {
        boolean locked = false;
        for (var ef : s.addsStates()) {
            var st = Bs2Game.state(ef.dataId());
            if (st == null || this.getRandom().nextDouble() >= ef.value1()) continue;
            if (st.restriction() >= 4) { restrict(st); return; }
            int turns = st.autoRemoval() == 0 ? 10 : st.minTurns() + this.getRandom().nextInt(Math.max(1, st.maxTurns() - st.minTurns() + 1));
            // State 34 lasts through her next action, even if the player keeps running.
            buffs.put(st.id(), dinah() && st.id() == 34 ? Long.MAX_VALUE : level.getGameTime() + (long) Math.max(1, turns) * dev.bs2mc.data.StateData.TURN_SECONDS * 20);
            locked |= UNBREAKABLE_STATES.contains(st.id());
        }
        battleChanged.run();
        level.sendParticles(locked ? ParticleTypes.SQUID_INK : ParticleTypes.ENCHANT, getX(), getY() + getBbHeight() * 0.5, getZ(),
                locked ? 30 : 20, getBbWidth() * 0.4, getBbHeight() * 0.4, getBbWidth() * 0.4, 0.05);
        level.playSound(null, getX(), getY(), getZ(), locked ? SoundEvents.WITHER_AMBIENT : SoundEvents.EVOKER_PREPARE_ATTACK,
                SoundSource.HOSTILE, 0.8F, locked ? 0.7F : 1.0F);
    }

    /** Script 113. The three sword marks do not expire. Never alter event or player states. */
    void swordMark(int mark) {
        if (mark < 66 || mark > 68) return;
        buffs.keySet().removeIf(id -> id >= 66 && id <= 68);
        buffs.put(mark, Long.MAX_VALUE);
        battleChanged.run();
    }

    /** Can no Break stop it now (a state of BS2's "unbreakable")? */
    public boolean unbreakableNow() {
        for (int id : statesNow()) if (UNBREAKABLE_STATES.contains(id)) return true;
        return false;
    }

    /** The game's states a battle event gave it (333): for the duration of this fight. */
    private final java.util.Set<Integer> eventStates = new java.util.HashSet<>();

    /**
     * A battle event's state (333): added or taken away. One that resists death (the game's 不死身, state 10) keeps it
     * standing at no HP; one that holds it still (restriction 4: Break, sleep, stun) staggers it.
     */
    public void eventState(int id, boolean add) {
        if (!add) {
            if (id == staggerState && id != 0) clearStagger();
            boolean changed = eventStates.remove(id);
            changed |= buffs.remove(id) != null;
            if (afflictions.remove(id) || changed) battleChanged.run();
            return;
        }
        if (id == 1) { if (!immortal() && this.level() instanceof ServerLevel l) this.kill(l); return; }   // death itself
        var st = Bs2Game.state(id);
        if (st != null && st.restriction() >= 4 && this.isAlive()) restrict(st);
        else if (eventStates.add(id)) battleChanged.run();
    }

    /** Does a state it was given keep it from dying (the game's feature "state resist" of death)? */
    public boolean immortal() {
        for (int id : eventStates) { var st = Bs2Game.state(id); if (st != null && st.resistsDeath()) return true; }
        return false;
    }

    /** HP as the game counts it, in per cent (a battle event's "enemy HP at or under"). */
    public double hpPercent() {
        return this.getMaxHealth() <= 0 ? 0 : 100.0 * this.getHealth() / this.getMaxHealth();
    }

    /** Change Enemy HP (331), in the game's HP: scaled as its health is. */
    public void addGameHp(int n, boolean allowDeath) {
        if (!this.isAlive()) return;
        float hp = (float) (this.getHealth() + n * hpScale());
        this.setHealth(allowDeath ? hp : Math.max(hp, minHealth()));
        // 331 changes HP directly. Unlike hurtServer, setHealth does not run the death callback.
        // Check the final value: an immortal phase holds at minHealth until its event releases it.
        if (getHealth() <= 0 && level() instanceof ServerLevel) die(damageSources().generic());
    }

    /** Recover All (334): full HP and MP, its states gone. */
    public void recoverAll() {
        clearStagger();
        eventStates.clear();
        buffs.clear();
        afflictions.clear();
        debuffs.clear();
        mp = params()[1];
        this.setHealth(this.getMaxHealth());
        battleChanged.run();
    }

    /** Enemy Transform (336): another of the game's enemies, the same share of its HP left. */
    public void transform(int enemyId) {
        int oldId = enemyId();
        if (setEnemy(enemyId, false)) {
            battleChanged.run();
            PerformanceLog.record("enemy_transform", "from=%d to=%d tick=%d", oldId, enemyId, level().getGameTime());
            releasedBlow();
            reply = null;
            recovery.clear();
            debuffs.clear();
            pending = null; // a queued skill belongs to the old form
            if (EnemyCombatGoal.DECISIONS) nextMove = 0;
            plan = null;
            zone = null;
            if (phase() != Phase.STAGGER) { setPhase(Phase.CHASE); timer = 0; }
        }
    }

    private float minHealth() {
        return Math.max(0.01F, this.getMaxHealth() * 0.001F);
    }

    /** Health as the fight sets it - never down to nothing while it cannot die (a boss's phase waits on it at 0%). */
    @Override
    public void setHealth(float health) {
        // Also called by LivingEntity before the subclass fields have been initialized.
        float before = battleChanged == null ? 0 : getHealth();
        super.setHealth(health <= 0 && eventStates != null && immortal() ? minHealth() : health);
        if (battleChanged != null && getHealth() > 0 && before != getHealth()) battleChanged.run();
    }

    /** A bonfire's rest (EnemyRoster): healed, the fight forgotten, back where it was placed. */
    public void backHome(Vec3 home, float yaw) {
        counter.reset();
        recovery.clear();
        actionTurn = 1;
        flaskUsed = false;
        nextRecovery = 0;
        contacts = null;
        reply = null;
        if (dinah()) clearDinahCharge();
        releasedBlow();
        if (arenaRadius() > 0) {
            this.entityData.set(ARENA_R, 0.0F);
            clearFighters();
        }
        party = 1;
        bossPhase = 0;
        roarUntil = 0;
        pending = null;
        nextMove = 0;
        buffs.clear();
        eventStates.clear();
        afflictions.clear();
        debuffs.clear();
        mp = params()[1];
        applyHp(true);
        grogOf = -1;
        this.setHealth(this.getMaxHealth());
        this.setTarget(null);
        this.setLastHurtByMob(null);
        this.getNavigation().stop();
        setPhase(Phase.CHASE);
        plan = null;
        zone = null;
        comboStep = 0;
        this.teleportTo(home.x, home.y, home.z);
        this.setYRot(yaw);
        this.setYHeadRot(yaw);
    }

    // The interpreter owns these enemies. Keep normal chunk unloading, but never write them as field enemies.
    private Runnable storyDeath;
    private boolean rewardClaimed;
    private PatrolNavigation.Post post;

    boolean storyControlled() { return storyDeath != null; }

    /** Called after formation placement. Each member returns to its own spot. */
    public void setPatrol(boolean patrol) { post = patrol ? new PatrolNavigation.Post(position()) : null; }
    boolean patrol() { return post != null && !isBoss(); }
    void leavePost() { if (patrol()) post.leave(); }

    public void investigate(Vec3 point) {
        if (patrol() && getTarget() == null) combat.lastSeen = point;
    }

    /** A prompt or a return to safe ground invalidates the path and the old warning on the floor. */
    public void cancelWindup() {
        if (combat != null) combat.stop();
        if (phase() != Phase.WINDUP) return;
        setPhase(Phase.CHASE);
        plan = null;
        zone = null;
        comboStep = 0;
    }

    public void onStoryDeath(Runnable onDeath) {
        onStoryDeath(onDeath, false);
    }

    public void onStoryDeath(Runnable onDeath, boolean alreadyRewarded) {
        storyDeath = onDeath;
        rewardClaimed = alreadyRewarded;
    }

    @Override
    public boolean saveAsPassenger(ValueOutput output) {
        return storyDeath == null && super.saveAsPassenger(output);
    }

    /** A placed field enemy falls: its roster remembers, so a bonfire's rest can bring it back. */
    /** The painting has already sunk below the floor. A vanilla smoke cloud at full height hides the next foe. */
    @Override
    public void makePoofParticles() {}

    @Override
    public void die(DamageSource source) {
        // A corpse remains tracked during its death animation. Cancel all scheduled strikes now.
        setPhase(Phase.CHASE);
        plan = null;
        zone = null;
        pending = null;
        comboStep = 0;
        super.die(source);
        if (this.level() instanceof ServerLevel level && entityData.get(ARENA_R) > 0 && !passArena()) {
            for (java.util.UUID id : inArena) {
                if (level.getPlayerByUUID(id) instanceof ServerPlayer p && !p.isSpectator())
                    p.sendSystemMessage(Component.translatable("message.bs2mc.arena_won"), true);
            }
            Vec3 c = arenaCenter();
            level.playSound(null, c.x, c.y, c.z, SoundEvents.BEACON_DEACTIVATE, SoundSource.HOSTILE, 1.0F, 0.7F);
            this.entityData.set(ARENA_R, 0.0F);
            clearFighters();
        }
        if (this.level() instanceof ServerLevel level) {
            EnemyRoster roster = EnemyRoster.get(level);
            if (roster.has(this.getUUID())) roster.died(this.getUUID());
            if (storyDeath != null) storyDeath.run();
            if (!rewardClaimed) {
                if (storyDeath != null) rewardClaimed = true;
                reward(level);
            }
        }
    }

    /**
     * Its souls (the game's gold) and EXP, from the database: to every player alive within 32 blocks, each in full (in
     * the game the whole party gains them; here each player is a hero of their own).
     */
    private void reward(ServerLevel level) {
        EnemyData e = Bs2Game.enemy(enemyId());
        if (e == null || (e.exp() <= 0 && e.gold() <= 0)) return;
        var recipients = level.players().stream()
                .filter(p -> !p.isSpectator() && p.isAlive() && p.distanceToSqr(this) <= 32 * 32).toList();
        int souls = dev.bs2mc.rpg.Hero.enemySouls(e.gold(), recipients);
        for (ServerPlayer p : recipients) {
            if (souls > 0) dev.bs2mc.rpg.Hero.addGold(p, souls);
            if (e.exp() > 0) dev.bs2mc.rpg.Hero.gainExp(p, e.exp());
            p.sendSystemMessage(e.exp() == 0 ? Component.translatable("message.bs2mc.souls_only", souls)
                    : Component.translatable("message.bs2mc.reward", souls, e.exp()), true);
        }
        level.sendParticles(ParticleTypes.SOUL, getX(), getY() + getBbHeight() * 0.5, getZ(), 4, 0.3, 0.4, 0.3, 0.02);
    }

    /** Can a Break stagger it at all? (Its rate of state 8 is above 0.) */
    public boolean breakable() {
        EnemyData e = Bs2Game.enemy(enemyId());
        return e == null || e.breakRate() > 0;
    }

    /** Is it open to a Break now: guarding, or early in a wind-up? */
    public boolean breakOpen() {
        Phase p = phase();
        if (!breakable() || unbreakableNow() || (p == Phase.WINDUP && braced())) return false;
        return p == Phase.GUARD || (p == Phase.WINDUP && windupAge <= (isBoss() ? BREAK_WINDOW_BOSS : BREAK_WINDOW));
    }

    boolean restricted() {
        return phase() != Phase.STAGGER && afflictions.restricted();
    }

    private void restrict(dev.bs2mc.data.StateData state) {
        if (state.id() == 7 || state.id() == 8) {
            breakEnemy(state.id());
            return;
        }
        applyTimedState(state);
        if (restricted()) cancelWindup();
    }

    private void applyTimedState(dev.bs2mc.data.StateData state) {
        int turns = state.minTurns() + getRandom().nextInt(Math.max(1, state.maxTurns() - state.minTurns() + 1));
        afflictions.apply(state, Math.max(1, turns), level().getGameTime());
        battleChanged.run();
    }

    private void clearStagger() {
        if (phase() != Phase.STAGGER) return;
        setPhase(Phase.CHASE);
        timer = 0;
    }

    void exposeAfterMiss(int cost) {
        // Keep the last HP for the normal defeat and reward path.
        addGameHp(-Math.max(0, cost), false);
        finishAction(Phase.RECOVER);
        breakEnemy(13);
    }

    public void breakEnemy() {
        breakEnemy(8);
    }

    // VR combat/damage.js: the active restriction matters to troop branches; Hard Break lasts longer.
    private void breakEnemy(int state) {
        if (usesActionTable() && buffs.keySet().removeIf(ChargeWindow::preparation))
            battleChanged.run();
        setPhase(Phase.STAGGER);
        staggerState = state;
        timer = state == 7 ? 3.2 : STAGGER_TIME;
        comboStep = 0;
        plan = null;
        zone = null;
        this.getNavigation().stop();
        if (this.level() instanceof ServerLevel level) {
            if (dinah()) {
                clearDinahCharge();
                dev.bs2mc.story.StoryState.get(level.getServer()).setSw(24, false);
            }
            // T174p6 clears S24 on incapacitation. Real-time Break may finish before the next troop turn.
            if (enemyId() == 184) {
                if (pending != null && EnemyCombatGoal.requiresCharge(enemyId(), pending)) pending = null;
                buffs.remove(32); // Preparation's AGI boost has remove_by_restriction in States.
                eventStates.remove(32);
                battleChanged.run();
                dev.bs2mc.story.StoryState.get(level.getServer()).setSw(24, false);
            }
            level.playSound(null, getX(), getY(), getZ(), SoundEvents.ANVIL_LAND, SoundSource.HOSTILE, 0.8F, 0.5F);
            level.sendParticles(ParticleTypes.CRIT, getX(), getY() + getBbHeight() * 0.6, getZ(), 24, getBbWidth() * 0.4, getBbHeight() * 0.3, getBbWidth() * 0.4, 0.3);
        }
    }

    /** Transfer the patrol sprite's hit once, before the first AI tick chooses a target. */
    public boolean openingStrike(ServerLevel level, Player player, boolean surprise) {
        if (isBoss() || !isAlive() || getTarget() != null) return false;
        // MapEvents already checked the ray to the sprite. Formation may shift the first member.
        if (!surprise) setTarget(player);
        boolean hit = resolveHit(level, level.damageSources().playerAttack(player), 1F, true);
        if (hit && surprise && isAlive()) setTarget(player);
        return hit;
    }

    /**
     * A blow on it (combat/damage.js playerHitEnemy): the perfect guard's power; a charged swing early in a wind-up or on
     * a guard breaks it; a charged swing on a staggered one is the big attack (×2, and it gets up); a guard takes 70%
     * off; one that has not noticed the player yet takes a backstab (×2).
     */
    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float damage) {
        return resolveHit(level, source, damage, false);
    }

    private static final WeaponSweep<ServerPlayer> SWEEP = new WeaponSweep<>();

    private void sweepNear(ServerLevel level, ServerPlayer player, DamageSource source, SkillData landed) {
        if (!SWEEP.begin(player, level.getGameTime(), landed) || !fighter(player)
                || dev.bs2mc.story.PartyDeath.downed(player)) return;
        var maps = dev.bs2mc.map.MapPlacements.get(level).maps();
        for (var other : level.getEntitiesOfClass(Bs2Enemy.class, getBoundingBox().inflate(WeaponSweep.RANGE))) {
            if (other == this || !other.acceptsSpell() || other.getTarget() == null
                    || !WeaponSweep.reaches(distanceToSqr(other), other.getBbWidth())
                    || !hasLineOfSight(other) || !other.hasLineOfSight(player)) continue;
            boolean sameMap = true;
            for (var map : maps) if (map.covers(player.getBlockX(), player.getBlockZ())
                    != map.covers(other.getBlockX(), other.getBlockZ())) { sameMap = false; break; }
            if (sameMap) other.resolveHit(level, source, 1F, false, true);
        }
    }

    private boolean resolveHit(ServerLevel level, DamageSource source, float damage, boolean fromPatrolSprite) {
        return resolveHit(level, source, damage, fromPatrolSprite, false);
    }

    private boolean resolveHit(ServerLevel level, DamageSource source, float damage, boolean fromPatrolSprite, boolean secondary) {
        if (source.getEntity() instanceof Player p && !canEngage(p)) return false;
        Player attacker = null;
        SkillData landed = null;
        boolean critical = false;
        boolean staggered = phase() == Phase.STAGGER;
        double grogMult = 0;
        float contact = 0;
        if (level.getGameTime() < roarUntil && !source.is(net.minecraft.tags.DamageTypeTags.BYPASSES_INVULNERABILITY)) return false;
        // the world's own harm is not the game's: a big picture against a wall, a crowd, a fall
        if (source.is(net.minecraft.world.damagesource.DamageTypes.IN_WALL) || source.is(net.minecraft.world.damagesource.DamageTypes.CRAMMING)
                || source.is(net.minecraft.world.damagesource.DamageTypes.FALL)) return false;
        if (spellDamage >= 0) {                              // a spell of the hero's (skillHit): its damage as it is
            damage = spellDamage;
            spellDamage = -1;
        } else if (source.getEntity() instanceof Player p) {
            if (source.getDirectEntity() != p) return false;  // arrows and the like: only the game's weapons hurt its enemies
            long now = level.getGameTime();
            Long last = hitBy.get(p.getUUID());
            if (last != null && now - last < HIT_AGAIN && now >= last) return false;
            // A closed event plane is invisible to vanilla melee picking, including sweep hits.
            if (!fromPatrolSprite && Double.isFinite(doorDistance(p.getEyePosition(), getEyePosition()))) return false;
            if (!PlayerCombat.swingContact(p, now, secondary)) return false;
            PlayerCombat.arrived(p);
            attacker = p;
            float strength = PlayerCombat.swingStrength(p, now);
            float power = PlayerCombat.damageMult(p, now);
            dev.bs2mc.data.RObject art = !secondary && p instanceof net.minecraft.server.level.ServerPlayer spl ? dev.bs2mc.rpg.Skills.takeArmed(spl) : null;
            if (WEAPON_ATTACK && art != null && p instanceof ServerPlayer wielder)
                art = dev.bs2mc.combat.progression.ArtChain.resolve(wielder, art);
            // A queued weapon art supersedes every part of the basic-attack experiment.
            var basic = art == null ? weaponSkill(p) : attackSkill();
            landed = art == null ? basic : Bs2Game.skill(art.i("id"));
            int hits = !secondary && art == null ? weaponHits(p, basic) : 1;
            double game = rollBlow(p, this.getRandom(), basic, hits) * power;
            double answer = 0;
            // Do not bank replies between forms, spend them on another enemy, or turn a weak click into a riposte.
            if (!secondary && takesReply() && art == null && strength >= STRONG_SWING && power >= 1
                    && Riposte.stat(basic) >= 0) {
                answer = spendReply(p, level);
                boolean counter = answer > 0;
                if (counter || phase() == Phase.STAGGER) {
                    int[] stats = params();
                    int stat = Riposte.stat(basic);
                    int[] user = dev.bs2mc.combat.PlayerStates.withRates(playerParams(p), p);
                    double floor = Riposte.weaponFloor(stats, replyScale(stats[0]), stat, user, stat == 0 ? dev.bs2mc.rpg.Hero.hp(p) : 0);
                    // The existing big attack doubles damage below. A broken stance alone earns half a counter.
                    if (counter) floor *= answer;
                    if (phase() == Phase.STAGGER) floor *= counter ? .5 : .25;
                    if (EnemyCombatGoal.TRACE) com.mojang.logging.LogUtils.getLogger().info(
                            "combat: riposte E{} tick={} player={} counter={} normal={} floor={}", enemyId(), now, p.getId(), counter, game, floor);
                    game = Math.max(game, floor);
                }
            }
            game *= elementRate(p, art == null ? basic.id() : art.i("id"));
            if (art != null) {                                // a weapon art armed on the blade (rpg.Skills): its formula and states
                var technique = Bs2Game.skill(art.i("id"));
                double v = technique == null || technique.damageType() == 6 ? -1 : skillDamage(p, technique) * technique.repeats();
                if (takesReply() && strength >= STRONG_SWING && power >= 1 && v > 0
                        && Riposte.stat(technique) >= 0) {
                    answer = spendReply(p, level);
                    if (answer > 0) {
                        int stat = Riposte.stat(technique);
                        int[] user = dev.bs2mc.combat.PlayerStates.withRates(playerParams(p), p);
                        int[] stats = params();
                        double floor = Riposte.weaponFloor(stats, replyScale(stats[0]), stat, user, stat == 0 ? dev.bs2mc.rpg.Hero.hp(p) : 0);
                        v = Math.max(v, floor * answer / power * (phase() == Phase.STAGGER ? .5 : 1));
                    }
                }
                if (v >= 0) game = v * power * (WEAPON_ATTACK ? elementRate(p, technique.id()) : 1);
                if (WEAPON_ATTACK && technique != null) game += SpellDamage.hpCut(technique, maxHp(), enemyId(), statesNow()) * power;
                skillStates(art);
                int animation = art.i("animation_id");
                if (animation < 0 && p instanceof net.minecraft.server.level.ServerPlayer wielder) {
                    var weapon = dev.bs2mc.rpg.Hero.dbItem('w', dev.bs2mc.rpg.Hero.of(wielder).weapon());
                    animation = weapon == null ? 0 : weapon.i("animation_id");
                }
                if (!dev.bs2mc.story.StoryRunner.animateWeaponArt(this, animation))
                    level.sendParticles(ParticleTypes.ENCHANTED_HIT, getX(), getY() + getBbHeight() * 0.6, getZ(), 16, 0.3, 0.4, 0.3, 0.2);
            }
            // how hard it hit: Minecraft's own scale of a half-charged swing
            double charge = 0.2 + 0.8 * strength * strength;
            game *= charge;
            grogMult = power * charge;
            boolean strong = !secondary && strength >= STRONG_SWING;
            boolean big = false;
            Phase ph = phase();
            if (WEAPON_ATTACK && WeaponCritical.ENABLED && answer == 0 && strong && art == null && !fromPatrolSprite
                    && ph != Phase.GUARD && ph != Phase.STAGGER && power == 1 && getTarget() != null
                    && game > 0 && p instanceof ServerPlayer sp) {
                double chance = WeaponCritical.chance(basic.id(), dev.bs2mc.rpg.Hero.criticalRate(sp), enemyId(), statesNow());
                critical = chance >= 1 || (chance > 0 && getRandom().nextDouble() < chance);
                if (critical) game *= 2;
            }
            if (ph == Phase.STAGGER) {
                if (strong) {
                    game *= 2;
                    big = true;
                    bigAttack(level);
                }
            } else if (this.getTarget() == null) {
                game *= 2;                                    // a backstab
                grogMult *= 2;
            } else if (ph == Phase.GUARD) {
                if (!WEAPON_ATTACK || !WeaponEffects.ignoresGuard(landed, getRandom())) {
                    game *= GUARDED_MULT;
                    grogMult *= GUARDED_MULT;
                }
                if (strong && breakOpen()) breakEnemy();
            } else if (strong && breakOpen()) {
                // Only a basic swing interrupt arms this protection. Guard, skills and groggy stay independent.
                if (isBoss()) entityData.set(BRACED, true);
                breakEnemy();
            }
            if (!secondary && art == null && !fromPatrolSprite && p.getMainHandItem().getItem() instanceof dev.bs2mc.item.KnightSwordItem)
                contact = big ? 0.82F : strong ? 0.61F : 0.39F;
            if (isBoss()) game = Math.min(game, maxHp() * (big ? BOSS_BIG_HIT_CAP : BOSS_HIT_CAP));
            damage = (float) (Math.max(1, game * dev.bs2mc.combat.Tune.get("playerDamage")) * hpScale());
            if (EnemyCombatGoal.TRACE) com.mojang.logging.LogUtils.getLogger().info(
                    "combat: swing tick={} player={} E{} #{} skill={} hits={} strength={} phase={} damage={} hp={}",
                    now, p.getId(), enemyId(), getId(), art == null ? basic.id() : art.i("id"), hits, strength,
                    ph, damage / hpScale(), hp());
            hitBy.put(p.getUUID(), now);
            this.invulnerableTime = 0;                        // three players hitting in one tick all land (HIT_AGAIN is per player)
        }
        // Keep normal death, rewards and the story immortality floor during transformations.
        if (damage > 0 && source.getEntity() instanceof Player p && dev.bs2mc.combat.PlaytestMode.active(p))
            damage = Math.max(damage, 10 * (getMaxHealth() + getAbsorptionAmount()));
        double beforeHit = hp();
        boolean hurt = super.hurtServer(level, source, damage);
        if (hurt && critical && hp() < beforeHit)
            level.sendParticles(ParticleTypes.CRIT, getX(), getY(.6), getZ(), 12, .28, .25, .28, .15);
        if (hurt && contact > 0) AnimEntity.strike(level, this, contact, phase() == Phase.GUARD);
        if (hurt && damage > 0 && isAlive() && afflictions.onDamage(() -> getRandom().nextInt(100))) battleChanged.run();
        if (hurt && attacker != null) {
            double stun = 0;
            if (WEAPON_ATTACK && landed != null && attacker instanceof ServerPlayer sp && hp() < beforeHit) {
                WeaponEffects.afterHit(sp, landed, beforeHit - hp());
                if (isAlive() && (landed.id() == 967 || landed.id() == 968)) {
                    applyPenalties(landed);
                    if (landed.id() == 968) for (var effect : landed.addsStates())
                        if (effect.dataId() == 204) tryWeaponState(204, effect.value1());
                }
                if (isAlive()) WeaponEffects.onStrike(sp, landed, this::tryWeaponState);
                stun = WeaponEffects.stun(sp);
            }
            if (isAlive()) groggyHit(level, playerAttack(attacker), stun, grogMult);
        }
        if (!secondary && !staggered && hurt && hp() < beforeHit && attacker != null && isAlive() && level.getGameTime() >= roarUntil)
            combat.counter(level, attacker, landed);
        if (WEAPON_ATTACK && !secondary && hurt && attacker instanceof ServerPlayer sp)
            sweepNear(level, sp, source, landed);
        if (hurt && this.isAlive()) checkBossPhase(level);
        return hurt;
    }

    // ---- the hero's skills (dev.bs2mc.rpg.Skills) ----------------------------------------------------------------

    /** Damage of a spell about to land (game HP × hpScale), or -1. */
    private float spellDamage = -1;

    /** A skill's damage from {@code p} on this enemy in game HP (a single roll, with its spread), or -1 if none. */
    double skillDamage(Player p, dev.bs2mc.data.SkillData s) {
        if (s == null || (s.damageType() != 1 && s.damageType() != 5 && s.damageType() != 6)) return -1;
        dev.bs2mc.combat.Formula f = dev.bs2mc.combat.Formula.parse(s.formula());
        double v;
        if (WEAPON_ATTACK && WeaponAttack.special(s)) v = weaponDamage(p, s);
        else if (WEAPON_ATTACK && SpellDamage.applies(s))
            v = SpellDamage.base(s, dev.bs2mc.combat.PlayerStates.withRates(playerParams(p), p), params(),
                    s.id() == 838 && p instanceof ServerPlayer sp ? dev.bs2mc.rpg.Hero.mp(sp) : 0, hp(), maxHp());
        else if (f == null) return -1;
        else v = Math.max(0, f.eval(dev.bs2mc.combat.PlayerStates.withRates(playerParams(p), p), params()));
        v += (this.getRandom().nextDouble() * 2 - 1) * v * s.variance() / 100.0;
        return v;
    }

    /** Feature 14 grants immunity and 13 scales the chance, including features of current states. */
    void skillStates(dev.bs2mc.data.RObject s) {
        if (WEAPON_ATTACK) applyPenalties(Bs2Game.skill(s.i("id")));
        for (Object o : s.list("effects")) {
            if (o instanceof dev.bs2mc.data.RObject e && e.i("code") == 21 && e.i("data_id") > 1)
                tryWeaponState(e.i("data_id"), e.d("value1"));
        }
    }

    private void tryWeaponState(int id, double chance) {
        var st = Bs2Game.state(id);
        if (st == null) return;
        EnemyData enemy = Bs2Game.enemy(enemyId());
        if (enemy != null) chance *= enemy.stateRate(id);
        for (int active : statesNow()) {
            var state = Bs2Game.state(active);
            if (state == null) continue;
            for (var feature : state.features()) {
                if (feature.dataId() != id) continue;
                if (feature.code() == 14) chance = 0;
                if (feature.code() == 13) chance *= feature.value();
            }
        }
        if (getRandom().nextDouble() >= chance) return;
        if (st.restriction() >= 4) restrict(st);
        else applyTimedState(st);
    }

    /** A roar locks out the whole hit, unlike a resisted state on an otherwise valid target. */
    public boolean acceptsSpell() {
        return isAlive() && level().getGameTime() >= roarUntil;
    }

    /** A spell rolls its formula and state chances separately for every hit on a living target. */
    public void skillHit(ServerLevel level, Player p, dev.bs2mc.data.SkillData sd, dev.bs2mc.data.RObject raw) {
        if (sd == null || !canEngage(p)) return;
        PlayerCombat.arrived(p);
        for (int i = 0; i < sd.repeats() && acceptsSpell(); i++) {
            double game = skillDamage(p, sd);
            if (takesReply() && game > 0 && reply != null && Riposte.stat(sd) == 4) {
                int[] stats = params();
                int magic = dev.bs2mc.combat.PlayerStates.withRates(playerParams(p), p)[4];
                game = Math.max(game, spendReply(p, level) * Riposte.floor(stats[0], replyScale(stats[0]), magic, stats[5]));
            }
            if (game >= 0) game *= elementRate(p, sd.id());
            if (WEAPON_ATTACK) {
                double cut = SpellDamage.hpCut(sd, maxHp(), enemyId(), statesNow());
                if (cut > 0) game = Math.max(0, game) + cut;
            }
            if (game > 0 && sd.damageType() == 6 && p instanceof ServerPlayer caster) {
                int taken = Math.min(mp, (int) game);
                addGameMp(-taken);
                if (taken > 0) dev.bs2mc.rpg.Hero.addMp(caster, taken);
            } else if (game > 0 && sd.damageType() != 6) {
                if (isBoss()) game = Math.min(game, maxHp() * BOSS_BIG_HIT_CAP);
                double before = hp();
                spellDamage = (float) (Math.max(1, game) * hpScale());
                this.invulnerableTime = 0;
                boolean hurt = hurtServer(level, level.damageSources().indirectMagic(p, p), spellDamage);
                spellDamage = -1;
                if (hurt && sd.damageType() == 5 && before > hp()) {
                    double drained = Math.min(game, before - hp());
                    p.heal((float) (drained * p.getMaxHealth() / Math.max(1, playerParams(p)[0])));
                }
                if (hurt && isAlive()) groggyHit(level, playerParams(p)[4], 0, 1);
            }
            if (isAlive()) {
                if (getTarget() == null) setTarget(p);
                skillStates(raw);
            }
        }
    }

    // ---- a boss's phases ------------------------------------------------------------------------------------------

    public int bossPhase() { return bossPhase; }

    /** The HP shares below which more of its actions open (the action condition "HP ≤ X%"), highest first. */
    double[] phaseLines() {
        return actions().stream().filter(a -> a.conditionType() == 2 && a.param2() > 0 && a.param2() < 1)
                .map(EnemyData.Action::param2).distinct().sorted(java.util.Comparator.reverseOrder())
                .mapToDouble(Double::doubleValue).toArray();
    }

    /**
     * A boss's HP crossed a line where its later actions open (Frederick: 50%): it roars - 2 s, unhurt, pushing everyone
     * back, the new phase named on screen - so the new mode never comes without warning (design doc, the bosses).
     */
    private void checkBossPhase(ServerLevel level) {
        if (!isBoss()) return;
        double[] lines = phaseLines();
        double frac = this.getHealth() / this.getMaxHealth();
        if (bossPhase >= lines.length || frac > lines[bossPhase]) return;
        while (bossPhase < lines.length && frac <= lines[bossPhase]) bossPhase++;
        battleChanged.run();
        roarUntil = level.getGameTime() + ROAR_TICKS;
        setPhase(Phase.RECOVER);
        timer = ROAR_TICKS / 20.0;
        plan = null;
        zone = null;
        comboStep = 0;
        level.playSound(null, getX(), getY(), getZ(), SoundEvents.RAVAGER_ROAR, SoundSource.HOSTILE, 1.5F, 0.7F);
        level.sendParticles(ParticleTypes.SONIC_BOOM, getX(), getY() + getBbHeight() * 0.5, getZ(), 1, 0, 0, 0, 0);
        level.sendParticles(ParticleTypes.CLOUD, getX(), getY() + 0.2, getZ(), 40, ROAR_PUSH * 0.4, 0.1, ROAR_PUSH * 0.4, 0.1);
        for (ServerPlayer p : level.players()) {
            double dx = p.getX() - getX(), dz = p.getZ() - getZ(), d = Math.hypot(dx, dz);
            if (fighter(p) && canEngage(p) && d < ROAR_PUSH) {
                double k = 1.2 * (1 - d / ROAR_PUSH) + 0.4;
                p.push(dx / Math.max(d, 0.1) * k, 0.3, dz / Math.max(d, 0.1) * k);
                p.hurtMarked = true;                      // the client moves the player: tell it
            }
            if (p.distanceToSqr(this) < 32 * 32)
                p.sendSystemMessage(Component.translatable("message.bs2mc.boss_phase", this.getDisplayName()), true);
        }
    }

    /** The player's ATK for the groggy gauge (their hero's, dev.bs2mc.rpg.Hero). */
    static int playerAttack(Player p) {
        return playerParams(p)[2];
    }

    /** The player's eight parameters: their hero's class at its level with its equipment (dev.bs2mc.rpg.Hero). */
    public static int[] playerParams(Player p) {
        return dev.bs2mc.rpg.Hero.params(p);
    }

    private static dev.bs2mc.data.SkillData attackSkill() {
        dev.bs2mc.data.SkillData s = Bs2Game.skill(1);
        return s != null && dev.bs2mc.combat.Formula.parse(s.formula()) != null ? s : dev.bs2mc.combat.Moves.PLAIN_ATTACK;
    }

    private static SkillData weaponSkill(Player player) {
        SkillData plain = attackSkill();
        if (!WEAPON_ATTACK || !(player instanceof ServerPlayer serverPlayer)) return plain;
        var weapon = dev.bs2mc.rpg.Hero.dbItem('w', dev.bs2mc.rpg.Hero.of(serverPlayer).weapon());
        if (weapon == null) return plain;
        return WeaponEffects.select(serverPlayer, WeaponAttack.resolve(Bs2Game.skill(WeaponAttack.skillId(weapon.s("note"))), plain));
    }

    private static int weaponHits(Player player, SkillData basic) {
        return WEAPON_ATTACK && player instanceof ServerPlayer sp ? WeaponAttack.hits(basic, WeaponAttack.extraHits(sp)) : 1;
    }

    private double weaponDamage(Player p, SkillData skill) {
        int[] user = dev.bs2mc.combat.PlayerStates.withRates(playerParams(p), p);
        if (p instanceof ServerPlayer sp) user = WeaponEffects.withFocus(sp, skill, user);
        return WeaponAttack.damage(skill, user, params(),
                dev.bs2mc.rpg.Hero.hp(p), hp(), maxHp(), statesNow().contains(29));
    }

    private double blowBase(Player player, SkillData basic) {
        if (WEAPON_ATTACK) return Math.max(0, weaponDamage(player, basic));
        return Math.max(0, dev.bs2mc.combat.Formula.parse(basic.formula())
                .eval(dev.bs2mc.combat.PlayerStates.withRates(playerParams(player), player), params()));
    }

    /** Total before spread. One shared cap, Break check and groggy contribution per physical swing. */
    public double playerBlowBase(Player player) {
        SkillData basic = weaponSkill(player);
        return blowBase(player, basic) * weaponHits(player, basic);
    }

    /** How much the elements of skill {@code skillId} (1: the plain attack) used by {@code p} hurt this enemy. */
    double elementRate(Player p, int skillId) {
        EnemyData e = Bs2Game.enemy(enemyId());
        if (e == null || !(p instanceof net.minecraft.server.level.ServerPlayer sp) || sp.level().getServer() == null) return 1.0;
        var elements = dev.bs2mc.rpg.Skills.elementsOf(sp, skillId);
        var states = statesNow();
        if (states.isEmpty() || elements.isEmpty()) return e.elementsMaxRate(elements);
        double best = 0;
        for (int element : elements) {
            double rate = e.elementRate(element);
            for (int id : states) {
                var state = Bs2Game.state(id);
                if (state != null) for (var f : state.features())
                    if (f.code() == 11 && f.dataId() == element) rate *= f.value();
            }
            best = Math.max(best, rate);
        }
        return best;
    }

    /** {@link #playerBlowBase} with the skill's spread (VX Ace: ± variance %). */
    double playerBlow(Player p, net.minecraft.util.RandomSource rnd) {
        SkillData basic = weaponSkill(p);
        return rollBlow(p, rnd, basic, weaponHits(p, basic));
    }

    private double rollBlow(Player p, net.minecraft.util.RandomSource rnd, SkillData basic, int hits) {
        double v = blowBase(p, basic);
        double total = 0;
        for (int i = 0; i < hits; i++)
            total += Math.max(0, v + (rnd.nextDouble() * 2 - 1) * v * basic.variance() / 100.0);
        return total;
    }

    /** Tests: forget who hit it when, so the next blow lands whatever {@link #HIT_AGAIN} says. */
    public void forgetHits() {
        hitBy.clear();
    }

    /** No Minecraft armour on top of the game's DEF, which the formulas already take. */
    @Override
    public int getArmorValue() {
        return 0;
    }

    // ---- the groggy gauge ----------------------------------------------------------------------------------------

    /** Its size in game units; 0 when it is never stunned. Worked out again when it becomes another enemy. */
    public double groggyMax() {
        int id = enemyId();
        if (grogOf != id) {
            EnemyData e = Bs2Game.enemy(id);
            double frac = grogMax > 0 ? Mth.clamp(grog / grogMax, 0, 1) : 1;
            int[] ps = params();
            grogMax = Groggy.max(ps, e != null ? e.stunRate() : 1.0) * partyMult(ps[0], isBoss(), party);
            grog = grogMax * frac;
            grogOf = id;
            if (grogMax <= 0) grogDown = false;
            syncGroggy();
        }
        return grogMax;
    }

    /** What is left of the gauge, in game units. */
    public double groggy() {
        groggyMax();
        return grog;
    }

    /**
     * A blow takes some of the gauge away (not from a staggered one, not after it emptied). Emptied, the enemy is broken
     * on its next tick.
     *
     * @param atk  the attacker's ATK
     * @param stun the attacker's weapon stun, 0-1
     * @param mult how hard it hit
     */
    public void groggyHit(ServerLevel level, double atk, double stun, double mult) {
        double max = groggyMax();
        if (max <= 0 || phase() == Phase.STAGGER || grogDown) return;
        double g = Groggy.blow(atk, stun, mult, max);
        if (!(g > 0)) return;
        grog = Groggy.remaining(grog, g, max);
        grogT = level.getGameTime();
        if (grog <= 0) grogDown = true;
        syncGroggy();
    }

    void groggyRefill() {
        if (groggyMax() <= 0) return;
        grog = grogMax;
        grogDown = false;
        syncGroggy();
    }

    /** Goals run before customServerAiStep. A gauge emptied before impact must cancel that blow. */
    boolean consumeGroggyBreak() {
        if (!grogDown || phase() == Phase.STAGGER || !isAlive() || groggyMax() <= 0) return false;
        grogDown = false;
        breakEnemy();                                         // the gauge's Break: whatever its Break rate
        return true;
    }

    /** Also check the gauge when no combat goal ran this tick. */
    private void tickGroggy(ServerLevel level) {
        double max = groggyMax();
        if (max <= 0 || consumeGroggyBreak()) return;
        if (phase() == Phase.STAGGER || grog >= max || level.getGameTime() - grogT < Groggy.DELAY * 20) return;
        grog = Math.min(max, grog + Groggy.regen(max, 0.05));
        syncGroggy();
    }

    private void syncGroggy() {
        float v = Groggy.bar(grog, grogMax);
        if (this.entityData.get(GROGGY) != v) this.entityData.set(GROGGY, v);
    }

    /** Client and server: what is left of the gauge, 0-1, or -1 when the enemy has none. */
    public float groggyLeft() {
        return this.entityData.get(GROGGY);
    }

    /** The big attack the Break opened: a heavy crunch, gold sparks, and the enemy gets up. */
    private void bigAttack(ServerLevel level) {
        level.playSound(null, getX(), getY(), getZ(), SoundEvents.PLAYER_ATTACK_CRIT, SoundSource.PLAYERS, 1.0F, 0.6F);
        level.sendParticles(new net.minecraft.core.particles.DustParticleOptions(0xFFC070, 1.6F), getX(), getY() + getBbHeight() * 0.5, getZ(), 24, 0.5, 0.5, 0.5, 0);
        level.sendParticles(ParticleTypes.ENCHANTED_HIT, getX(), getY() + getBbHeight() * 0.5, getZ(), 30, 0.4, 0.4, 0.4, 0.5);
        setPhase(Phase.RECOVER);
        timer = 0.5;
    }

    private static final net.minecraft.core.particles.DustParticleOptions PARRY_CUE =
            new net.minecraft.core.particles.DustParticleOptions(0xFFCE56, 1.25F);
    private static final net.minecraft.core.particles.DustParticleOptions EVADE_CUE =
            new net.minecraft.core.particles.DustParticleOptions(0x54E4FF, 1.1F);

    // Place the glints on the near side of the sprite, visible only to the fighter who earned them.
    private void showOpening(ServerLevel level) {
        if (!reply.signal(level.getGameTime(), (id, dodge) -> {
            if (!(level.getPlayerByUUID(id) instanceof ServerPlayer viewer) || !fighter(viewer)
                    || viewer.distanceToSqr(this) > 24 * 24 || !viewer.hasLineOfSight(this)) return;
            Vec3 toward = viewer.position().subtract(position()).horizontal().normalize()
                    .scale(Math.min(getBbWidth() * .5, viewer.distanceTo(this) * .45));
            level.sendParticles(viewer, dodge ? EVADE_CUE : PARRY_CUE, false, false,
                    getX() + toward.x, getY(.65), getZ() + toward.z, 4, .17, .14, .17, 0);
        })) reply = null;
    }

    @Override
    public void tick() {
        super.tick();
        if (level() instanceof ServerLevel level && isAlive() && !afflictions.ids().isEmpty()) {
            int count = afflictions.ids().size();
            int slip = afflictions.tick(level.getGameTime(), Math.round(maxHp()));
            if (slip > 0 || count != afflictions.ids().size()) battleChanged.run();
            if (slip > 0) {
                addGameHp(-slip, true);
                if (isAlive()) checkBossPhase(level);
            }
        }
        if (reply != null && tickCount % 5 == 0 && isAlive() && level() instanceof ServerLevel server) showOpening(server);
        if (level().isClientSide()) numbers.sample(tickCount, enemyId(), getHealth(), getMaxHealth(), hpScale(), phase());
    }

    /** Client side: the damage numbers in the air, oldest first. */
    public java.util.Collection<DamagePopup> popups() {
        return numbers.visible;
    }

    // ---- the boss arena -----------------------------------------------------------------------------------------

    /** The arena's radius (0: none), middle (x, floor y, z) - client and server. */
    public float arenaRadius() { return arenaBearer().entityData.get(ARENA_R); }
    public Vec3 arenaCenter() {
        var data = arenaBearer().entityData;
        return new Vec3(data.get(ARENA_X), data.get(ARENA_Y), data.get(ARENA_Z));
    }

    /** Story reinforcements, including T539's six hidden members, share the existing fight. */
    public void shareArena(List<Bs2Enemy> troop) {
        arenaTroop = troop;
    }

    private Bs2Enemy arenaBearer() {
        // Mob registers its targeting goals before subclass fields are initialized.
        if (arenaTroop == null || arenaTroop.isEmpty()) return this;
        for (var member : arenaTroop)
            if (!member.isRemoved() && member.entityData.get(ARENA_R) > 0) return member;
        return this;
    }

    /** Preserve the original centre, entrants and return points when one boss of a group dies. */
    private boolean passArena() {
        for (var next : arenaTroop) {
            if (next == this || !next.isAlive() || next.isRemoved()) continue;
            next.entityData.set(ARENA_X, entityData.get(ARENA_X));
            next.entityData.set(ARENA_Y, entityData.get(ARENA_Y));
            next.entityData.set(ARENA_Z, entityData.get(ARENA_Z));
            next.entityData.set(ARENA_R, entityData.get(ARENA_R));
            next.arenaEmpty = arenaEmpty;
            next.inArena.addAll(inArena);
            arenaFeet.remove(getUUID());
            next.arenaFeet.putAll(arenaFeet);
            entityData.set(ARENA_R, 0F);
            clearFighters();
            return true;
        }
        return false;
    }

    /** A player in the fight: alive, playing (not watching, not building in creative). */
    static boolean fighter(Player p) {
        return p.isAlive() && !p.isSpectator() && !p.isCreative();
    }

    boolean inBattle(Player player) {
        return arenaRadius() > 0 && canEngage(player);
    }

    /** Server-side gate in both directions, including secondary victims and spells. */
    public boolean canEngage(Player player) {
        float radius = arenaRadius();
        if (radius <= 0) return true;
        Vec3 c = arenaCenter();
        return player.level() == level() && fighter(player) && !dev.bs2mc.story.PartyDeath.downed(player)
                && ArenaBoundary.contact(radius, arenaBearer().inArena.contains(player.getUUID()), player.getX() - c.x, player.getZ() - c.z);
    }

    /** The fog closes round here: everyone fighting within the radius is shut in with the boss. */
    public void startArena(ServerLevel level, Vec3 center) {
        startArena(level, center, ARENA_RADIUS);
    }

    /** {@link #startArena(ServerLevel, Vec3)} with a radius of its own (tests). */
    public void startArena(ServerLevel level, Vec3 center, double radius) {
        this.entityData.set(ARENA_X, (float) center.x);
        this.entityData.set(ARENA_Y, (float) center.y);
        this.entityData.set(ARENA_Z, (float) center.z);
        this.entityData.set(ARENA_R, (float) radius);
        clearFighters();
        arenaEmpty = 0;
        for (ServerPlayer p : level.players()) {
            if (!fighter(p) || !ArenaBoundary.inside(radius, p.getX() - center.x, p.getZ() - center.z)) continue;
            inArena.add(p.getUUID());
            if (p.onGround())
                arenaFeet.put(p.getUUID(), p.position());
            p.sendSystemMessage(Component.translatable("message.bs2mc.arena_closed"), true);
        }
        level.playSound(null, center.x, center.y, center.z, SoundEvents.ELDER_GUARDIAN_CURSE, SoundSource.HOSTILE, 0.6F, 0.5F);
    }

    /** The fog lifts. {@code lost}: everyone inside fell - the boss goes home healed and forgets the fight. */
    public void endArena(ServerLevel level, boolean lost) {
        if (arenaRadius() <= 0) return;
        this.entityData.set(ARENA_R, 0.0F);
        clearFighters();
        if (lost && this.isAlive()) {
            EnemyRoster.Entry home = EnemyRoster.get(level).entry(this.getUUID());
            if (home != null) backHome(home.home(), home.yaw());
            else {
                this.setHealth(this.getMaxHealth());
                this.setTarget(null);
            }
            groggyRefill();
        }
    }

    private void clearFighters() {
        inArena.clear();
        arenaFeet.clear();
    }

    /** Prefer the actual last step inside the ring, even on a different stair. A new
     * obstruction can invalidate it. Never project a falling player's Y into a wall. */
    private void returnInside(ServerLevel level, LivingEntity actor, Vec3 c, double limit) {
        Vec3 at = arenaFeet.get(actor.getUUID());
        if (at == null || !safeInside(level, actor, at)) {
            Vec3 inward = new Vec3(c.x - actor.getX(), 0, c.z - actor.getZ()).normalize();
            at = null;
            for (double offset = .4; offset <= 3 && at == null; offset += .5) {
                Vec3 edge = c.subtract(inward.scale(limit - offset));
                for (int dy : new int[]{0, 1, -1, -2}) {
                    Vec3 candidate = new Vec3(edge.x, Math.floor(actor.getY()) + dy, edge.z);
                    if (safeInside(level, actor, candidate)) { at = candidate; break; }
                }
            }
        }
        if (at != null) {
            actor.teleportTo(at.x, at.y, at.z);
            actor.resetFallDistance();
        }
        actor.setDeltaMovement(0, at == null ? Math.min(0, actor.getDeltaMovement().y) : 0, 0);
    }

    private boolean safeInside(ServerLevel level, LivingEntity actor, Vec3 feet) {
        var box = actor.getDimensions(actor.getPose()).makeBoundingBox(feet);
        return level.noCollision(actor, box) && !level.noBlockCollision(actor, box.deflate(.01, 0, .01).move(0, -.05, 0));
    }

    /** Each server tick of a boss: start the fight, keep the ones inside in, end it when no one is left inside. */
    private void tickArena(ServerLevel level) {
        float r = arenaRadius();
        if (r <= 0) {
            if (this.getTarget() instanceof Player p && fighter(p) && this.distanceTo(p) < ARENA_START) startArena(level, this.position());
            return;
        }
        Vec3 c = arenaCenter();
        // Keep every member on its own last footing. Only one handles the party.
        double bd = Math.hypot(getX() - c.x, getZ() - c.z);
        if (bd > r - 1.5) {
            getNavigation().stop();
            returnInside(level, this, c, r - 1.5);
        } else if (bd < r - 2 && onGround()) arenaFeet.put(getUUID(), position());
        if (arenaBearer() != this) return;
        for (ServerPlayer p : level.players()) {
            java.util.UUID id = p.getUUID();
            if (!fighter(p) || p.level() != level) { inArena.remove(id); arenaFeet.remove(id); continue; }
            double dx = p.getX() - c.x, dz = p.getZ() - c.z, d = Math.hypot(dx, dz);
            if (ArenaBoundary.inside(r, dx, dz)) {
                if (d < r - 1 && p.onGround()) arenaFeet.put(id, p.position());
                if (inArena.add(id)) p.sendSystemMessage(Component.translatable("message.bs2mc.arena_closed"), true);
            } else if (inArena.contains(id)) {
                // walking into the fog: it does not let them through
                returnInside(level, p, c, r - FOG_INSET);
                level.sendParticles(ParticleTypes.CLOUD, c.x + dx / d * r, p.getY() + 1, c.z + dz / d * r, 8, 0.3, 0.6, 0.3, 0.01);
                if (this.tickCount % 10 == 0) level.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.SOUL_ESCAPE.value(), SoundSource.HOSTILE, 0.8F, 0.6F);
            }
        }
        // (gone from the level - logged out, moved away: no longer inside)
        inArena.removeIf(id -> !(level.getPlayerByUUID(id) instanceof ServerPlayer p) || !fighter(p));
        arenaFeet.keySet().removeIf(id -> !id.equals(getUUID()) && !inArena.contains(id));
        // no one left inside (fallen, or gone another way): the fight is lost
        if (inArena.isEmpty()) {
            if (++arenaEmpty > 40) endArena(level, true);
        } else arenaEmpty = 0;
    }

    @Override
    protected void customServerAiStep(ServerLevel level) {
        super.customServerAiStep(level);
        tickGroggy(level);
        if (tickCount % 6 == 0 && combat.canCounter() && level.getGameTime() >= roarUntil
                && dev.bs2mc.combat.progression.CounterStance.response(enemyId(), statesNow(), 0) != 0)
            dev.bs2mc.combat.AttackCue.stance(level, this, getTarget());
        // "unbreakable": a dark haze round it while it lasts (a Break will not stop what it winds up)
        if (this.tickCount % 8 == 0 && !buffs.isEmpty() && unbreakableNow())
            level.sendParticles(ParticleTypes.SQUID_INK, getX(), getY() + getBbHeight() * 0.5, getZ(), 3, getBbWidth() * 0.4, getBbHeight() * 0.4, getBbWidth() * 0.4, 0.01);
        if (this.tickCount % 20 == 0) {
            if (hitBy.size() > 8) hitBy.values().removeIf(t -> level.getGameTime() - t > HIT_AGAIN);
            if (!isBoss() && this.getTarget() != null) {
                // the party it fights: players within 32 blocks once it is after someone
                int n = level.getEntitiesOfClass(Player.class, this.getBoundingBox().inflate(32), Bs2Enemy::fighter).size();
                growParty(n);
            }
        }
        if (!isBoss()) return;
        tickArena(level);
        growParty(arenaBearer().inArena.size());
        if (bossEvent == null) {
            bossEvent = new ServerBossEvent(this.getUUID(), this.getDisplayName(), BossEvent.BossBarColor.RED, BossEvent.BossBarOverlay.PROGRESS);
        }
        bossEvent.setProgress(this.getHealth() / this.getMaxHealth());
        if (this.tickCount % 10 == 0) {
            // the bar shows to the party close by (the VR mod's boss fight: everyone in it)
            for (ServerPlayer p : level.players()) {
                boolean near = p.isAlive() && p.distanceToSqr(this) < BOSS_BAR_RANGE * BOSS_BAR_RANGE;
                if (near) bossEvent.addPlayer(p); else bossEvent.removePlayer(p);
            }
        }
    }

    /** Current server-side subscription, independent of the next distance poll. */
    public boolean showsBossBarTo(ServerPlayer player) {
        return bossEvent != null && bossEvent.getPlayers().contains(player);
    }

    /** A transfer can stop tracking and unload the old chunk before the next range check. */
    @Override
    public void stopSeenByPlayer(ServerPlayer player) {
        super.stopSeenByPlayer(player);
        if (bossEvent != null) bossEvent.removePlayer(player);
    }

    @Override
    public void remove(Entity.RemovalReason reason) {
        if (bossEvent != null) bossEvent.removeAllPlayers();
        super.remove(reason);
    }

    /**
     * The hitbox: as tall as the picture, narrower than it (arms, wings and weapons stick out of the body;
     * the VR mod's body is ~80% of the drawn figure, the figure ~70% of the picture).
     */
    @Override
    protected EntityDimensions getDefaultDimensions(Pose pose) {
        float h = pictureHeight();
        // (at most 1.8: the game's corridors are one tile = 2 blocks wide, and a beast as wide as its picture stuck in
        // their walls; the picture is drawn at its full size all the same)
        // Preserve the original footprint (and therefore reach) in the final passage.
        float w = dinah() && pictureWidth() == 1.8F ? 1.8F : SpriteScale.bodyWidth(pictureWidth());
        return EntityDimensions.scalable(w, h).withEyeHeight(h * 0.85F);
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> accessor) {
        if (PICTURE_W.equals(accessor) || PICTURE_H.equals(accessor)) this.refreshDimensions();
        super.onSyncedDataUpdated(accessor);
    }

    /** BS2's enemies stand where the map puts them: they never despawn. */
    @Override
    public boolean removeWhenFarAway(double distSqr) {
        return false;
    }

    @Override
    protected void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        output.putInt("EnemyId", enemyId());
        output.putInt("EnemyMp", mp);
        if (!buffs.isEmpty()) output.store("EnemyBuffs", EnemyStatus.Buff.CODEC.listOf(), savedBuffs());
        if (bossPhase > 0) output.putInt("BossPhase", bossPhase);
        if (actionTurn > 1) output.putInt("DinahTurn", actionTurn);
        if (!afflictions.ids().isEmpty()) output.store("EnemyEffects", EnemyAfflictions.Saved.CODEC, spellStates());
        output.putString("Battler", battler());
        output.putInt("BattlerHue", hue());
        output.putFloat("PictureW", pictureWidth());
        output.putFloat("PictureH", pictureHeight());
        output.putBoolean("Boss", isBoss());
        output.putInt("Party", party);
    }

    @Override
    protected void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        this.entityData.set(BATTLER, input.getStringOr("Battler", ""));
        this.entityData.set(HUE, input.getIntOr("BattlerHue", 0));
        this.entityData.set(PICTURE_W, input.getFloatOr("PictureW", pictureWidth()));
        this.entityData.set(PICTURE_H, input.getFloatOr("PictureH", pictureHeight()));
        this.entityData.set(BOSS, input.getBooleanOr("Boss", false));
        party = Math.max(1, input.getIntOr("Party", 1));
        int id = input.getIntOr("EnemyId", 0);
        var enemy = Bs2Game.enemy(id);
        mp = Math.max(0, input.getIntOr("EnemyMp", enemy == null ? 0 : enemy.mmp()));
        setEnemy(id, false);
        bossPhase = Math.max(0, input.getIntOr("BossPhase", 0));
        actionTurn = Math.max(1, input.getIntOr("DinahTurn", 1));
        restoreBuffs(input.read("EnemyBuffs", EnemyStatus.Buff.CODEC.listOf()).orElse(List.of()));
        afflictions.restore(input.read("EnemyEffects", EnemyAfflictions.Saved.CODEC).orElse(EnemyAfflictions.Saved.EMPTY),
                level().getGameTime(), Bs2Game::state);
    }
}
