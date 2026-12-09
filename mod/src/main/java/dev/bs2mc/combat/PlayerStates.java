package dev.bs2mc.combat;

import dev.bs2mc.data.StateData;
import dev.bs2mc.net.StatesPayload;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * The game's states on a player (server side): poison, bleeding, burning, frostbite, fear... as the VR mod runs them
 * (combat/damage.js enemyStrikePlayer, combat/bottle.js timeActorState / regenerate):
 * <ul>
 *   <li>an enemy's blow that lands (or is guarded - not a perfect guard, not a dodge) brings the states its skill adds,
 *       each with its chance × {@link #CHANCE};</li>
 *   <li>a state lasts its turns, {@link StateData#TURN_SECONDS} s each;</li>
 *   <li>every turn the player regains or loses HP by the states' regeneration (poison −2% of max HP...); slip damage
 *       never kills (it leaves 1 HP), as in the game;</li>
 *   <li>its parameter rates count in blows: DEF ×0.8 takes more damage, ATK ×0.85 deals less;</li>
 *   <li>a blow shakes off the states that go by damage (sleep); a bonfire's rest and death take them all away.</li>
 * </ul>
 * States that hold the player still (sleep, stun - restriction 4) do not: the VR mod has that off unless asked for.
 * Kept in memory only (they last a minute at most).
 */
public final class PlayerStates {
    private PlayerStates() {}

    /** VR: a blow brings a state with its chance × this (blows come oftener in real time than turns did). */
    public static final double CHANCE = 0.6;
    private static final int TURN_TICKS = StateData.TURN_SECONDS * 20;
    /** Line colours: slip damage purple (VR's popup), a weakening orange, anything else pale. */
    public static final int SLIP_COLOR = 0xC070FF, WEAK_COLOR = 0xFF9060, OTHER_COLOR = 0xE0E0E0;

    private record On(StateData state, long until) {}

    private static final class Of {
        final LinkedHashMap<Integer, On> on = new LinkedHashMap<>();
        long turnAt;
    }

    private static final Map<Player, Of> ALL = new WeakHashMap<>();

    private static Of of(Player p) {
        return ALL.computeIfAbsent(p, k -> new Of());
    }

    public static boolean has(Player p, int stateId) {
        Of o = ALL.get(p);
        return o != null && o.on.containsKey(stateId);
    }

    public static Collection<StateData> states(Player p) {
        Of o = ALL.get(p);
        return o == null ? List.of() : o.on.values().stream().map(On::state).toList();
    }

    /** A blow brings {@code st} with chance {@code chance} (0-1, the skill's effect): rolled here. */
    public static boolean tryAdd(ServerLevel level, Player p, StateData st, double chance, RandomSource rnd) {
        if (st.id() == dev.bs2mc.combat.Moves.DEATH_STATE) return false;   // instant death is an execution (Moves.executes)
        if (rnd.nextDouble() >= chance * CHANCE) return false;
        add(level, p, st, rnd);
        return true;
    }

    /** Puts {@code st} on the player for its turns (again: its turns start over, as in VX Ace). */
    public static void add(ServerLevel level, Player p, StateData st, RandomSource rnd) {
        long now = level.getGameTime();
        int turns = st.minTurns() + rnd.nextInt(Math.max(1, st.maxTurns() - st.minTurns() + 1));
        long until = st.autoRemoval() == 0 || turns <= 0 ? Long.MAX_VALUE : now + (long) turns * TURN_TICKS;
        Of o = of(p);
        if (o.on.isEmpty()) o.turnAt = now + TURN_TICKS;
        boolean fresh = o.on.put(st.id(), new On(st, until)) == null;
        if (fresh) say(p, st.message1(), color(st));
        sync(p, now);
    }

    public static void remove(Player p, int stateId, long now) {
        Of o = ALL.get(p);
        if (o == null) return;
        On gone = o.on.remove(stateId);
        if (gone != null) {
            say(p, gone.state().message4(), OTHER_COLOR);
            sync(p, now);
        }
    }

    /** A bonfire's rest, death: every state goes. */
    public static void clear(Player p) {
        Of o = ALL.remove(p);
        if (o != null && !o.on.isEmpty()) sync(p, 0);
    }

    /** A blow that got through: the states it shakes off (VX Ace remove_states_by_damage - sleep) go. */
    public static void struck(Player p, long now, RandomSource rnd) {
        Of o = ALL.get(p);
        if (o == null) return;
        for (On on : List.copyOf(o.on.values()))
            if (on.state().removeByDamage() && rnd.nextInt(100) < on.state().chanceByDamage()) remove(p, on.state().id(), now);
    }

    /** Parameter {@code i} (0-7: mhp mmp atk def mat mdf agi luk) is multiplied by this now. */
    public static double paramRate(Player p, int i) {
        Of o = ALL.get(p);
        if (o == null) return 1;
        double r = 1;
        for (On on : o.on.values()) r *= on.state().paramRate(i);
        return r;
    }

    /** The hero's parameters as the player's states change them (for the enemies' damage formulas). */
    public static int[] withRates(int[] params, Player p) {
        int[] out = params.clone();
        for (int i = 2; i < out.length; i++) out[i] = (int) Math.round(out[i] * paramRate(p, i));
        return out;
    }

    /** Every server tick of the player: states run out, and every turn their regeneration or slip damage. */
    public static void tick(ServerPlayer p) {
        Of o = ALL.get(p);
        if (o == null || o.on.isEmpty()) return;
        ServerLevel level = (ServerLevel) p.level();
        long now = level.getGameTime();
        for (On on : List.copyOf(o.on.values())) if (now >= on.until()) remove(p, on.state().id(), now);
        if (o.on.isEmpty()) return;
        if (now >= o.turnAt) {
            o.turnAt = now + TURN_TICKS;
            double regen = 0;
            for (On on : o.on.values()) regen += on.state().hpRegen();
            float amount = (float) (p.getMaxHealth() * Math.abs(regen));
            if (regen > 0) p.heal(amount);
            else if (regen < 0 && p.isAlive()) {
                float v = Math.min(amount, p.getHealth() - 1.0F);   // slip damage leaves 1 HP
                if (v > 0) {
                    p.invulnerableTime = 0;
                    p.hurtServer(level, level.damageSources().magic(), v);
                }
            }
        }
        if (now % 20 == 0) sync(p, now);
    }

    static int color(StateData st) {
        if (st.hpRegen() < 0) return SLIP_COLOR;
        for (int i = 0; i < 8; i++) if (st.paramRate(i) < 1) return WEAK_COLOR;
        return OTHER_COLOR;
    }

    /** The game's line about it: the hero's name, then the state's message ("... был отравлен!"), over the hotbar. */
    private static void say(Player p, String message, int color) {
        if (message == null || message.isBlank() || !(p instanceof ServerPlayer sp)) return;
        sp.sendSystemMessage(Component.literal(p.getName().getString() + message).withColor(color), true);
    }

    private static void sync(Player p, long now) {
        // (a client without the mod - or a test's player - has no channel for it)
        if (!(p instanceof ServerPlayer sp) || sp.connection == null || !sp.connection.hasChannel(StatesPayload.TYPE)) return;
        Of o = ALL.get(p);
        List<StatesPayload.Entry> list = new ArrayList<>();
        if (o != null) for (On on : o.on.values()) {
            int secs = on.until() == Long.MAX_VALUE ? -1 : (int) Math.max(0, (on.until() - now + 19) / 20);
            list.add(new StatesPayload.Entry(on.state().name(), secs, color(on.state())));
        }
        PacketDistributor.sendToPlayer(sp, new StatesPayload(list));
    }
}
