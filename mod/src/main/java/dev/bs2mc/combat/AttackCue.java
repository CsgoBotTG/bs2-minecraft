package dev.bs2mc.combat;

import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/** A positional cue when the enemy commits, including threats behind the camera. */
public final class AttackCue {
    private static final DustParticleOptions SLIP = new DustParticleOptions(0x63DFF5, .76F);

    private static final DustParticleOptions STANCE = new DustParticleOptions(0x72ABFF, .9F);
    private static final DustParticleOptions COLD = new DustParticleOptions(0xDBF2FF, .67F);

    private AttackCue() {}

    /** Cold glints climb both sides of a counter stance. Leave the centre clear for the weapon. */
    public static void stance(ServerLevel level, LivingEntity source, LivingEntity target) {
        Vec3 toward = target.position().subtract(source.position()).multiply(1, 0, 1).normalize();
        double edge = Math.max(.4, source.getBbWidth() * .55);
        double rise = (source.tickCount % 24) / 24.0;
        Vec3 base = source.position().add(toward.scale(edge * .82)).add(0, source.getBbHeight() * (.34 + .4 * rise), 0);
        for (int side = -1; side <= 1; side += 2) {
            Vec3 at = base.add(-toward.z * edge * side, 0, toward.x * edge * side);
            level.sendParticles(STANCE, at.x, at.y, at.z, 2, .04, .08, .04, .01);
            level.sendParticles(COLD, at.x, at.y + .08, at.z, 1, 0, 0, 0, 0);
        }
    }

    /** Only the first announcement of a blow sounds. Turning or resuming dialogue is silent. */
    public static void start(ServerLevel level, LivingEntity source, TelegraphData mark) {
        if (mark.none()) return;
        SoundEvent sound = switch (mark.color()) {
            case TelegraphData.ORANGE -> SoundEvents.ARMOR_EQUIP_CHAIN.value();
            case TelegraphData.PINK -> SoundEvents.BREEZE_INHALE;
            case TelegraphData.PURPLE -> SoundEvents.AMETHYST_BLOCK_CHIME;
            case TelegraphData.CRIMSON -> SoundEvents.RESPAWN_ANCHOR_DEPLETE.value();
            default -> null;
        };
        if (sound != null)
            level.playSound(null, source.getX(), source.getY(), source.getZ(), sound, SoundSource.HOSTILE, .55F, 1.2F);
    }

    /** A near miss during i-frames. Leave the gust where the blow passed, below the player's sight line. */
    static void evaded(ServerLevel level, LivingEntity defender, Vec3 from) {
        Vec3 incoming = from.subtract(defender.position()).multiply(1, 0, 1);
        if (incoming.lengthSqr() < 1E-6) incoming = defender.getLookAngle().multiply(1, 0, 1);
        Vec3 direction = incoming.normalize();
        Vec3 at = defender.position().add(direction.scale(1.35)).add(0, .94, 0);
        // Straddle the incoming line. A shot's own trail would hide a single central puff.
        for (int side = -1; side <= 1; side += 2) {
            double x = at.x - direction.z * .42 * side;
            double z = at.z + direction.x * .42 * side;
            level.sendParticles(ParticleTypes.SMALL_GUST, x, at.y, z, 1, 0, 0, 0, 0);
            level.sendParticles(SLIP, x, at.y, z, 3, .04, .06, .04, .025);
        }
        level.playSound(null, at.x, at.y, at.z, SoundEvents.BREEZE_SLIDE, SoundSource.PLAYERS, .65F, 1.4F);
    }
}
