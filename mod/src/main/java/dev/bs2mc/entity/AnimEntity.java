package dev.bs2mc.entity;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

/**
 * One of the game's animations (Show Animation 212, Data/Animations: Cheshire's mist, the beast out of the mirror...)
 * playing at a spot in the world. The server only places it and takes it away when it is over; each client draws its
 * frames from its own copy of the game ({@link dev.bs2mc.client.AnimRenderer}). Not saved.
 */
public class AnimEntity extends Entity {
    private static final net.minecraft.core.particles.DustParticleOptions HEAL = new net.minecraft.core.particles.DustParticleOptions(0x71FFBD, 0.48F);
    private static final net.minecraft.core.particles.DustParticleOptions POISON = new net.minecraft.core.particles.DustParticleOptions(0xB971D7, 0.79F);
    private static final EntityDataAccessor<Integer> ANIM = SynchedEntityData.defineId(AnimEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Float> SIZE = SynchedEntityData.defineId(AnimEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Integer> TARGET = SynchedEntityData.defineId(AnimEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> POSITION = SynchedEntityData.defineId(AnimEntity.class, EntityDataSerializers.INT);

    // Sixtieths of a second per frame. One game tick is three sixtieths.
    public static final int NORMAL_RATE = 4, BLADE_RATE = 2;
    private static final EntityDataAccessor<Integer> RATE = SynchedEntityData.defineId(AnimEntity.class, EntityDataSerializers.INT);

    /** Lifetime in server ticks. */
    public int life = 40;

    public AnimEntity(EntityType<? extends AnimEntity> type, Level level) {
        super(type, level);
        this.noPhysics = true;
        this.setNoGravity(true);
        this.setInvulnerable(true);
    }

    /** Negative identifiers are local effects, outside the game's animation table. */
    public static final int BLOCK = -1, PARRY = -2, STRIKE = -3, CLASH_TICKS = 7;

    public static void clash(ServerLevel level, Entity defender, Vec3 from, boolean perfect) {
        Vec3 toward = from.subtract(defender.position()).multiply(1, 0, 1);
        if (toward.lengthSqr() < 1E-6) toward = defender.getLookAngle();
        var effect = new AnimEntity(dev.bs2mc.Bs2Mc.ANIM.get(), level);
        effect.set(perfect ? PARRY : BLOCK, perfect ? 0.43F : 0.30F, CLASH_TICKS, NORMAL_RATE);
        // Keep sparks at the point of contact even if the hero or the attacker moves away.
        effect.setPos(defender.getEyePosition().add(toward.normalize().scale(1.05)).add(0, -0.32, 0));
        level.addFreshEntity(effect);
    }

    /** Basic blade contact, separate from a weapon art or the troop's own 337. */
    static void strike(ServerLevel level, Bs2Enemy target, float size, boolean guarded) {
        var effect = new AnimEntity(dev.bs2mc.Bs2Mc.ANIM.get(), level);
        effect.set(guarded ? BLOCK : STRIKE, size, CLASH_TICKS, NORMAL_RATE);
        effect.follow(target, 1);
        level.addFreshEntity(effect);
    }

    public boolean clash() { return animation() == BLOCK || animation() == PARRY || animation() == STRIKE; }

    public void set(int animationId, float size, int life, int rate) {
        entityData.set(ANIM, animationId);
        entityData.set(SIZE, size);
        entityData.set(RATE, rate);
        this.life = life;
    }

    public void follow(Entity target, int position) {
        entityData.set(TARGET, target.getId());
        entityData.set(POSITION, position);
        anchor(target);
    }

    private void anchor(Entity target) {
        if (level().isClientSide() && firstPerson.test(target))
            setPos(target.getEyePosition().add(target.getViewVector(1.0F).scale(1.7)).add(0, -0.33, 0));
        else setPos(target.getX(), target.getY() + offset(target), target.getZ());
    }

    public double offset(Entity target) {
        double height = target instanceof Bs2Enemy e && e.pictureHeight() > 0 ? e.pictureHeight() : target.getBbHeight();
        return switch (entityData.get(POSITION)) {
            case 0 -> height;
            case 2 -> 0;
            default -> height / 2;
        };
    }

    public int rate() { return entityData.get(RATE); }
    public float frameTime(float partialTick) { return (tickCount + partialTick) * 3 / rate(); }
    public int frame(float partialTick) { return (int) frameTime(partialTick); }
    public int targetId() { return entityData.get(TARGET); }
    public int animation() { return entityData.get(ANIM); }
    public float size() { return entityData.get(SIZE); }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder b) {
        b.define(ANIM, 0).define(SIZE, 1.0F).define(TARGET, -1).define(POSITION, 1).define(RATE, NORMAL_RATE);
    }

    /** Can this client draw the animation's pictures (set by the client: false when its sheets are not in the game or the RTP)? */
    public static java.util.function.Predicate<AnimEntity> drawn = effect -> true;
    public static java.util.function.Predicate<Entity> firstPerson = target -> false;

    @Override
    public void tick() {
        super.tick();
        // Follow locally on each viewer: the network update interval exceeds many animations' lifetimes.
        if (targetId() != -1) {
            Entity target = level().getEntity(targetId());
            if (target != null && !target.isRemoved()) anchor(target);
            else {
                if (!level().isClientSide()) discard();
                return;
            }
        }
        if (!level().isClientSide()) {
            if (tickCount > life + 2) discard();
        } else if (!clash() && tickCount % 2 == 0 && !drawn.test(this)) {
            // Keep the centre of the first-person view clear if the RTP sheet is missing.
            if (targetId() != -1) {
                if (animation() == 218) {
                    if (tickCount == 2) level().addParticle(ParticleTypes.SWEEP_ATTACK, getX(), getY(), getZ(), 0, 0, 0);
                    return;
                }
                boolean heal = animation() == 37;
                boolean poison = animation() == 299;
                double radius = size() * (heal ? 1.15 : poison ? 0.85 : 0.62);
                for (int i = 0; i < 2; i++) {
                    double angle = tickCount * 0.24 + i * Math.PI;
                    double dx = Math.cos(angle) * radius, dz = Math.sin(angle) * radius;
                    level().addParticle(heal ? HEAL : poison ? POISON : ParticleTypes.ENCHANTED_HIT,
                            getX() + dx, getY() + size() * (tickCount % 16 / 12.0 - 0.5), getZ() + dz,
                            -dx * 0.08, 0.05, -dz * 0.08);
                }
                return;
            }
            // Unattached map effects keep their original mist.
            var r = level().getRandom();
            for (int i = 0; i < 3; i++)
                level().addParticle(ParticleTypes.CLOUD, getX() + r.nextGaussian() * 0.8 * size(),
                        getY() + r.nextGaussian() * 0.6 * size(), getZ() + r.nextGaussian() * 0.8 * size(), 0.0, 0.01, 0.0);
        }
    }

    @Override
    public boolean isPickable() { return false; }

    @Override
    public boolean isPushable() { return false; }

    @Override
    public boolean shouldBeSaved() { return false; }

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float damage) { return false; }

    @Override
    protected void readAdditionalSaveData(ValueInput input) {}

    @Override
    protected void addAdditionalSaveData(ValueOutput output) {}
}
