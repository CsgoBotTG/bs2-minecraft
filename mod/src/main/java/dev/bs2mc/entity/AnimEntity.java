package dev.bs2mc.entity;

import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

/**
 * One of the game's animations (Show Animation 212, Data/Animations: Cheshire's mist, the beast out of the mirror...)
 * playing at a spot in the world. The server only places it and takes it away when it is over; each client draws its
 * frames from its own copy of the game ({@link dev.bs2mc.client.AnimRenderer}). Not saved.
 */
public class AnimEntity extends Entity {
    private static final EntityDataAccessor<Integer> ANIM = SynchedEntityData.defineId(AnimEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Float> SIZE = SynchedEntityData.defineId(AnimEntity.class, EntityDataSerializers.FLOAT);
    /** Ticks it lives (the server's: its frames x 4/3). */
    public int life = 40;

    public AnimEntity(EntityType<? extends AnimEntity> type, Level level) {
        super(type, level);
        this.noPhysics = true;
        this.setNoGravity(true);
        this.setInvulnerable(true);
    }

    public void set(int animationId, float size, int life) {
        entityData.set(ANIM, animationId);
        entityData.set(SIZE, size);
        this.life = life;
    }

    public int animation() { return entityData.get(ANIM); }
    public float size() { return entityData.get(SIZE); }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder b) {
        b.define(ANIM, 0).define(SIZE, 1.0F);
    }

    /** Can this client draw the animation's pictures (set by the client: false when its sheets are not in the game or the RTP)? */
    public static java.util.function.IntPredicate drawn = id -> true;

    @Override
    public void tick() {
        super.tick();
        if (!level().isClientSide()) {
            if (tickCount > life + 2) discard();
        } else if (tickCount % 2 == 0 && !drawn.test(animation())) {
            // (no pictures for it: a soft puff of mist where it plays, so something is seen)
            var r = level().getRandom();
            for (int i = 0; i < 3; i++)
                level().addParticle(net.minecraft.core.particles.ParticleTypes.CLOUD, getX() + r.nextGaussian() * 0.8 * size(),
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
