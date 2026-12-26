package dev.bs2mc.story;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.bs2mc.Bs2Mc;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

import java.io.IOException;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.Optional;

/**
 * The story's flags, one set for the whole server (design §9.4: the party shares them): the game's switches (on/off),
 * variables (numbers), self switches (A-D of one event of one map), and - until players have the game's own
 * inventory - the party's items, weapons, armour and gold as the events count them. Kept with the world (SavedData).
 */
public class StoryState extends SavedData {
    public static final int SEN = 38;
    private static final Codec<StoryState> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.INT.listOf().optionalFieldOf("switches", List.of()).forGetter(s -> List.copyOf(s.switches)),
            Codec.unboundedMap(Codec.STRING, Codec.INT).optionalFieldOf("variables", Map.of()).forGetter(s -> strKeys(s.variables)),
            Codec.STRING.listOf().optionalFieldOf("self", List.of()).forGetter(s -> List.copyOf(s.self)),
            Codec.unboundedMap(Codec.STRING, Codec.INT).optionalFieldOf("items", Map.of()).forGetter(s -> Map.copyOf(s.items)),
            Codec.unboundedMap(Codec.STRING, Codec.STRING).optionalFieldOf("names", Map.of()).forGetter(s -> Map.copyOf(s.names)),
            BattleCheckpoint.CODEC.lenientOptionalFieldOf("battle").forGetter(s -> Optional.ofNullable(s.battle)),
            BattleCheckpoint.CODEC.lenientOptionalFieldOf("after_battle").forGetter(s -> Optional.ofNullable(s.afterBattle)),
            PrologueCheckpoint.CODEC.lenientOptionalFieldOf("prologue").forGetter(s -> Optional.ofNullable(s.prologue)),
            Codec.BOOL.optionalFieldOf("sen_synced", false).forGetter(s -> true),
            Codec.INT.optionalFieldOf("steps", 0).forGetter(StoryState::steps),
            BattleCheckpoint.CODEC.listOf().lenientOptionalFieldOf("additional_battles", List.of())
                    .forGetter(StoryState::additionalBattles)
    ).apply(i, StoryState::new));
    public static final SavedDataType<StoryState> TYPE = new SavedDataType<>(
            Identifier.fromNamespaceAndPath(Bs2Mc.MODID, "story"), StoryState::new, CODEC);

    private final Set<Integer> switches = new HashSet<>();
    private final Map<Integer, Integer> variables = new HashMap<>();
    private final Set<String> self = new HashSet<>();
    private final Map<String, Integer> items = new HashMap<>();
    /** Actors' names the story gave (Name Input, Change Name), by actor id. */
    private final Map<String, String> names = new HashMap<>();
    /** Grows with every change: an autorun that ran and changed nothing does not run again until something does. */
    private int version;
    private int steps;
    private PrologueCheckpoint prologue;
    private BattleCheckpoint battle;
    // Member indices are local to a troop. Even two patrols of the same troop have independent progress.
    private record Encounter(int map, int event) {
        Encounter(BattleCheckpoint checkpoint) { this(checkpoint.map(), checkpoint.event()); }
    }
    private final Map<Encounter, BattleCheckpoint> additional = new LinkedHashMap<>();
    // Once a result is known the arena must no longer pull returning players back from the Library.
    private BattleCheckpoint afterBattle;

    PrologueCheckpoint prologue() { return prologue; }

    void beginPrologue(Interpreter in, int page) {
        if (PrologueCheckpoint.supports(in.mapId, in.eventId, page)) {
            prologue = new PrologueCheckpoint(in.mapId, in.eventId, page, in.cursors());
            setDirty();
        }
    }

    void checkpointPrologue(Interpreter in) {
        if (prologue == null) return;
        var next = in == null || !in.running() ? null
                : new PrologueCheckpoint(in.mapId, in.eventId, prologue.page(), in.cursors());
        if (prologue.equals(next)) return;
        prologue = next;
        setDirty();
    }

    BattleCheckpoint afterBattle() { return afterBattle; }
    boolean pendingEncounter() { return battle != null || afterBattle != null || !additional.isEmpty(); }

    // These pages can either hide their trigger or still be replayable during CE12.
    // V11, summon rewards or a transfer still follow. Jack also enables his rematch after CE11.
    static boolean bossContinuation(BattleCheckpoint fight) {
        int map = fight.map(), event = fight.event(), page = fight.source();
        return switch (fight.troop()) {
            case 174 -> map == 52 && event == 23;
            case 178 -> map == 83 && event == 32 && page == 0;
            case 179 -> map == 93 && event == 19 && page == 0;
            case 180 -> map == 105 && event == 17 && page == 0;
            case 181 -> map == 85 && event == 9;
            case 182 -> map == 108 && event == 15 && page == 0;
            case 183 -> map == 153 && event == 20 && (page == 0 || page == 1);
            case 184 -> map == 154 && event == 5 && page == 0;
            case 185 -> map == 149 && event == 9 && page == 0;
            case 186 -> map == 137 && (event == 6 || event == 11 || event == 12) && page == 0;
            case 187 -> map == 158 && event == 10 && page == 0;
            case 192 -> map == 73 && event == 16 && page == 0;
            case 195 -> map == 40 && event == 12 && page == 0;
            case 198 -> map == 81 && event == 8 && (page == 1 || page == 2);
            case 202 -> map == 35 && (event == 40 || event == 42) && (page == 0 || page == 1);
            case 214 -> map == 170 && event == 15 && page == 0;
            case 215 -> map == 137 && event == 13 && (page == 0 || page == 3);
            case 216 -> map == 127 && (event == 21 || event >= 23 && event <= 27) && page == 0;
            // T220 awards V11 before CE12, T221 after it. Both hide e10 with S463 after CE12.
            case 220 -> map == 180 && event == 10 && (page == 0 || page == 1);
            case 221 -> map == 180 && event == 10 && page == 3;
            case 222 -> map == 65 && event == 62 && (page == 0 || page == 1);
            case 291 -> map == 45 && event == 11 && page == 0;
            // S505 replaces the trigger with an empty page before CE12 and the final choice.
            // At zero SEN a second 301 on the same page takes ownership of the checkpoint.
            case 309, 310, 311, 312 -> map == 175 && event == 6 && page >= 0 && page <= 2
                    && (fight.troop() == 309 || fight.troop() == 310 + page);
            default -> false;
        };
    }

    /** Consume the active encounter once. A saved outcome may resume its text, never its loot. */
    List<Integer> finishBattle(int result) {
        var drops = result == 0 && battle != null ? battle.dropForms() : List.<Integer>of();
        // Only the loss branch of a direct encounter needs to survive CE11 during a patrol wipe.
        if (battle != null && (result == 0 || result == 2)
                && (bossContinuation(battle)
                || (result == 2 && (battle.map() == 51 || PatrolGroup.valid(this, battle)) && battle.endsInDeathEvent())))
            afterBattle = battle;
        battle = null;
        setDirty();
        return drops;
    }

    void checkpointOutcome(Interpreter event) {
        if (afterBattle == null) return;
        var next = event == null || !event.running() ? null
                : event.checkpoint(afterBattle.arena(), afterBattle.source(), afterBattle.troop());
        if (afterBattle.equals(next)) return;
        afterBattle = next;
        setDirty();
    }

    public BattleCheckpoint battle() {
        return battle;
    }

    // Saving the interpreter position must not retrigger autoruns that watch the story version.
    public void setBattle(BattleCheckpoint battle) {
        if (battle != null) {
            additional.remove(new Encounter(battle));
            // The gate guards and the Gryphon can either accept a gift or fight. Only one cursor owns the page.
            if (prologue != null && prologue.map() == battle.map() && prologue.event() == battle.event())
                prologue = null;
        }
        this.battle = battle;
        afterBattle = null;
        setDirty();
    }

    /** Stable join order. Completing the primary battle never promotes another interpreter implicitly. */
    public List<BattleCheckpoint> additionalBattles() {
        return List.copyOf(additional.values());
    }

    public BattleCheckpoint battleFor(int map, int event) {
        if (battle != null && battle.map() == map && battle.event() == event) return battle;
        return additional.get(new Encounter(map, event));
    }

    /** Repeated contact must not reset defeated members. */
    public boolean putAdditional(BattleCheckpoint checkpoint) {
        if (battleFor(checkpoint.map(), checkpoint.event()) != null) return false;
        additional.put(new Encounter(checkpoint), checkpoint);
        setDirty();
        return true;
    }

    public boolean removeAdditional(int map, int event) {
        if (additional.remove(new Encounter(map, event)) == null) return false;
        setDirty();
        return true;
    }

    public void clearAdditional() {
        if (additional.isEmpty()) return;
        additional.clear();
        setDirty();
    }

    /** Late callbacks cannot recreate a finished encounter. */
    public boolean updateBattle(BattleCheckpoint checkpoint) {
        var current = battleFor(checkpoint.map(), checkpoint.event());
        if (current == null || current.equals(checkpoint)) return false;
        if (current == battle) battle = checkpoint;
        else additional.put(new Encounter(checkpoint), checkpoint);
        setDirty();
        return true;
    }

    public StoryState() {}

    private StoryState(List<Integer> sw, Map<String, Integer> vars, List<String> self, Map<String, Integer> items,
                       Map<String, String> names, Optional<BattleCheckpoint> battle, Optional<BattleCheckpoint> afterBattle,
                       Optional<PrologueCheckpoint> prologue, boolean senSynced, int steps,
                       List<BattleCheckpoint> additionalBattles) {
        this.steps = steps;
        this.battle = battle.orElse(null);
        this.afterBattle = this.battle == null ? afterBattle.orElse(null) : null;
        for (var checkpoint : additionalBattles) {
            if (battleFor(checkpoint.map(), checkpoint.event()) == null)
                additional.put(new Encounter(checkpoint), checkpoint);
        }
        if (!pendingEncounter()) this.prologue = prologue.orElse(null);
        this.names.putAll(names);
        switches.addAll(sw);
        vars.forEach((k, v) -> variables.put(Integer.parseInt(k), v));
        this.self.addAll(self);
        this.items.putAll(items);
        // Old saves omit zero variables. S25 is set just after SEN initialization in 7/e1p2.
        // Preserve an explicit S14 override (172/e37p0). Later saves keep all overrides as written.
        if (!senSynced && (variables.containsKey(SEN) || sw(25))) {
            boolean forced = sw(14);
            updateSen(var(SEN));
            if (forced) setSw(14, true);
        }
    }

    private static Map<String, Integer> strKeys(Map<Integer, Integer> m) {
        Map<String, Integer> out = new HashMap<>();
        m.forEach((k, v) -> out.put(String.valueOf(k), v));
        return out;
    }

    public static StoryState get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(TYPE);
    }

    public int version() {
        return version;
    }

    private void changed() {
        version++;
        setDirty();
    }

    // CE31 resets the party step counter. Walking alone must not restart unrelated autoruns.
    public int steps() {
        return steps;
    }

    public void step() {
        if (steps < Integer.MAX_VALUE) steps++;
        setDirty();
    }

    void resetSteps() {
        steps = 0;
        setDirty();
    }

    public boolean sw(int id) {
        if (id == Interpreter.ADULT_OFF_SWITCH) return false;   // always off on the server (see Interpreter, 121)
        return switches.contains(id);
    }

    public void setSw(int id, boolean on) {
        if (on ? switches.add(id) : switches.remove(id)) changed();
    }

    public int var(int id) {
        return variables.getOrDefault(id, 0);
    }

    public void setVar(int id, int value) {
        Integer was = value == 0 ? variables.remove(id) : variables.put(id, value);
        if (was == null ? value != 0 : was != value) changed();
        if (id == SEN) updateSen(value);
    }

    private void updateSen(int value) {
        setSw(14, value <= 0);
        setSw(15, value <= 30);
        setSw(16, value <= 70);
    }

    public boolean self(int mapId, int eventId, String ch) {
        return self.contains(mapId + ":" + eventId + ":" + ch);
    }

    /** The self switches that are on, as "map:event:letter". */
    public List<String> selfOn() {
        return List.copyOf(self);
    }

    public void setSelf(int mapId, int eventId, String ch, boolean on) {
        String k = mapId + ":" + eventId + ":" + ch;
        if (on ? self.add(k) : self.remove(k)) changed();
    }

    /** Self switches off by pattern (the game's adv_self_switches): map / event -1 = all, ch null = A-D. */
    public void clearSelf(int mapId, int eventId, String ch) {
        if (self.removeIf(k -> {
            String[] p = k.split(":");
            return (mapId < 0 || p[0].equals(String.valueOf(mapId))) && (eventId < 0 || p[1].equals(String.valueOf(eventId)))
                    && (ch == null || p[2].equals(ch));
        })) changed();
    }

    /** How many of item {@code id} of a kind ('i' item, 'w' weapon, 'a' armour, 'g' gold with id 0) the party has. */
    public int count(char kind, int id) {
        return items.getOrDefault(kind + String.valueOf(id), 0);
    }

    /** The ids of a kind the party has (any count), in order. */
    public java.util.List<Integer> owned(char kind) {
        java.util.List<Integer> out = new java.util.ArrayList<>();
        for (String k : items.keySet()) if (k.charAt(0) == kind) out.add(Integer.parseInt(k.substring(1)));
        java.util.Collections.sort(out);
        return out;
    }

    public void add(char kind, int id, int n) {
        int now = Math.max(0, count(kind, id) + n);
        if (kind != 'g') now = Math.min(now, 99);
        if (now == 0) items.remove(kind + String.valueOf(id)); else items.put(kind + String.valueOf(id), now);
        changed();
    }

    /** Actor {@code id}'s name as the story set it, or null: the game's own. */
    public String name(int id) {
        return names.get(String.valueOf(id));
    }

    public void setName(int id, String name) {
        names.put(String.valueOf(id), name);
        changed();
    }

    /** A small flag of the story's own (menu access, an actor's sprite...), kept with the names; null if unset. */
    public String flag(String key) {
        return names.get("#" + key);
    }

    public void setFlag(String key, String value) {
        if (value == null) names.remove("#" + key); else names.put("#" + key, value);
        changed();
    }

    /** Actors summoned by 129 belong to the shared story, separate from each player's hero and oath. */
    boolean hasCompanion(int actor) {
        return flag("companion." + actor) != null;
    }

    void companion(int actor, boolean present) {
        if (hasCompanion(actor) != present) setFlag("companion." + actor, present ? "1" : null);
    }

    @FunctionalInterface
    public interface Transfer {
        void move() throws IOException;
    }

    /** A failed move must leave even a confirmed restart untouched. Old saves have no start marker. */
    public boolean beginNewGame(boolean confirmed, Transfer transfer) throws IOException {
        if (!confirmed && (prologue != null || pendingEncounter() || !names.isEmpty() || !switches.isEmpty() || !variables.isEmpty()
                || !self.isEmpty() || !items.isEmpty()))
            return false;
        transfer.move();
        battle = afterBattle = null;
        additional.clear();
        prologue = null;
        steps = 0;
        names.clear();
        switches.clear();
        variables.clear();
        self.clear();
        items.clear();
        setFlag("started", "1"); // guard a second command before the first autorun, including after a reload
        return true;
    }

    /** Whether page condition {@code c} of event {@code eventId} on map {@code mapId} holds. */
    public boolean holds(StoryData.Cond c, int mapId, int eventId) {
        if (c.switch1() && !sw(c.switch1Id())) return false;
        if (c.switch2() && !sw(c.switch2Id())) return false;
        if (c.variable() && var(c.variableId()) < c.variableValue()) return false;
        if (c.selfSwitch() && !self(mapId, eventId, c.selfSwitchCh())) return false;
        if (c.item() && count('i', c.itemId()) <= 0) return false;
        if (c.actor() && c.actorId() != 1 && !hasCompanion(c.actorId())) return false;
        return true;
    }

    /** The page of event {@code e} that is on: the last whose condition holds (as the game picks), or null. */
    public StoryData.Page page(int mapId, StoryData.Event e) {
        for (int k = e.pages().size() - 1; k >= 0; k--)
            if (holds(e.pages().get(k).cond(), mapId, e.id())) return e.pages().get(k);
        return null;
    }
}
