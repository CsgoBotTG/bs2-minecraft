package dev.bs2mc.combat;

import dev.bs2mc.item.KnightSwordItem;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

/**
 * A player's side of the fight, kept on the server (the VR mod's player.js / combat/attacks.js):
 * <ul>
 *   <li><b>Guard</b> - hold use (right button) with the knight sword: a blow from in front does half (×0.5).</li>
 *   <li><b>Perfect guard</b> - the guard went up at most {@link #PERFECT_TICKS} before the blow: no damage at all,
 *       20% of max health back and blows ×1.5 for {@link #POWER_TICKS}.</li>
 *   <li><b>Evade</b> - the dodge key: {@link #IFRAME_TICKS} of invincibility (i-frames) against everything but sure
 *       hits, then {@link #EVADE_COOLDOWN} before the next.</li>
 * </ul>
 * Kept per player object (a respawned player is a new object and starts clean); times are the level's game time in ticks.
 */
public final class PlayerCombat {
    /** VR: guard up within 0.25 s of the blow. */
    public static final int PERFECT_TICKS = 5;
    /** VR: the perfect guard's reward, power ×1.5 for 5 s. */
    public static final int POWER_TICKS = 100;
    public static final float POWER_MULT = 1.5F;
    public static final float PERFECT_HEAL = 0.2F;
    public static final float GUARD_MULT = 0.5F;
    /** VR: i-frames 0.35 s, the next dodge 0.75 s after the last. */
    public static final int IFRAME_TICKS = 7;
    public static final int EVADE_COOLDOWN = 15;
    /** A guard holds blows from within this angle of where the player looks (each side, degrees). */
    public static final double GUARD_ARC = 100;

    /** What became of a blow. */
    public enum Outcome { EVADED, PERFECT, GUARDED, HIT }

    private static final class State {
        long guardStart = Long.MIN_VALUE;
        long iframesUntil = Long.MIN_VALUE;
        long evadeReady = Long.MIN_VALUE;
        long powerUntil = Long.MIN_VALUE;
        long swingTick = Long.MIN_VALUE;
        float swingStrength = 1.0F;
    }

    private static final Map<Player, State> STATES = new WeakHashMap<>();

    private PlayerCombat() {}

    private static synchronized State state(Player p) {
        return STATES.computeIfAbsent(p, k -> new State());
    }

    /** The guard went up now (the knight sword's use began). */
    public static void startGuard(Player p, long now) {
        state(p).guardStart = now;
    }

    /** Is the player holding a guard up? */
    public static boolean guarding(Player p) {
        return p.isUsingItem() && p.getUseItem().getItem() instanceof KnightSwordItem;
    }

    /** Dodge now, if it is ready: i-frames begin. Returns false while it cools down. */
    public static boolean evade(Player p, long now) {
        State s = state(p);
        if (now < s.evadeReady) return false;
        s.iframesUntil = now + IFRAME_TICKS;
        s.evadeReady = now + EVADE_COOLDOWN;
        return true;
    }

    public static boolean invincible(Player p, long now) {
        return now < state(p).iframesUntil;
    }

    /** ×1.5 while the perfect guard's reward lasts, else 1. */
    public static float damageMult(Player p, long now) {
        return now < state(p).powerUntil ? POWER_MULT : 1.0F;
    }

    /** A swing began (before Minecraft resets the attack's charge): how charged it was, 0-1. */
    public static void recordSwing(Player p, long now, float strength) {
        State s = state(p);
        s.swingTick = now;
        s.swingStrength = strength;
    }

    /** How charged the player's blow of this tick was (1 when unknown: a blow not from a swing). */
    public static float swingStrength(Player p, long now) {
        State s = state(p);
        return s.swingTick == now ? s.swingStrength : 1.0F;
    }

    /** Does the player face {@code from} closely enough for a guard to take its blow? */
    static boolean facing(Player p, Vec3 from) {
        Vec3 look = p.getLookAngle();
        double dx = from.x - p.getX(), dz = from.z - p.getZ();
        double len = Math.hypot(dx, dz), ll = Math.hypot(look.x, look.z);
        if (len < 1e-4 || ll < 1e-4) return true;
        double cos = (dx * look.x + dz * look.z) / (len * ll);
        return cos >= Math.cos(Math.toRadians(GUARD_ARC));
    }

    /**
     * A blow from {@code attacker} reaches {@code p}: dodge, guard or take {@code damage} (Minecraft health).
     *
     * @param blockable a plain guard holds it (heavy blows and spells on the floor are not; a perfect guard holds those
     *                  too - VR damage.js parryable)
     * @param certain   a sure hit: i-frames do not help
     */
    public static Outcome takeBlow(ServerLevel level, Player p, LivingEntity attacker, float damage, boolean blockable, boolean certain) {
        long now = level.getGameTime();
        State s = state(p);
        if (!certain && now < s.iframesUntil) {
            level.sendParticles(ParticleTypes.CLOUD, p.getX(), p.getY() + 0.3, p.getZ(), 6, 0.3, 0.1, 0.3, 0.02);
            return Outcome.EVADED;
        }
        if (guarding(p) && facing(p, attacker.position())) {
            if (now - s.guardStart <= PERFECT_TICKS) {
                p.heal(p.getMaxHealth() * PERFECT_HEAL);
                s.powerUntil = now + POWER_TICKS;
                level.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.ANVIL_LAND, SoundSource.PLAYERS, 0.6F, 1.8F);
                level.sendParticles(ParticleTypes.ENCHANTED_HIT, p.getX(), p.getY() + 1.2, p.getZ(), 16, 0.4, 0.4, 0.4, 0.2);
                return Outcome.PERFECT;
            }
            if (!blockable) {                          // pink: through a plain guard
                hurt(level, p, attacker, damage);
                return Outcome.HIT;
            }
            level.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.SHIELD_BLOCK, SoundSource.PLAYERS, 1.0F, 0.9F);
            hurt(level, p, attacker, damage * GUARD_MULT);
            return Outcome.GUARDED;
        }
        hurt(level, p, attacker, damage);
        return Outcome.HIT;
    }

    private static void hurt(ServerLevel level, Player p, LivingEntity attacker, float damage) {
        if (damage <= 0) return;
        p.invulnerableTime = 0;                      // blows in a string come faster than Minecraft's 0.5 s of mercy
        p.hurtServer(level, level.damageSources().mobAttack(attacker), damage);
    }
}
