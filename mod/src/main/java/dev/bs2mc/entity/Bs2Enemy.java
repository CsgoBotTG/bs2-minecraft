package dev.bs2mc.entity;

import dev.bs2mc.combat.Groggy;
import dev.bs2mc.combat.Moves;
import dev.bs2mc.combat.PlayerCombat;
import dev.bs2mc.combat.TelegraphData;
import dev.bs2mc.data.Bs2Game;
import dev.bs2mc.data.EnemyData;
import dev.bs2mc.data.GameFiles;
import dev.bs2mc.data.Pictures;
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
    /** The VR mod builds 1 tile = 1.5 m; this mod 1 tile = 2 blocks. */
    public static final float BLOCKS_PER_METER = 2.0F / 1.5F;
    /**
     * Until the combat port (CLAUDE.md §9.6-9.7, own HP bar and damage numbers) the game's numbers become
     * Minecraft's at this rate: the Headless Hollow's 180 HP are 18 Minecraft health (9 hearts).
     */
    public static final double STAT_SCALE = 0.1;

    private static final EntityDataAccessor<Integer> ENEMY_ID = SynchedEntityData.defineId(Bs2Enemy.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<String> BATTLER = SynchedEntityData.defineId(Bs2Enemy.class, EntityDataSerializers.STRING);
    private static final EntityDataAccessor<Integer> HUE = SynchedEntityData.defineId(Bs2Enemy.class, EntityDataSerializers.INT);
    /** The picture's size in the world, in blocks. */
    private static final EntityDataAccessor<Float> PICTURE_W = SynchedEntityData.defineId(Bs2Enemy.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> PICTURE_H = SynchedEntityData.defineId(Bs2Enemy.class, EntityDataSerializers.FLOAT);
    /** The fight's phase ({@link Phase#ordinal()}), which clients show: the wind-up leans in, a stagger reels. */
    private static final EntityDataAccessor<Byte> PHASE = SynchedEntityData.defineId(Bs2Enemy.class, EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Boolean> BOSS = SynchedEntityData.defineId(Bs2Enemy.class, EntityDataSerializers.BOOLEAN);
    /**
     * The area of the blow being wound up, for clients to draw on the floor ({@link TelegraphData#NONE} when none).
     */
    private static final EntityDataAccessor<TelegraphData> TELEGRAPH = SynchedEntityData.defineId(Bs2Enemy.class, TelegraphData.SERIALIZER);
    /** What is left of the groggy gauge, 0-1 (in steps of 1/62, for the bar); -1 when it has none. */
    private static final EntityDataAccessor<Float> GROGGY = SynchedEntityData.defineId(Bs2Enemy.class, EntityDataSerializers.FLOAT);
    /** A boss fight's arena (the fog round it): its middle and radius in blocks; radius 0 when there is none. */
    private static final EntityDataAccessor<Float> ARENA_X = SynchedEntityData.defineId(Bs2Enemy.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> ARENA_Y = SynchedEntityData.defineId(Bs2Enemy.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> ARENA_Z = SynchedEntityData.defineId(Bs2Enemy.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> ARENA_R = SynchedEntityData.defineId(Bs2Enemy.class, EntityDataSerializers.FLOAT);

    /**
     * The VR mod's enemy states (combat/enemies.js): closing in, winding up a blow (its area on the floor), getting
     * its breath back, staggered by a Break (open to the big attack), guarding (blows do 30%).
     */
    public enum Phase { CHASE, WINDUP, RECOVER, STAGGER, GUARD }

    /** VR: a Break leaves it staggered this long (s). */
    public static final double STAGGER_TIME = 2.2;
    /** VR (BREAK_WINDOW): a wind-up can be broken in its first 1.5 s, a boss's in its first 0.8 s. */
    public static final double BREAK_WINDOW = 1.5, BREAK_WINDOW_BOSS = 0.8;
    /** Blows on a guarding enemy do this much (VR damage.js). */
    public static final float GUARDED_MULT = 0.3F;
    /** A charged swing: Minecraft's attack indicator at least this full. */
    public static final float STRONG_SWING = 0.9F;

    // the fight, on the server (EnemyCombatGoal runs it)
    double timer, timer0, cooldown, aim, windupAge;
    long windupStart, windupEnd;
    int comboStep, comboLen;
    dev.bs2mc.data.SkillData skill;
    Moves.Style style;
    Moves.Plan plan;
    dev.bs2mc.combat.AttackZone zone;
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
    /** The fight starts when a player it fights comes this close (blocks). */
    public static final double ARENA_START = 12.0;
    /** The players inside the fog (server). */
    private final java.util.Set<java.util.UUID> inArena = new java.util.HashSet<>();
    private int arenaEmpty;

    /** A number that flies up from the enemy when it takes damage (client side; BS2's units: Minecraft health / 0.1). */
    public record DamagePopup(int amount, int tick, boolean big) {}

    /** Client side: the health it had last tick and the damage numbers now in the air (the newest last). */
    private float lastHealth = -1;
    private final java.util.ArrayDeque<DamagePopup> popups = new java.util.ArrayDeque<>();
    /** How long a damage number stays up (ticks). */
    public static final int POPUP_TICKS = 22;
    /** Set in registerGoals, which Mob's constructor calls (so: no initializer here, it would run after and wipe it). */
    private EnemyCombatGoal combat;

    public Bs2Enemy(EntityType<? extends Bs2Enemy> type, Level level) {
        super(type, level);
    }

    /** Defaults before {@link #setEnemy}: a man-sized monster. */
    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, 20.0)
                .add(Attributes.ATTACK_DAMAGE, 3.0)
                .add(Attributes.MOVEMENT_SPEED, 0.23)
                .add(Attributes.FOLLOW_RANGE, 24.0);
    }

    /** AI: goals with priorities (lower runs first). Close in on the nearest player and fight; wander otherwise. */
    @Override
    protected void registerGoals() {
        this.goalSelector.addGoal(0, new FloatGoal(this));
        combat = new EnemyCombatGoal(this);
        this.goalSelector.addGoal(2, combat);
        this.goalSelector.addGoal(7, new WaterAvoidingRandomStrollGoal(this, 0.8));
        this.goalSelector.addGoal(8, new LookAtPlayerGoal(this, Player.class, 8.0F));
        this.goalSelector.addGoal(8, new RandomLookAroundGoal(this));
        this.targetSelector.addGoal(1, new HurtByTargetGoal(this));
        this.targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, true));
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
        builder.define(BOSS, false);
        builder.define(TELEGRAPH, TelegraphData.NONE);
        builder.define(GROGGY, -1.0F);
        builder.define(ARENA_X, 0.0F);
        builder.define(ARENA_Y, 0.0F);
        builder.define(ARENA_Z, 0.0F);
        builder.define(ARENA_R, 0.0F);
    }

    /**
     * Server side: become enemy {@code id} of the game's database - its name, picture, size and (scaled) stats.
     *
     * @param heal set health to the new maximum (false when loading a saved enemy, which keeps its wounds)
     * @return false when the game is not available or has no such enemy (the id is kept anyway)
     */
    public boolean setEnemy(int id, boolean heal) {
        this.entityData.set(ENEMY_ID, id);
        EnemyData e = Bs2Game.enemy(id);
        if (e == null) return false;
        if (!e.name().isEmpty()) this.setCustomName(Component.literal(e.name()));
        this.entityData.set(BATTLER, e.battlerName());
        this.entityData.set(HUE, e.battlerHue());
        float[] size = billboardSize(e.battlerName());
        this.entityData.set(PICTURE_W, size[0]);
        this.entityData.set(PICTURE_H, size[1]);
        this.getAttribute(Attributes.MAX_HEALTH).setBaseValue(Math.max(1.0, e.mhp() * STAT_SCALE));
        this.getAttribute(Attributes.ATTACK_DAMAGE).setBaseValue(e.atk() * STAT_SCALE);
        this.getAttribute(Attributes.ARMOR).setBaseValue(Math.min(30.0, e.def() * STAT_SCALE));
        this.getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(moveSpeed(e.agi()));
        if (heal) this.setHealth(this.getMaxHealth());
        this.refreshDimensions();
        return true;
    }

    /**
     * The VR mod's walking speed, clamp(1.25 + AGI / 70, 1.3, 3.4) m/s, as Minecraft's movement attribute. A mob walks
     * about 44 × attribute² blocks a second (ground friction eats the rest), so attribute = √(blocks per second / 44).
     */
    static double moveSpeed(int agi) {
        double mps = Mth.clamp(1.25 + agi / 70.0, 1.3, 3.4);
        return Math.sqrt(mps * BLOCKS_PER_METER / 44.0);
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

    void setPhase(Phase p) {
        if (phase() == Phase.STAGGER && p != Phase.STAGGER) groggyRefill();     // up again: the gauge is full
        this.entityData.set(PHASE, (byte) p.ordinal());
        if (p != Phase.WINDUP && !telegraph().none()) this.entityData.set(TELEGRAPH, TelegraphData.NONE);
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
        this.entityData.set(BOSS, boss);
        if (!boss && bossEvent != null) bossEvent.removeAllPlayers();
    }

    /** The enemy's eight parameters (mhp mmp atk def mat mdf agi luk): from the game, else made up from its attributes. */
    public int[] params() {
        EnemyData e = Bs2Game.enemy(enemyId());
        if (e != null) return e.params().clone();
        int atk = (int) Math.round(this.getAttributeValue(Attributes.ATTACK_DAMAGE) / STAT_SCALE);
        int def = (int) Math.round(this.getAttributeValue(Attributes.ARMOR) / STAT_SCALE);
        return new int[] {(int) Math.round(this.getMaxHealth() / STAT_SCALE), 0, atk, def, atk, def, 50, 0};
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
        if (this.level() instanceof ServerLevel level && combat != null) {
            this.setTarget(target);
            combat.begin(level, target, skill);
        }
    }

    /** A bonfire's rest (EnemyRoster): healed, the fight forgotten, back where it was placed. */
    public void backHome(Vec3 home, float yaw) {
        if (arenaRadius() > 0) {
            this.entityData.set(ARENA_R, 0.0F);
            inArena.clear();
        }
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

    /** A placed field enemy falls: its roster remembers, so a bonfire's rest can bring it back. */
    @Override
    public void die(DamageSource source) {
        super.die(source);
        if (this.level() instanceof ServerLevel level && arenaRadius() > 0) {
            for (java.util.UUID id : inArena) {
                if (level.getPlayerByUUID(id) instanceof ServerPlayer p) p.sendSystemMessage(Component.translatable("message.bs2mc.arena_won"), true);
            }
            Vec3 c = arenaCenter();
            level.playSound(null, c.x, c.y, c.z, SoundEvents.BEACON_DEACTIVATE, SoundSource.HOSTILE, 1.0F, 0.7F);
            this.entityData.set(ARENA_R, 0.0F);
            inArena.clear();
        }
        if (this.level() instanceof ServerLevel level) {
            EnemyRoster roster = EnemyRoster.get(level);
            if (roster.has(this.getUUID())) roster.died(this.getUUID());
        }
    }

    /** Can a Break stagger it at all? (Its rate of state 8 is above 0.) */
    public boolean breakable() {
        EnemyData e = Bs2Game.enemy(enemyId());
        return e == null || e.breakRate() > 0;
    }

    /** Is it open to a Break now: guarding, or early in a wind-up? */
    public boolean breakOpen() {
        Phase p = phase();
        if (!breakable()) return false;
        return p == Phase.GUARD || (p == Phase.WINDUP && windupAge <= (isBoss() ? BREAK_WINDOW_BOSS : BREAK_WINDOW));
    }

    /** Break (BS2's command): the blow it winds up is lost, and it stands open for {@link #STAGGER_TIME}. */
    public void breakEnemy() {
        setPhase(Phase.STAGGER);
        timer = STAGGER_TIME;
        comboStep = 0;
        plan = null;
        zone = null;
        this.getNavigation().stop();
        if (this.level() instanceof ServerLevel level) {
            level.playSound(null, getX(), getY(), getZ(), SoundEvents.ANVIL_LAND, SoundSource.HOSTILE, 0.8F, 0.5F);
            level.sendParticles(ParticleTypes.CRIT, getX(), getY() + getBbHeight() * 0.6, getZ(), 24, getBbWidth() * 0.4, getBbHeight() * 0.3, getBbWidth() * 0.4, 0.3);
        }
    }

    /**
     * A blow on it (combat/damage.js playerHitEnemy): the perfect guard's power; a charged swing early in a wind-up or on
     * a guard breaks it; a charged swing on a staggered one is the big attack (×2, and it gets up); a guard takes 70%
     * off; one that has not noticed the player yet takes a backstab (×2).
     */
    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float damage) {
        Player attacker = null;
        double grogMult = 0;
        if (source.getEntity() instanceof Player p && source.getDirectEntity() == p) {
            long now = level.getGameTime();
            attacker = p;
            float strength = PlayerCombat.swingStrength(p, now);
            float power = PlayerCombat.damageMult(p, now);
            damage *= power * (float) dev.bs2mc.combat.PlayerStates.paramRate(p, 2);   // a state on the player: ATK ×
            // how hard it hit, for the groggy gauge: Minecraft's own scale of a half-charged swing, and the rest as for damage
            grogMult = power * (0.2 + 0.8 * strength * strength);
            boolean strong = strength >= STRONG_SWING;
            Phase ph = phase();
            if (ph == Phase.STAGGER) {
                if (strong) {
                    damage *= 2;
                    bigAttack(level);
                }
            } else if (this.getTarget() == null) {
                damage *= 2;                                  // a backstab
                grogMult *= 2;
            } else if (ph == Phase.GUARD) {
                damage *= GUARDED_MULT;
                grogMult *= GUARDED_MULT;
                if (strong && breakOpen()) breakEnemy();
            } else if (strong && breakOpen()) {
                breakEnemy();
            }
        }
        boolean hurt = super.hurtServer(level, source, damage);
        if (hurt && attacker != null && this.isAlive()) groggyHit(level, playerAttack(), 0, grogMult);
        return hurt;
    }

    /** The player's ATK for the groggy gauge (until players have their own stats: the reference hero and weapon). */
    static int playerAttack() {
        return Bs2Game.heroParams(Bs2Game.REFERENCE_LEVEL)[2] + Groggy.REFERENCE_WEAPON_ATK;
    }

    // ---- the groggy gauge ----------------------------------------------------------------------------------------

    /** Its size in game units; 0 when it is never stunned. Worked out again when it becomes another enemy. */
    public double groggyMax() {
        int id = enemyId();
        if (grogOf != id) {
            EnemyData e = Bs2Game.enemy(id);
            double frac = grogMax > 0 ? Mth.clamp(grog / grogMax, 0, 1) : 1;
            grogMax = Groggy.max(params(), e != null ? e.stunRate() : 1.0);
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
        grog = Math.max(0, grog - g);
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

    /** Each server tick: an emptied gauge breaks it; otherwise the gauge fills again once the blows stop. */
    private void tickGroggy(ServerLevel level) {
        double max = groggyMax();
        if (max <= 0) return;
        if (grogDown) {
            if (phase() == Phase.STAGGER || this.deathTime > 0) return;
            grogDown = false;
            breakEnemy();                                     // the gauge's Break: whatever its Break rate
            return;
        }
        if (phase() == Phase.STAGGER || grog >= max || level.getGameTime() - grogT < Groggy.DELAY * 20) return;
        grog = Math.min(max, grog + Groggy.regen(max, 0.05));
        syncGroggy();
    }

    private void syncGroggy() {
        float v = grogMax > 0 ? Math.round(grog / grogMax * 62) / 62.0F : -1.0F;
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

    @Override
    public void tick() {
        super.tick();
        if (this.level().isClientSide()) {
            float hp = this.getHealth();
            if (lastHealth >= 0 && hp < lastHealth - 1e-3) {
                int amount = Math.max(1, Math.round((lastHealth - hp) / (float) STAT_SCALE));
                popups.addLast(new DamagePopup(amount, this.tickCount, phase() == Phase.RECOVER && lastPhase == Phase.STAGGER));
                while (popups.size() > 6) popups.removeFirst();
            }
            lastHealth = hp;
            lastPhase = phase();
            while (!popups.isEmpty() && this.tickCount - popups.peekFirst().tick() > POPUP_TICKS) popups.removeFirst();
        }
    }

    private Phase lastPhase = Phase.CHASE;

    /** Client side: the damage numbers in the air, oldest first. */
    public java.util.Collection<DamagePopup> popups() {
        return popups;
    }

    // ---- the boss arena -----------------------------------------------------------------------------------------

    /** The arena's radius (0: none), middle (x, floor y, z) - client and server. */
    public float arenaRadius() { return this.entityData.get(ARENA_R); }
    public Vec3 arenaCenter() { return new Vec3(this.entityData.get(ARENA_X), this.entityData.get(ARENA_Y), this.entityData.get(ARENA_Z)); }

    /** A player in the fight: alive, playing (not watching, not building in creative). */
    static boolean fighter(Player p) {
        return p.isAlive() && !p.isSpectator() && !p.isCreative();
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
        inArena.clear();
        arenaEmpty = 0;
        for (ServerPlayer p : level.players()) {
            if (!fighter(p) || Math.hypot(p.getX() - center.x, p.getZ() - center.z) >= radius) continue;
            inArena.add(p.getUUID());
            p.sendSystemMessage(Component.translatable("message.bs2mc.arena_closed"), true);
        }
        level.playSound(null, center.x, center.y, center.z, SoundEvents.ELDER_GUARDIAN_CURSE, SoundSource.HOSTILE, 0.6F, 0.5F);
    }

    /** The fog lifts. {@code lost}: everyone inside fell - the boss goes home healed and forgets the fight. */
    public void endArena(ServerLevel level, boolean lost) {
        if (arenaRadius() <= 0) return;
        this.entityData.set(ARENA_R, 0.0F);
        inArena.clear();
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

    /** Each server tick of a boss: start the fight, keep the ones inside in, end it when no one is left inside. */
    private void tickArena(ServerLevel level) {
        float r = arenaRadius();
        if (r <= 0) {
            if (this.getTarget() instanceof Player p && fighter(p) && this.distanceTo(p) < ARENA_START) startArena(level, this.position());
            return;
        }
        Vec3 c = arenaCenter();
        for (ServerPlayer p : level.players()) {
            java.util.UUID id = p.getUUID();
            if (!fighter(p) || p.level() != level) { inArena.remove(id); continue; }
            double dx = p.getX() - c.x, dz = p.getZ() - c.z, d = Math.hypot(dx, dz);
            if (d < r - 0.6) {
                if (inArena.add(id)) p.sendSystemMessage(Component.translatable("message.bs2mc.arena_closed"), true);
            } else if (inArena.contains(id)) {
                // walking into the fog: it does not let them through
                double k = (r - 1.0) / Math.max(d, 1e-3);
                p.teleportTo(c.x + dx * k, p.getY(), c.z + dz * k);
                p.setDeltaMovement(Vec3.ZERO);
                level.sendParticles(ParticleTypes.CLOUD, c.x + dx / d * r, p.getY() + 1, c.z + dz / d * r, 8, 0.3, 0.6, 0.3, 0.01);
                if (this.tickCount % 10 == 0) level.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.SOUL_ESCAPE.value(), SoundSource.HOSTILE, 0.8F, 0.6F);
            }
        }
        // (gone from the level - logged out, moved away: no longer inside)
        inArena.removeIf(id -> !(level.getPlayerByUUID(id) instanceof ServerPlayer p) || !fighter(p));
        // the boss keeps to its arena as well
        double bx = this.getX() - c.x, bz = this.getZ() - c.z, bd = Math.hypot(bx, bz);
        if (bd > r - 1.5) {
            double k = (r - 2.0) / bd;
            this.getNavigation().stop();
            this.teleportTo(c.x + bx * k, this.getY(), c.z + bz * k);
        }
        // no one left inside (fallen, or gone another way): the fight is lost
        if (inArena.isEmpty()) {
            if (++arenaEmpty > 40) endArena(level, true);
        } else arenaEmpty = 0;
    }

    @Override
    protected void customServerAiStep(ServerLevel level) {
        super.customServerAiStep(level);
        tickGroggy(level);
        if (!isBoss()) return;
        tickArena(level);
        if (bossEvent == null) {
            bossEvent = new ServerBossEvent(this.getUUID(), this.getDisplayName(), BossEvent.BossBarColor.RED, BossEvent.BossBarOverlay.PROGRESS);
        }
        bossEvent.setProgress(this.getHealth() / this.getMaxHealth());
        if (this.tickCount % 10 == 0) {
            // the bar shows to the party close by (the VR mod's boss fight: everyone in it)
            for (ServerPlayer p : level.players()) {
                boolean near = p.isAlive() && p.distanceToSqr(this) < 32 * 32;
                if (near) bossEvent.addPlayer(p); else bossEvent.removePlayer(p);
            }
        }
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
        float w = Mth.clamp(pictureWidth() * 0.56F, 0.6F, 3.0F);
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
        output.putString("Battler", battler());
        output.putInt("BattlerHue", hue());
        output.putFloat("PictureW", pictureWidth());
        output.putFloat("PictureH", pictureHeight());
        output.putBoolean("Boss", isBoss());
    }

    @Override
    protected void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        this.entityData.set(BATTLER, input.getStringOr("Battler", ""));
        this.entityData.set(HUE, input.getIntOr("BattlerHue", 0));
        this.entityData.set(PICTURE_W, input.getFloatOr("PictureW", pictureWidth()));
        this.entityData.set(PICTURE_H, input.getFloatOr("PictureH", pictureHeight()));
        this.entityData.set(BOSS, input.getBooleanOr("Boss", false));
        int id = input.getIntOr("EnemyId", 0);
        if (!setEnemy(id, false)) this.entityData.set(ENEMY_ID, id);   // no game here: keep what was saved
    }
}
