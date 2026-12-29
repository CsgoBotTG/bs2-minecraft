package dev.bs2mc.combat;

import dev.bs2mc.combat.pressure.GuardTiming;
import dev.bs2mc.combat.progression.ArmorEffects;
import dev.bs2mc.entity.AnimEntity;
import dev.bs2mc.item.KnightSwordItem;
import dev.bs2mc.story.PartyDeath;
import java.util.Map;
import java.util.WeakHashMap;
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

    // stamina (VR combat/common.js), 0-1: what each thing costs and how long before any comes back (s)
    public static final double BLOW_STAMINA = 0.1, CHARGED_STAMINA = 0.2, BLOW_WAIT = 0.7;
    public static final double DODGE_STAMINA = 0.15, DODGE_WAIT = 0.6;
    public static final double GUARD_STAMINA = 0.05, GUARD_WAIT = 1.0;
    public static final double PERFECT_STAMINA = 0.3;
    /** Running in a fight, a second; run out, one walks until {@link #RUN_AGAIN} has come back. */
    public static final double RUN_STAMINA = 0.15, RUN_WAIT = 0.3, RUN_AGAIN = 0.3;
    /** Back a second, after the wait and not while the guard is up. */
    public static final double STAMINA_REGEN = 0.45;
    /** At or below: too little for a dodge or a guard; running it down to here pauses it {@link #EMPTY_WAIT} s. */
    public static final double EMPTY_STAMINA = 0.05, EMPTY_WAIT = 1.5;
    /** A fight: an enemy of the mod is after the player within this many blocks. */
    public static final double FIGHT_RANGE = 24;
    private static final net.minecraft.resources.Identifier WINDED =
            net.minecraft.resources.Identifier.fromNamespaceAndPath("bs2mc", "winded");

    /** What became of a blow. */
    public enum Outcome { EVADED, PERFECT, GUARDED, HIT }

    // Four charges and a dodge can leave .05000000000000007. Use the same threshold
    // for every action and the longer recovery triggered when the bar reaches it.
    public static boolean ready(double stamina) {
        return stamina > EMPTY_STAMINA + 1e-9;
    }

    static float shownStamina(double stamina) {
        // The nearest 2% would advertise a dodge at exactly 5% (rounded up to 6%).
        double value = Math.round(stamina * 50) / 50.0;
        return (float) (ready(stamina) ? value : Math.min(value, EMPTY_STAMINA));
    }

    /** One dodge can pass through several simultaneous or consecutive blows. Signal it just once. */
    static final class Dodge {
        private long start = Long.MIN_VALUE;
        private boolean signalled;

        boolean begin(long now, double stamina) {
            if (now < start + EVADE_COOLDOWN || !ready(stamina)) return false;
            start = now;
            signalled = false;
            return true;
        }

        boolean active(long now) {
            return start <= now && now < start + IFRAME_TICKS;
        }

        boolean firstContact() {
            if (signalled) return false;
            signalled = true;
            return true;
        }
    }

    public static final boolean PARRY_ONCE = Boolean.parseBoolean(System.getProperty("bs2mc.parryOnce", "true"));
    public static final boolean SWING_RESERVE = Boolean.parseBoolean(System.getProperty("bs2mc.swingReserve", "true"));
    public static final boolean GUARD_BUFF = Boolean.parseBoolean(System.getProperty("bs2mc.guardBuff", "true"));
    private static final boolean GUARD_RECOVERY = Boolean.getBoolean("bs2mc.guardRecovery");

    private static final class State {
        int manaTicks;
        final GuardTiming guard = new GuardTiming();
        long guardStart = Long.MIN_VALUE;
        final Dodge dodge = new Dodge();
        long powerUntil = Long.MIN_VALUE;
        final Swing swing = new Swing();
        double stamina = 1.0;
        long staminaWait = Long.MIN_VALUE;
        boolean winded, inFight, loading;
        float sentStamina = -1;
    }

    private static final Map<Player, State> STATES = new WeakHashMap<>();

    private PlayerCombat() {}

    private static synchronized State state(Player p) {
        return STATES.computeIfAbsent(p, k -> new State());
    }

    // Vanilla allows damage again after 60 ticks even if the client is still loading terrain.
    // Wait only on this connection, until its first playable frame, active input or a bounded timeout.
    public static void joining(Player p) { state(p).loading = true; }
    public static void arrived(Player p) { state(p).loading = false; }
    public static boolean loading(Player p) { return state(p).loading; }

    /** The guard went up now (the knight sword's use began). */
    public static void startGuard(Player p, long now) {
        if (PartyDeath.downed(p)) return;
        State s = state(p);
        s.loading = false;
        s.guardStart = now;
        if (GUARD_RECOVERY) s.guard.press(now);
    }

    /** Is the player holding a guard up? */
    public static boolean guarding(Player p) {
        return p.isUsingItem() && p.getUseItem().getItem() instanceof KnightSwordItem && !PartyDeath.downed(p);
    }

    /** Dodge now, if it is ready: i-frames begin. Returns false while it cools down or stamina is out. */
    public static boolean evade(Player p, long now) {
        if (PartyDeath.downed(p)) return false;
        State s = state(p);
        s.loading = false;
        if (!s.dodge.begin(now, s.stamina)) return false;
        useStamina(s, now, DODGE_STAMINA, DODGE_WAIT);
        return true;
    }

    public static boolean invincible(Player p, long now) {
        return state(p).dodge.active(now) && !PartyDeath.downed(p);
    }

    /** ×1.5 while the perfect guard's reward lasts, else 1; ×0.5 more on the last of the stamina (VR). */
    public static float damageMult(Player p, long now) {
        State s = state(p);
        return (now < s.powerUntil ? POWER_MULT : 1.0F) * (s.stamina > BLOW_STAMINA + 1e-9 ? 1.0F : 0.5F);
    }

    /** A swing began (before Minecraft resets the attack's charge): how charged it was, 0-1. It costs stamina. */
    public static void recordSwing(Player p, long now, float strength) {
        if (PartyDeath.downed(p)) return;
        State s = state(p);
        s.loading = false;
        if (s.swing.begin(now, strength, s.stamina, SWING_RESERVE && !PlaytestMode.active(p)))
            useStamina(s, now, strength >= dev.bs2mc.entity.Bs2Enemy.STRONG_SWING ? CHARGED_STAMINA : BLOW_STAMINA, BLOW_WAIT);
    }

    static final class Swing {
        private long tick = Long.MIN_VALUE;
        private boolean landed;
        private float strength;

        /** Return true only for a new payment. Empty clicks never restart the refill delay. */
        boolean begin(long now, float charge, double stamina, boolean reserve) {
            boolean fresh = tick != now;  // one payment per tick, including a sweep
            if (reserve && !ready(stamina)) return false;
            tick = now;
            strength = charge;
            landed = false;
            return fresh;
        }

        /** The last payment may empty the bar. Its sweep belongs to it, a second primary click does not. */
        boolean contact(long now, double stamina, boolean secondary) {
            if (tick != now) return ready(stamina); // direct damage outside an attack event
            if (secondary) return landed;
            if (landed && !ready(stamina)) return false;
            landed = true;
            return true;
        }
    }

    public static boolean swingContact(Player p, long now, boolean secondary) {
        if (PartyDeath.downed(p)) return false;
        if (!SWING_RESERVE || PlaytestMode.active(p)) return true;
        State s = state(p);
        return s.swing.contact(now, s.stamina, secondary);
    }

    /** VR damage.js withGuardBuff: a temporary +2 DEF/MDF buff on incoming formulas only.
     * State traits multiply separately. Start from fresh base stats, never mutate equipment or a prior result. */
    public static int[] defending(Player p, int[] params, long now) {
        int[] out = PlayerStates.withRates(params, p);
        if (GUARD_BUFF && now < state(p).powerUntil) {
            out[3] = guardStat(params[3], PlayerStates.paramRate(p, 3));
            out[5] = guardStat(params[5], PlayerStates.paramRate(p, 5));
        }
        return out;
    }

    static int guardStat(int base, double rate) {
        return Math.max(1, (int) Math.floor(base * rate * (1 + 2 * .25)));
    }

    // ---- stamina ------------------------------------------------------------------------------------------------

    /** The player's stamina, 0-1. */
    public static double stamina(Player p) {
        return state(p).stamina;
    }

    /** Tests and the bonfire: full again. */
    public static void refill(Player p) {
        State s = state(p);
        s.stamina = 1.0;
        s.staminaWait = Long.MIN_VALUE;
        s.winded = false;
    }

    /** VR useStamina: spend {@code n}, none back for {@code wait} s - {@link #EMPTY_WAIT} if this ran it out. */
    private static void useStamina(State s, long now, double n, double wait) {
        double had = s.stamina;
        s.stamina = Math.max(0, had - n);
        if (ready(had) && !ready(s.stamina)) wait = Math.max(wait, EMPTY_WAIT);
        s.staminaWait = Math.max(s.staminaWait, now + Math.round(wait * 20));
    }

    /**
     * Each server tick: running in a fight wears it down (run out: winded, no running until {@link #RUN_AGAIN});
     * after the wait it comes back, not while guarding. The client is told when it shows a change.
     */
    /**
     * An enemy is after {@code p} (within the fight's range, targeting them): no resting at a bonfire then - it would
     * heal in the middle of a fight. Says so on the action bar when true.
     */
    public static boolean hunted(net.minecraft.server.level.ServerPlayer p) {
        if (p.isCreative() || p.isSpectator()) return false;
        boolean h = !p.level().getEntitiesOfClass(dev.bs2mc.entity.Bs2Enemy.class, p.getBoundingBox().inflate(FIGHT_RANGE),
                e -> e.isAlive() && e.getTarget() == p).isEmpty();
        if (h) p.sendSystemMessage(net.minecraft.network.chat.Component.translatable("message.bs2mc.no_rest_fight"), true);
        return h;
    }

    public static void tick(net.minecraft.server.level.ServerPlayer p) {
        long now = p.level().getGameTime();
        State s = state(p);
        if (GUARD_RECOVERY && !guarding(p)) s.guard.release(now);
        if (s.loading && (p.tickCount >= 600 || p.isUsingItem()
                || !p.getLastClientInput().equals(net.minecraft.world.entity.player.Input.EMPTY))) s.loading = false;
        if (now % 10 == 0) {
            s.inFight = !p.isCreative() && !p.isSpectator() && !p.level().getEntitiesOfClass(dev.bs2mc.entity.Bs2Enemy.class,
                    p.getBoundingBox().inflate(FIGHT_RANGE), e -> e.isAlive() && e.getTarget() == p).isEmpty();
        }
        if (!s.inFight || !p.isAlive() || p.isSpectator() || p.isCreative()
                || p.level().dimension() != dev.bs2mc.map.MapWorld.WONDERLAND
                || PartyDeath.downed(p) || PartyDeath.ghost(p)) {
            s.manaTicks = 0;
        } else if (++s.manaTicks >= 20 * dev.bs2mc.data.StateData.TURN_SECONDS) {
            s.manaTicks = 0;
            dev.bs2mc.rpg.Hero.regenerateMana(p);
        }
        if (s.inFight && p.isSprinting() && !s.winded) {
            useStamina(s, now, RUN_STAMINA / 20, RUN_WAIT);
            if (s.stamina <= 0) s.winded = true;
        }
        if (now >= s.staminaWait && !guarding(p)) s.stamina = Math.min(1, s.stamina + STAMINA_REGEN / 20);
        if (s.winded && (s.stamina >= RUN_AGAIN || !s.inFight)) s.winded = false;
        // winded: a sprint is no faster than a walk (Minecraft's sprint is +30% speed; the client moves the player)
        var speed = p.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED);
        boolean slow = s.winded && p.isSprinting();
        if (speed != null && slow != speed.hasModifier(WINDED)) {
            if (slow) speed.addTransientModifier(new net.minecraft.world.entity.ai.attributes.AttributeModifier(WINDED, -0.3 / 1.3,
                    net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
            else speed.removeModifier(WINDED);
        }
        float shown = shownStamina(s.stamina);
        if (shown != s.sentStamina || now % 40 == 0) {
            s.sentStamina = shown;
            if (p.connection.hasChannel(dev.bs2mc.net.StaminaPayload.TYPE)) {
                net.neoforged.neoforge.network.PacketDistributor.sendToPlayer(p,
                        new dev.bs2mc.net.StaminaPayload(shown, s.inFight || shown < 1, s.winded));
            }
        }
    }

    /** How charged the player's blow of this tick was (1 when unknown: a blow not from a swing). */
    public static float swingStrength(Player p, long now) {
        State s = state(p);
        return s.swing.tick == now ? s.swing.strength : 1.0F;
    }

    /**
     * Sample the body at release, independently for each victim of each part. A bystander in creative
     * must not take states, feed a drain or use up a hit of a multi-part attack.
     */
    public static boolean inZone(AttackZone zone, Player p) {
        return !p.isCreative() && !loading(p) && zone.contains(p.getX(), p.getZ(), p.getBbWidth() / 2.0);
    }

    /** Does the player face {@code from} closely enough for a guard to take its blow? */
    static boolean facing(Player p, Vec3 from) {
        return facing(p.getYRot(), from.x - p.getX(), from.z - p.getZ());
    }

    // Looking straight down at the telegraph must not turn a frontal guard into a full circle.
    static boolean facing(float yaw, double dx, double dz) {
        double len = Math.hypot(dx, dz);
        if (len < 1e-4) return true;
        double angle = Math.toRadians(yaw);
        return (dz * Math.cos(angle) - dx * Math.sin(angle)) / len >= Math.cos(Math.toRadians(GUARD_ARC));
    }

    /**
     * A blow from {@code attacker} reaches {@code p}: dodge, guard or take {@code damage} (Minecraft health).
     *
     * @param blockable a plain guard holds it (heavy blows and spells on the floor are not; a perfect guard holds those
     *                  too - VR damage.js parryable)
     * @param certain   a sure hit: i-frames do not help
     */
    public static Outcome takeBlow(ServerLevel level, Player p, LivingEntity attacker, float damage, boolean blockable, boolean certain) {
        return takeBlow(level, p, attacker, damage, blockable, certain, attacker.position());
    }

    /** A charge crosses the player in one tick. Face the incoming blow even if the entity has run past. */
    public static Outcome takeBlow(ServerLevel level, Player p, LivingEntity attacker, float damage, boolean blockable,
                                   boolean certain, Vec3 from) {
        if (loading(p) || PlaytestMode.active(p)) return Outcome.EVADED;
        long now = level.getGameTime();
        State s = state(p);
        if (!certain && s.dodge.active(now) && !PartyDeath.downed(p)) {
            if (s.dodge.firstContact()) {
                AttackCue.evaded(level, p, from);
                if (damage > 0 && attacker instanceof dev.bs2mc.entity.Bs2Enemy enemy) enemy.rolledThrough(p);
            }
            return Outcome.EVADED;
        }
        if (guarding(p) && (!GUARD_RECOVERY || s.guard.ready(now)) && facing(p, from)) {
            if (!ready(s.stamina)) {          // no stamina to hold it: the guard breaks
                level.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.SHIELD_BREAK.value(), SoundSource.PLAYERS, 1.0F, 1.0F);
                hurt(level, p, attacker, damage);
                return Outcome.HIT;
            }
            // Subtracting the unset Long.MIN_VALUE timestamp would overflow into a free parry.
            if (GUARD_RECOVERY ? s.guard.parry(now, PERFECT_TICKS)
                    : s.guardStart <= now && s.guardStart >= now - PERFECT_TICKS) {
                if (PARRY_ONCE && !s.guard.firstReward(s.guardStart)) return Outcome.PERFECT;
                p.heal(p.getMaxHealth() * PERFECT_HEAL);
                s.powerUntil = now + POWER_TICKS;
                s.stamina = Math.min(1, s.stamina + PERFECT_STAMINA);
                level.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.ANVIL_LAND, SoundSource.PLAYERS, 0.6F, 1.8F);
                AnimEntity.clash(level, p, from, true);
                return Outcome.PERFECT;
            }
            if (!blockable) {                          // pink: through a plain guard
                hurt(level, p, attacker, damage);
                return Outcome.HIT;
            }
            useStamina(s, now, GUARD_STAMINA, GUARD_WAIT);
            level.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.SHIELD_BLOCK, SoundSource.PLAYERS, 1.0F, 0.9F);
            AnimEntity.clash(level, p, from, false);
            hurt(level, p, attacker, damage * GUARD_MULT * ArmorEffects.guard(p));
            return Outcome.GUARDED;
        }
        hurt(level, p, attacker, damage);
        return Outcome.HIT;
    }

    private static void hurt(ServerLevel level, Player p, LivingEntity attacker, float damage) {
        damage *= (float) Tune.get("enemyDamage");
        if (damage <= 0) return;
        p.invulnerableTime = 0;                      // blows in a string come faster than Minecraft's 0.5 s of mercy
        p.hurtServer(level, level.damageSources().mobAttack(attacker), damage);
    }
}
