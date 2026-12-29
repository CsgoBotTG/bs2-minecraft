package dev.bs2mc.story;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Only verified CE49 → ordinary 301 → D/B/CE11 encounters can overlap.
 * The latest contact gets the foreground for its initial backstab check. Older troops
 * keep ticking their own event pages, but never start a second story or death dialogue.
 */
final class PatrolGroup {
    private final Map<Integer, Interpreter> others = new LinkedHashMap<>();

    /** Two alerts can expire together. Reach the first 301 before the second checks canJoin. */
    static void openAlert(Interpreter first, StoryData.Page page) {
        if (accepts(first.mapId, first.eventId, page)) first.tickOpening(-1);
    }

    static boolean accepts(int map, int event, StoryData.Page page) {
        if (!EscapeDoor.ordinary(page)) return false;
        var first = page.list().get(1);
        // The Rabbit Hole knight uses direct contact and has its own scripted combat pages.
        boolean knight = map == 51 && event == 15 && first.code() == 301 && first.i(1) == 3;
        if ((!knight && Symbols.symbolId(page) < 0) || page.characterName().isEmpty()) return false;
        var source = StoryData.event(map, event);
        if (source == null || source.pages().isEmpty() || source.pages().getFirst() != page) return false;
        var condition = page.cond();
        if (condition == null || condition.switch1() || condition.switch2() || condition.selfSwitch()
                || condition.item() || condition.variable() || condition.actor()) return false;
        if (first.code() == 301) return compatible(first.i(1), knight, true);
        for (var c : page.list()) if (c.code() == 301 && !compatible(c.i(1), false, false)) return false;
        return true;
    }

    private static boolean compatible(int id, boolean knight, boolean direct) {
        var troop = StoryData.troop(id);
        if (troop == null || troop.ownMusic() || troop.members().isEmpty()
                || troop.members().stream().anyMatch(StoryData.Member::hidden)) return false;
        // T4 has a known turn-zero transformation. Otherwise require precisely the same
        // opening as T1, with no later dialogue, shared switches or scripted phase changes.
        var plain = StoryData.troop(1);
        return knight || direct && id == 4 || plain != null && troop.pages().equals(plain.pages());
    }

    static boolean strikeable(int map, int event, StoryData.Page page) {
        // Only verified hostile encounters. One field sprite may represent a whole troop.
        if (accepts(map, event, page)) return true;
        // The sentry at the note has no escape branch. Keep its original battle exclusive.
        if (map != 5 || event != 127 || page == null || page != StoryData.event(map, event).pages().getFirst()
                || Symbols.symbolId(page) != 3 || page.moveType() != 0) return false;
        var list = page.list();
        var troop = StoryData.troop(18);
        return list.size() == 10 && list.getFirst().code() == 117 && list.getFirst().i(0) == 49
                && list.get(1).code() == 301 && list.get(1).params().equals(List.of(0, 18, false, true))
                && troop != null && !troop.ownMusic() && troop.members().size() == 1
                && troop.members().getFirst().enemyId() == 13 && !troop.members().getFirst().hidden();
    }

    // Park and Upper Lutwidge have additional roll sizes. Verify every possible troop,
    // even the ones not selected by this encounter.
    static boolean soloExit(int map, int event, StoryData.Page page) {
        var troops = EscapeDoor.soloTroops(map, event);
        if (troops.isEmpty()) return wardExit(map, event, page) || EscapeDoor.soloRoll(map, event, page);
        if (page == null || page.trigger() != 2 || page.priority() != 1 || page.through()
                || !EscapeDoor.rolled(map, event, page.list())) return false;
        var cond = page.cond();
        if (cond == null || cond.switch2() || cond.selfSwitch() || cond.item() || cond.variable() || cond.actor()
                || cond.switch1() != (map == 6) || map == 6 && cond.switch1Id() != 14) return false;
        for (int id : troops) if (!compatible(id, false, false)) return false;
        return true;
    }

    // These switch-gated patrols may flee through a door. They stay exclusive:
    // accepting a new attacker or a first strike still uses the stricter checks above.
    static boolean wardExit(int map, int event, StoryData.Page page) {
        boolean nurse = map == 66 && (event == 32 || event == 33 || event == 35 || event == 36)
                || map == 67 && (event == 41 || event == 43 || event == 45);
        boolean patient = map == 69 && event >= 16 && event <= 34;
        if (!(nurse || patient) || !EscapeDoor.ordinary(page) || !EscapeDoor.rolled(page.list())) return false;
        var cond = page.cond();
        if (cond == null || !cond.switch1() || cond.switch1Id() != (nurse ? 84 : 14)
                || cond.switch2() || cond.selfSwitch() || cond.item() || cond.variable() || cond.actor()) return false;
        int first = nurse ? 146 : 149;
        for (var c : page.list()) if (c.code() == 301) {
            int id = c.i(1);
            if (id < first || id > first+2 || !compatible(id, false, false)) return false;
        }
        return true;
    }

    static boolean valid(StoryState state, BattleCheckpoint saved) {
        if (saved == null || saved.map() != saved.arena() || saved.event() <= 0
                || saved.frames().size() != 1) return false;
        var source = StoryData.event(saved.map(), saved.event());
        var page = source == null ? null : state.page(saved.map(), source);
        return accepts(saved.map(), saved.event(), page) && source.pages().indexOf(page) == saved.source()
                && EscapeDoor.matches(page, saved);
    }

    boolean contains(int map, int event) {
        var running = others.get(event);
        return running != null && running.mapId == map;
    }
    boolean empty() { return others.isEmpty(); }
    void clear() { others.clear(); }
    void add(Interpreter event) { others.put(event.eventId, event); }

    void demote(StoryState state, Interpreter event) {
        var previous = state.battle();
        state.setBattle(null);
        state.putAdditional(previous);
        add(event);
    }

    Interpreter promote(StoryState state) {
        if (others.isEmpty()) return null;
        var it = others.values().iterator();
        var event = it.next();
        it.remove();
        state.setBattle(state.battleFor(event.mapId, event.eventId));
        return event;
    }

    /** Other troops were admitted only after the foreground's one-shot opening page ended. */
    void tick() {
        var it = others.values().iterator();
        while (it.hasNext()) {
            var event = it.next();
            event.tick();
            if (!event.running()) {
                EventMotion.unlock(event.mapId, event.eventId);
                it.remove();
            }
        }
    }

    boolean restored(StoryState state) {
        return state.additionalBattles().size() == others.size();
    }

    boolean canEscape(StoryState state) {
        if (!restored(state)) return false;
        var lead = state.battle();
        for (var event : others.values()) {
            if (lead == null || event.mapId != lead.map() || event.eventId == lead.event()
                    || event.fieldBattle() == null || !valid(state, state.battleFor(event.mapId, event.eventId))) return false;
        }
        return true;
    }

    /** Preflight every battle first, then let each original 602 set its own local B. */
    void escape() {
        for (var event : others.values()) event.fieldBattle().leaveThroughDoor();
        tick();
    }

    /** A single 603 owns the shared CE11. Never run one party wipe per patrol. */
    void abandon(StoryState state) {
        for (var event : others.values()) event.abandonPatrol();
        state.clearAdditional();
        clear();
    }

    static List<Integer> finish(StoryState state, int map, int event, int result) {
        var checkpoint = state.battleFor(map, event);
        if (checkpoint == null || !state.removeAdditional(map, event)) return List.of();
        return result == 0 ? checkpoint.dropForms() : List.of();
    }
}
